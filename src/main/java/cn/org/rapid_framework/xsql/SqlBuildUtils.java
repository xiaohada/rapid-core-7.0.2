package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.lob.LobBinder;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Filter prefix parser and JPA field/column metadata helper for Xsql templates. */
public final class SqlBuildUtils {

	/** Default IN/NOTIN item limit. */
	public static final int MAX_IN_ITEMS = 10_000;

	/** Returns the IN/NOTIN item limit from -Drapid.xsql.maxInItems (non-positive means unlimited). */
	public static int maxInItems() {
		String v = System.getProperty("rapid.xsql.maxInItems");
		if (v == null || v.isBlank()) {
			return MAX_IN_ITEMS;
		}
		try {
			return Integer.parseInt(v.trim());
		} catch (NumberFormatException e) {
			return MAX_IN_ITEMS;
		}
	}

	private static final Pattern PREFIX = Pattern.compile(
			"^(?i)(S|LK|LIKE|LLK|RLK|GT|GTE|LT|LTE|NE|IN|NOTIN|NULL|NOTNULL|BETWEEN|REGEXP)_(.+)$");
	private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
	private static final Pattern SAFE_ALIAS = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
	private static final Map<Class<?>, Map<String, String>> FIELD_INDEX = new ConcurrentHashMap<>();
	private static final Map<Class<?>, String> TABLE_INDEX = new ConcurrentHashMap<>();

	private SqlBuildUtils() {
	}

	public record Cond(String sql, List<Object> args) {
	}

	/** Returns @Table name or snake_case class name. */
	public static String tableName(Class<?> entityClass) {
		return TABLE_INDEX.computeIfAbsent(entityClass, c -> {
			Table t = c.getAnnotation(Table.class);
			String name = (t != null && t.name() != null && !t.name().isBlank())
					? t.name() : camelToSnake(c.getSimpleName());
			if (!name.matches("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?$")) {
				throw new XsqlException("invalid SQL table name: " + name);
			}
			return name;
		});
	}

	/** Returns the property-to-column map for an entity. */
	public static Map<String, String> fieldColumns(Class<?> entityClass) {
		return FIELD_INDEX.computeIfAbsent(entityClass, SqlBuildUtils::indexFields);
	}

	public static void clearMetaCache() {
		FIELD_INDEX.clear();
		TABLE_INDEX.clear();
	}

	private static Map<String, String> indexFields(Class<?> c) {
		List<Class<?>> chain = new ArrayList<>();
		for (Class<?> cur = c; cur != null && cur != Object.class; cur = cur.getSuperclass()) {
			chain.add(cur);
		}
		Collections.reverse(chain);
		Map<String, String> m = new LinkedHashMap<>();
		for (Class<?> cur : chain) {
			for (Field f : cur.getDeclaredFields()) {
				if (Modifier.isStatic(f.getModifiers()) || f.getAnnotation(Transient.class) != null) {
					continue;
				}
				/* Check field @Column, then getter @Column */
				Column col = f.getAnnotation(Column.class);
				if (col == null || col.name() == null || col.name().isBlank()) {
					Column onGetter = columnOnGetter(cur, f.getName());
					if (onGetter != null) {
						col = onGetter;
					}
				}
				String colName = (col != null && col.name() != null && !col.name().isBlank()) ? col.name()
						: camelToSnake(f.getName());
				m.put(f.getName(), colName);
			}
		}
		return Collections.unmodifiableMap(m);
	}

	/** Reads @Column from getXxx / isXxx. */
	private static Column columnOnGetter(Class<?> type, String fieldName) {
		if (type == null || fieldName == null || fieldName.isBlank()) {
			return null;
		}
		String cap = Character.toUpperCase(fieldName.charAt(0)) + fieldName.substring(1);
		for (String prefix : List.of("get", "is")) {
			try {
				java.lang.reflect.Method m = type.getMethod(prefix + cap);
				Column c = m.getAnnotation(Column.class);
				if (c != null) {
					return c;
				}
			} catch (NoSuchMethodException ignore) {
				/* try next */
			}
		}
		return null;
	}

