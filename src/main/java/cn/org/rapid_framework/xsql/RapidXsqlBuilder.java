package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.lob.LobBinder;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Xsql template engine: expands /~ ... ~/ blocks, {param} binders and [sortColumns]. */
public final class RapidXsqlBuilder {

	private static final Pattern BLOCK = Pattern.compile("/~(.*?)~/", Pattern.DOTALL);
	private static final Pattern NAMED = Pattern.compile("\\{([A-Za-z_][A-Za-z0-9_]*)}");
	private static final Pattern SORT = Pattern.compile("\\[sortColumns]", Pattern.CASE_INSENSITIVE);
	/** id / t.id / id desc / t.col ASC */
	private static final Pattern SAFE_SORT_PART = Pattern.compile(
			"^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?(\\s+(asc|desc))?$",
			Pattern.CASE_INSENSITIVE);
	private static final Pattern SAFE_PARAM = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
	private static final Pattern ORDER_OR_LIMIT_BLOCK = Pattern.compile(
			"(?i)^\\s*(?:order\\s+by|limit|offset|fetch)\\b[\\s\\S]*$");
	private static final Pattern ORDER_BY_CLAUSE = Pattern.compile("(?i)(?<=\\s)order\\s+by\\b[^\\r\\n;\\u0000]*");
	private static final Pattern LIMIT_CLAUSE = Pattern.compile("(?i)(?<=\\s)limit\\b[^\\r\\n;\\u0000]*");
	/** ANSI / SQL Server / Oracle 12c style: OFFSET … [ROWS] [FETCH …] */
	private static final Pattern OFFSET_FETCH_CLAUSE = Pattern.compile(
			"(?i)(?<=\\s)offset\\b[^\\r\\n;\\u0000]*?(?:fetch\\b[^\\r\\n;\\u0000]*)?");
	private static final Pattern FETCH_ONLY_CLAUSE = Pattern.compile(
			"(?i)(?<=\\s)fetch\\s+(?:first|next)\\b[^\\r\\n;\\u0000]*");
	private static final Set<String> SORT_DENY = Set.of("select", "insert", "update", "delete", "drop", "alter",
			"truncate", "union", "exec", "execute", "into", "from", "where", "or", "and", "sleep", "benchmark");

	public record FilterResult(String xsql, Map<String, Object> acceptedFilters) {
	}

	public FilterResult generate(String template, Map<String, ?> filters) {
		if (template == null || template.isBlank()) {
			return new FilterResult("", Map.of());
		}
		Map<String, Object> src = SqlBuildUtils.prepareFilters(filters);
		Map<String, Object> accepted = new LinkedHashMap<>();
		StringBuilder out = new StringBuilder(template.length());
		Matcher bm = BLOCK.matcher(template);
		int last = 0;
		while (bm.find()) {
			out.append(template, last, bm.start());
			String block = bm.group(1);
			if (blockEnabled(block, src)) {
				out.append(applySegment(block, src, accepted));
			}
			last = bm.end();
		}
		out.append(applySegment(template.substring(last), src, accepted));

		String sql = out.toString();
		if (SORT.matcher(template).find()) {
			Object sort = first(src, "sortColumns", "sort_columns");
			String safeSort = sanitizeSort(sort == null ? null : String.valueOf(sort));
			if (safeSort.isEmpty()) {
				safeSort = "id desc";
			}
			sql = SORT.matcher(sql).replaceAll(Matcher.quoteReplacement(safeSort));
			accepted.put("sortColumns", safeSort);
		}
		return new FilterResult(sql, Collections.unmodifiableMap(accepted));
	}

	/** Checks that all named parameters in a block have values. */
	private static boolean blockEnabled(String block, Map<String, Object> src) {
		Matcher pm = NAMED.matcher(block);
		boolean sawParam = false;
		while (pm.find()) {
			String name = pm.group(1);
			if ("sortColumns".equalsIgnoreCase(name) || "sort_columns".equalsIgnoreCase(name)) {
				continue;
			}
			sawParam = true;
			if (isEmpty(lookup(src, name))) {
				return false;
			}
		}
		return sawParam || !NAMED.matcher(block).find();
	}

	private static String applySegment(String segment, Map<String, Object> src, Map<String, Object> accepted) {
		Matcher pm = NAMED.matcher(segment);
		StringBuilder sb = new StringBuilder(segment.length());
		int last = 0;
		while (pm.find()) {
			sb.append(segment, last, pm.start());
			String name = pm.group(1);
			if (!SAFE_PARAM.matcher(name).matches()) {
				throw new XsqlException("invalid Xsql parameter name: " + name);
			}
			Object v = lookup(src, name);
			if (isEmpty(v)) {
				throw new XsqlException("missing required Xsql parameter: " + name
						+ " (wrap optional conditions in /~ ... ~/; use [sortColumns] for sorting)");
			}
			accepted.putIfAbsent(name, wrapLikeIfNeeded(name, LobBinder.toBindableForColumn(name, v)));
			sb.append(':').append(name);
			last = pm.end();
		}
		sb.append(segment.substring(last));
		return sb.toString();
	}