	/** Normalizes filter keys, expands BETWEEN and IN values. */
	public static Map<String, Object> prepareFilters(Map<String, ?> filters) {
		Map<String, Object> out = new LinkedHashMap<>();
		if (filters == null || filters.isEmpty()) {
			return out;
		}
		filters.forEach((k, v) -> {
			if (k != null) {
				String ck = canonicalizeFilterKey(k);
				out.put(ck, LobBinder.toBindableForColumn(ck, v));
			}
		});
		List<String> keys = new ArrayList<>(out.keySet());
		for (String key : keys) {
			Matcher m = PREFIX.matcher(key);
			if (!m.matches()) {
				continue;
			}
			String prefix = m.group(1).toUpperCase(Locale.ROOT);
			Object val = out.get(key);
			if ("BETWEEN".equals(prefix)) {
				/* Skip expanded BETWEEN endpoints */
				if (!key.endsWith("_start") && !key.endsWith("_end")
						&& !key.endsWith("_1") && !key.endsWith("_2")) {
					expandBetween(out, key, val);
				}
			} else if ("IN".equals(prefix) || "NOTIN".equals(prefix)) {
				List<Object> list = splitToList(val);
				int limit = maxInItems();
				if (limit > 0 && list.size() > limit) {
					list = new ArrayList<>(list.subList(0, limit));
				}
				out.put(key, list);
			}
		}
		return out;
	}

	/** Puts a non-empty value under a canonicalized key. */
	public static void putPresent(Map<String, Object> filters, String key, Object value) {
		if (filters == null || key == null || key.isBlank() || RapidXsqlBuilder.isEmpty(value)) {
			return;
		}
		filters.put(canonicalizeFilterKey(key), value);
	}

	/** Builds a filter map from key/value pairs, skipping empty values. */
	public static Map<String, Object> filtersOf(Object... keyValues) {
		Map<String, Object> out = new LinkedHashMap<>();
		if (keyValues == null || keyValues.length == 0) {
			return out;
		}
		if ((keyValues.length & 1) != 0) {
			throw new IllegalArgumentException("filtersOf requires even number of arguments (key,value pairs)");
		}
		for (int i = 0; i < keyValues.length; i += 2) {
			Object k = keyValues[i];
			if (k == null) {
				continue;
			}
			putPresent(out, String.valueOf(k), keyValues[i + 1]);
		}
		return out;
	}

	/** Uppercases the prefix of a filter key; control keys are returned unchanged. */
	public static String canonicalizeFilterKey(String key) {
		if (key == null || key.isEmpty()) {
			return key;
		}
		Matcher m = PREFIX.matcher(key);
		if (!m.matches()) {
			return key;
		}
		return m.group(1).toUpperCase(Locale.ROOT) + "_" + m.group(2);
	}

	private static void expandBetween(Map<String, Object> out, String key, Object val) {
		String startKey = key + "_start";
		String endKey = key + "_end";
		/* Legacy _1/_2 endpoint keys */
		String startKey1 = key + "_1";
		String endKey2 = key + "_2";
		if (out.containsKey(startKey) && out.containsKey(endKey)) {
			return;
		}
		if (out.containsKey(startKey1) && out.containsKey(endKey2)) {
			out.putIfAbsent(startKey, out.get(startKey1));
			out.putIfAbsent(endKey, out.get(endKey2));
			return;
		}
		List<Object> parts = splitToList(val);
		if (parts.size() >= 2) {
			out.put(startKey, parts.get(0));
			out.put(endKey, parts.get(1));
			out.put(startKey1, parts.get(0));
			out.put(endKey2, parts.get(1));
		}
	}

	public static String queryLkSql(Class<?> entityClass, String alias, Map<String, ?> query) {
		return filterByPrefix(entityClass, alias, query, "LK", "LIKE", "LLK", "RLK");
	}

	public static String queryEqSql(Class<?> entityClass, String alias, Map<String, ?> query) {
		return filterByPrefix(entityClass, alias, query, "S");
	}

	public static String queryInSql(Class<?> entityClass, String alias, Map<String, ?> query) {
		return filterByPrefix(entityClass, alias, query, "IN", "NOTIN");
	}

	private static String filterByPrefix(Class<?> entityClass, String alias, Map<String, ?> query,
			String... prefixes) {
		if (query == null || query.isEmpty() || prefixes == null || prefixes.length == 0) {
			return "";
		}
		Map<String, Object> subset = new LinkedHashMap<>();
		for (Map.Entry<String, ?> e : query.entrySet()) {
			String key = e.getKey();
			if (key == null) {
				continue;
			}
			Matcher m = PREFIX.matcher(key);
			if (!m.matches()) {
				continue;
			}
			String p = m.group(1);
			for (String want : prefixes) {
				if (want.equalsIgnoreCase(p)) {
					subset.put(key, e.getValue());
					break;
				}
			}
		}
		return buildNamedQueryConditions(entityClass, alias, subset);
	}

	/** Builds a multi-column OR LIKE block. */
	public static String orLike(String alias, String filterKey, String... columns) {
		return orOp(alias, filterKey, "LIKE", columns);
	}

	/** Builds a multi-column OR equality block. */
	public static String orEq(String alias, String filterKey, String... columns) {
		return orOp(alias, filterKey, "=", columns);
	}

	private static String orOp(String alias, String filterKey, String op, String... columns) {
		if (columns == null || columns.length == 0 || filterKey == null || filterKey.isBlank()) {
			return "";
		}
		String a = qualifyAlias(alias);
		String ph = "{" + filterKey + "}";
		StringBuilder sb = new StringBuilder("/~ AND (");
		boolean any = false;
		for (String col : columns) {
			if (col == null || !SAFE_IDENT.matcher(col).matches()) {
				continue;
			}
			if (any) {
				sb.append(" OR ");
			}
			any = true;
			sb.append(a).append(safeIdent(col)).append(' ').append(op).append(' ').append(ph);
		}
		if (!any) {
			return "";
		}
		return sb.append(") ~/").toString();
	}

	/** Builds /~ ... ~/ conditions from an entity field whitelist. */
	public static String buildNamedQueryConditions(Class<?> entityClass, String alias, Map<String, ?> query) {
		if (entityClass == null || query == null || query.isEmpty()) {
			return "";
		}
		Map<String, String> fields = fieldColumns(entityClass);
		StringBuilder sql = new StringBuilder();
		for (Map.Entry<String, ?> e : query.entrySet()) {
			String key = e.getKey();
			if (key == null || isControlKey(key)) {
				continue;
			}
			Matcher m = PREFIX.matcher(key);
			if (!m.matches()) {
				continue;
			}
			String prefix = m.group(1).toUpperCase(Locale.ROOT);
			String field = m.group(2);
			/* Skip expanded BETWEEN endpoints */
			if (key.endsWith("_start") || key.endsWith("_end") || key.endsWith("_1") || key.endsWith("_2")) {
				continue;
			}
			if (("NULL".equals(prefix) || "NOTNULL".equals(prefix)) && !truthy(e.getValue())) {
				continue;
			}
			String col = resolveColumn(fields, field);
			if (col == null) {
				continue;
			}
			appendNamedClause(sql, prefix, key, qualify(alias, col));
		}
		return sql.toString();
	}