	/** Adds % wildcards to LK_/LIKE_/LLK_/RLK_ values. */
	private static Object wrapLikeIfNeeded(String name, Object v) {
		String upper = name.toUpperCase(Locale.ROOT);
		boolean lk = upper.startsWith("LK_") || upper.startsWith("LIKE_");
		boolean llk = upper.startsWith("LLK_");
		boolean rlk = upper.startsWith("RLK_");
		if (!lk && !llk && !rlk) {
			return v;
		}
		if (v instanceof Collection<?> || (v != null && v.getClass().isArray())) {
			return v;
		}
		String esc = escapeLike(String.valueOf(v));
		if (llk) {
			return "%" + esc;
		}
		if (rlk) {
			return esc + "%";
		}
		return "%" + esc + "%";
	}

	/** Escapes %, _ and \ for MySQL LIKE. */
	public static String escapeLike(String s) {
		if (s == null || s.isEmpty()) {
			return s;
		}
		StringBuilder sb = new StringBuilder(s.length() + 8);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '\\' || c == '%' || c == '_') {
				sb.append('\\');
			}
			sb.append(c);
		}
		return sb.toString();
	}

	private static Object lookup(Map<String, Object> src, String name) {
		if (src.containsKey(name)) {
			return src.get(name);
		}
		for (Map.Entry<String, Object> e : src.entrySet()) {
			if (e.getKey() != null && e.getKey().equalsIgnoreCase(name)) {
				return e.getValue();
			}
		}
		return null;
	}

	private static Object first(Map<String, Object> src, String... keys) {
		for (String k : keys) {
			Object v = lookup(src, k);
			if (!isEmpty(v)) {
				return v;
			}
		}
		return null;
	}

	/** null / blank CharSequence / empty Collection|Map|array */
	public static boolean isEmpty(Object v) {
		if (v == null) {
			return true;
		}
		if (v instanceof CharSequence cs) {
			return cs.toString().isBlank();
		}
		if (v instanceof Collection<?> c) {
			return c.isEmpty();
		}
		if (v instanceof Map<?, ?> m) {
			return m.isEmpty();
		}
		if (v.getClass().isArray()) {
			return Array.getLength(v) == 0;
		}
		return false;
	}

	/** Keeps valid "col [asc|desc]" items from a comma-separated sort string. */
	public static String sanitizeSort(String sortColumns) {
		if (sortColumns == null || sortColumns.isBlank()) {
			return "";
		}
		StringBuilder out = new StringBuilder();
		for (String part : sortColumns.split(",")) {
			String p = part.trim().replaceAll("\\s+", " ");
			if (p.isEmpty() || !SAFE_SORT_PART.matcher(p).matches()) {
				continue;
			}
			String low = p.toLowerCase(Locale.ROOT);
			if (low.contains(";") || low.contains("--") || low.contains("/*") || low.contains("*/")
					|| low.contains("'") || low.contains("\"")) {
				continue;
			}
			String ident = low.split("\\s+")[0];
			String bare = ident.contains(".") ? ident.substring(ident.indexOf('.') + 1) : ident;
			if (SORT_DENY.contains(bare) || SORT_DENY.contains(ident)) {
				continue;
			}
			if (!out.isEmpty()) {
				out.append(", ");
			}
			out.append(p);
		}
		return out.toString();
	}

	/** Returns the normalized filter map. */
	public static Map<String, Object> peekPrepared(Map<String, ?> filters) {
		return SqlBuildUtils.prepareFilters(filters);
	}

	/** Normalizes a value into a list. */
	public static List<Object> asList(Object v) {
		return SqlBuildUtils.splitToList(v);
	}

	/** Removes ORDER BY / LIMIT clauses and their blocks from a template. */
	public static String stripOrderByAndLimit(String sql) {
		if (sql == null || sql.isBlank()) {
			return "";
		}
		List<String> blocks = new ArrayList<>();
		StringBuilder masked = new StringBuilder(sql.length());
		Matcher bm = BLOCK.matcher(sql);
		int last = 0;
		while (bm.find()) {
			masked.append(sql, last, bm.start());
			String block = bm.group(1);
			if (ORDER_OR_LIMIT_BLOCK.matcher(block).matches()) {
				masked.append(' ');
			} else {
				masked.append('\u0000').append(blocks.size()).append('\u0000');
				blocks.add(block);
			}
			last = bm.end();
		}
		masked.append(sql.substring(last));

		String s = ORDER_BY_CLAUSE.matcher(masked.toString()).replaceAll(" ");
		s = LIMIT_CLAUSE.matcher(s).replaceAll(" ");
		s = OFFSET_FETCH_CLAUSE.matcher(s).replaceAll(" ");
		s = FETCH_ONLY_CLAUSE.matcher(s).replaceAll(" ");
		for (int i = 0; i < blocks.size(); i++) {
			s = s.replace("\u0000" + i + "\u0000", "/~" + blocks.get(i) + "~/");
		}
		return s.replaceAll("\\s+", " ").trim();
	}

	/** {@code SELECT COUNT(*) FROM (<stripped template>) __cnt} */
	public static String wrapCount(String dataTemplate) {
		return "SELECT COUNT(*) FROM (" + stripOrderByAndLimit(dataTemplate) + ") __cnt";
	}
}