	/** Builds /~ ... ~/ conditions from key suffixes used as column names. */
	public static String buildNamedConditionsByKeys(String alias, Map<String, ?> query) {
		if (query == null || query.isEmpty()) {
			return "";
		}
		StringBuilder sql = new StringBuilder();
		for (Map.Entry<String, ?> e : query.entrySet()) {
			String key = e.getKey();
			if (key == null || isControlKey(key)) {
				continue;
			}
			Matcher m = PREFIX.matcher(key);
			if (!m.matches()) {
				continue;
			}
			String prefix = m.group(1).toUpperCase(Locale.ROOT);
			if ("LK".equals(prefix) || "LIKE".equals(prefix) || "LLK".equals(prefix) || "RLK".equals(prefix)) {
				continue;
			}
			if (key.endsWith("_start") || key.endsWith("_end") || key.endsWith("_1") || key.endsWith("_2")) {
				continue;
			}
			if (("NULL".equals(prefix) || "NOTNULL".equals(prefix)) && !truthy(e.getValue())) {
				continue;
			}
			String col = m.group(2);
			if (col == null || !SAFE_IDENT.matcher(col).matches()) {
				continue;
			}
			appendNamedClause(sql, prefix, key, qualify(alias, col));
		}
		return sql.toString();
	}

	private static void appendNamedClause(StringBuilder sql, String prefix, String key, String qcol) {
		String ph = "{" + key + "}";
		switch (prefix) {
		case "S" -> sql.append("/~ and ").append(qcol).append(" = ").append(ph).append(" ~/");
		case "LK", "LIKE", "LLK", "RLK" -> sql.append("/~ and ")
				.append(cn.org.rapid_framework.jdbc.dialect.Dialects.current().likeMatch(qcol, ph))
				.append(" ~/");
		case "GT" -> sql.append("/~ and ").append(qcol).append(" > ").append(ph).append(" ~/");
		case "GTE" -> sql.append("/~ and ").append(qcol).append(" >= ").append(ph).append(" ~/");
		case "LT" -> sql.append("/~ and ").append(qcol).append(" < ").append(ph).append(" ~/");
		case "LTE" -> sql.append("/~ and ").append(qcol).append(" <= ").append(ph).append(" ~/");
		case "NE" -> sql.append("/~ and ").append(qcol).append(" <> ").append(ph).append(" ~/");
		case "IN" -> sql.append("/~ and ").append(qcol).append(" IN (").append(ph).append(") ~/");
		case "NOTIN" -> sql.append("/~ and ").append(qcol).append(" NOT IN (").append(ph).append(") ~/");
		case "BETWEEN" -> sql.append("/~ and ").append(qcol).append(" BETWEEN {").append(key)
				.append("_start} AND {").append(key).append("_end} ~/");
		case "REGEXP" -> sql.append("/~ and ")
				.append(cn.org.rapid_framework.jdbc.dialect.Dialects.current().regexpMatch(qcol, ph))
				.append(" ~/");
		case "NULL" -> sql.append("/~ and ").append(qcol).append(" IS NULL ~/");
		case "NOTNULL" -> sql.append("/~ and ").append(qcol).append(" IS NOT NULL ~/");
		default -> {
		}
		}
	}

	/** Builds JDBC '?' conditions from an entity field whitelist. */
	public static Cond buildQueryConditions(Class<?> entityClass, String alias, Map<String, ?> query) {
		if (entityClass == null || query == null || query.isEmpty()) {
			return new Cond("", List.of());
		}
		Map<String, String> fields = fieldColumns(entityClass);
		StringBuilder sql = new StringBuilder();
		List<Object> args = new ArrayList<>();
		for (Map.Entry<String, ?> e : query.entrySet()) {
			String key = e.getKey();
			if (key == null || isControlKey(key)) {
				continue;
			}
			Matcher m = PREFIX.matcher(key);
			if (!m.matches()) {
				continue;
			}
			String prefix = m.group(1).toUpperCase(Locale.ROOT);
			String field = m.group(2);
			String col = resolveColumn(fields, field);
			if (col == null) {
				continue;
			}
			String qcol = qualify(alias, col);
			Object val = e.getValue();
			switch (prefix) {
			case "S" -> {
				if (RapidXsqlBuilder.isEmpty(val)) {
					continue;
				}
				sql.append(" AND ").append(qcol).append(" = ?");
				args.add(val);
			}
			case "LK", "LIKE" -> {
				if (RapidXsqlBuilder.isEmpty(val)) {
					continue;
				}
				sql.append(" AND ").append(
						cn.org.rapid_framework.jdbc.dialect.Dialects.current().likeMatch(qcol, "?"));
				args.add("%" + RapidXsqlBuilder.escapeLike(String.valueOf(val)) + "%");
			}
			case "LLK" -> {
				if (RapidXsqlBuilder.isEmpty(val)) {
					continue;
				}
				sql.append(" AND ").append(
						cn.org.rapid_framework.jdbc.dialect.Dialects.current().likeMatch(qcol, "?"));
				args.add("%" + RapidXsqlBuilder.escapeLike(String.valueOf(val)));
			}
			case "RLK" -> {
				if (RapidXsqlBuilder.isEmpty(val)) {
					continue;
				}
				sql.append(" AND ").append(
						cn.org.rapid_framework.jdbc.dialect.Dialects.current().likeMatch(qcol, "?"));
				args.add(RapidXsqlBuilder.escapeLike(String.valueOf(val)) + "%");
			}
			case "GT" -> appendCmp(sql, args, qcol, ">", val);
			case "GTE" -> appendCmp(sql, args, qcol, ">=", val);
			case "LT" -> appendCmp(sql, args, qcol, "<", val);
			case "LTE" -> appendCmp(sql, args, qcol, "<=", val);
			case "NE" -> appendCmp(sql, args, qcol, "<>", val);
			case "IN", "NOTIN" -> {
				List<Object> list = splitToList(val);
				if (list.isEmpty()) {
					continue;
				}
				int limit = maxInItems();
				if (limit > 0 && list.size() > limit) {
					list = list.subList(0, limit);
				}
				sql.append(" AND ").append(qcol).append("NOTIN".equals(prefix) ? " NOT IN (" : " IN (");
				for (int i = 0; i < list.size(); i++) {
					if (i > 0) {
						sql.append(',');
					}
					sql.append('?');
					args.add(list.get(i));
				}
				sql.append(')');
			}
			case "BETWEEN" -> {
				List<Object> list = splitToList(val);
				if (list.size() < 2) {
					continue;
				}
				sql.append(" AND ").append(qcol).append(" BETWEEN ? AND ?");
				args.add(list.get(0));
				args.add(list.get(1));
			}
			case "REGEXP" -> {
				if (RapidXsqlBuilder.isEmpty(val)) {
					continue;
				}
				sql.append(" AND ").append(
						cn.org.rapid_framework.jdbc.dialect.Dialects.current().regexpMatch(qcol, "?"));
				args.add(val);
			}
			case "NULL" -> {
				if (truthy(val)) {
					sql.append(" AND ").append(qcol).append(" IS NULL");
				}
			}
			case "NOTNULL" -> {
				if (truthy(val)) {
					sql.append(" AND ").append(qcol).append(" IS NOT NULL");
				}
			}
			default -> {
			}
			}
		}
		return new Cond(sql.toString(), List.copyOf(args));
	}

	/** Maps comma-separated sort fields to entity columns. */
	public static String sanitizeSortColumns(String orderName, Class<?> entityClass, String alias) {
		if (orderName == null || orderName.isBlank() || entityClass == null) {
			return "";
		}
		Map<String, String> fields = fieldColumns(entityClass);
		List<String> parts = new ArrayList<>();
		for (String raw : orderName.split(",")) {
			String token = raw.trim();
			String dir = "";
			int sp = token.indexOf(' ');
			if (sp > 0) {
				String d = token.substring(sp + 1).trim().toLowerCase(Locale.ROOT);
				token = token.substring(0, sp).trim();
				if ("asc".equals(d) || "desc".equals(d)) {
					dir = " " + d;
				}
			}
			if (token.isEmpty() || !SAFE_IDENT.matcher(token).matches()) {
				continue;
			}
			String col = resolveColumn(fields, token);
			if (col == null) {
				continue;
			}
			parts.add(qualify(alias, col) + dir);
		}
		return String.join(", ", parts);
	}

	private static void appendCmp(StringBuilder sql, List<Object> args, String qcol, String op, Object val) {
		if (RapidXsqlBuilder.isEmpty(val)) {
			return;
		}
		sql.append(" AND ").append(qcol).append(' ').append(op).append(" ?");
		args.add(val);
	}

	private static boolean isControlKey(String key) {
		String lower = key.toLowerCase(Locale.ROOT);
		return lower.equals("start") || lower.equals("limit") || lower.equals("order") || lower.equals("ordername")
				|| lower.equals("sortcolumns") || lower.equals("sort_columns") || lower.startsWith("link_");
	}

	static String resolveColumn(Map<String, String> fields, String fieldToken) {
		if (fieldToken == null || fieldToken.isBlank()) {
			return null;
		}
		if (fields.containsKey(fieldToken)) {
			return fields.get(fieldToken);
		}
		for (Map.Entry<String, String> e : fields.entrySet()) {
			if (e.getKey().equalsIgnoreCase(fieldToken)) {
				return e.getValue();
			}
			if (e.getValue().equalsIgnoreCase(fieldToken)) {
				return e.getValue();
			}
			if (e.getValue().replace("_", "").equalsIgnoreCase(fieldToken.replace("_", ""))) {
				return e.getValue();
			}
		}
		return null;
	}

	private static String qualify(String alias, String col) {
		String a = qualifyAlias(alias);
		return a + safeIdent(col);
	}

	private static String qualifyAlias(String alias) {
		if (alias == null || alias.isBlank()) {
			return "";
		}
		if (!SAFE_ALIAS.matcher(alias).matches()) {
			throw new XsqlException("invalid table alias: " + alias);
		}
		return alias + ".";
	}

	/**
	 * Validates a simple identifier and returns it unquoted.
	 * Identifiers are emitted raw so they fold consistently with unquoted DDL on every
	 * dialect (MySQL backticks and H2/PG/Oracle double quotes would otherwise mismatch
	 * case-folded column names).
	 */
	private static String safeIdent(String ident) {
		if (ident == null || !SAFE_IDENT.matcher(ident).matches()) {
			throw new XsqlException("invalid SQL identifier: " + ident);
		}
		return ident;
	}

	private static boolean truthy(Object v) {
		if (v == null) {
			return false;
		}
		if (v instanceof Boolean b) {
			return b;
		}
		if (v instanceof Number n) {
			return n.intValue() != 0;
		}
		String s = String.valueOf(v).trim().toLowerCase(Locale.ROOT);
		return "1".equals(s) || "true".equals(s) || "yes".equals(s) || "on".equals(s);
	}

	public static List<Object> splitToList(Object v) {
		if (v == null) {
			return List.of();
		}
		if (v instanceof Collection<?> c) {
			List<Object> out = new ArrayList<>(c.size());
			for (Object o : c) {
				if (!RapidXsqlBuilder.isEmpty(o)) {
					out.add(o);
				}
			}
			return out;
		}
		if (v.getClass().isArray()) {
			int n = Array.getLength(v);
			List<Object> out = new ArrayList<>(n);
			for (int i = 0; i < n; i++) {
				Object o = Array.get(v, i);
				if (!RapidXsqlBuilder.isEmpty(o)) {
					out.add(o);
				}
			}
			return out;
		}
		List<Object> out = new ArrayList<>();
		for (String p : String.valueOf(v).split(",")) {
			if (!p.isBlank()) {
				out.add(p.trim());
			}
		}
		return out;
	}

	private static String camelToSnake(String s) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < s.length(); i++) {
			char ch = s.charAt(i);
			if (Character.isUpperCase(ch) && i > 0) {
				sb.append('_');
			}
			sb.append(Character.toLowerCase(ch));
		}
		return sb.toString();
	}
}
