package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.lob.SqlRows;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/** Attaches batch-loaded child rows to parent rows. */
public final class XSqlBatchLinker {

	/** Executes a batch SQL and returns rows. */
	@FunctionalInterface
	public interface RowQuery {
		List<Map<String, Object>> query(String sql, List<Object> args);
	}

	private XSqlBatchLinker() {
	}

	/** Attaches child rows for active BATCH links. */
	public static void attach(XSqlTemplate tpl, Set<String> active, List<Map<String, Object>> rows, RowQuery query) {
		attach(tpl, active, rows, query, null);
	}

	/** Attaches child rows with an optional child key mapper. */
	public static void attach(XSqlTemplate tpl, Set<String> active, List<Map<String, Object>> rows, RowQuery query,
			UnaryOperator<Map<String, Object>> childKeyMapper) {
		if (tpl == null || active == null || active.isEmpty() || rows == null || rows.isEmpty() || query == null) {
			return;
		}
		for (String name : active) {
			XSqlTemplate.Link link = tpl.links().get(name);
			if (link == null || !link.isBatch()) {
				continue;
			}
			attachOne(link, rows, query, childKeyMapper);
		}
	}

	private static void attachOne(XSqlTemplate.Link link, List<Map<String, Object>> rows, RowQuery query,
			UnaryOperator<Map<String, Object>> childKeyMapper) {
		Set<Object> keys = new LinkedHashSet<>();
		for (Map<String, Object> row : rows) {
			Object v = getIgnoreCase(row, link.ownerKey());
			if (v != null) {
				keys.add(v);
			}
		}
		if (keys.isEmpty()) {
			for (Map<String, Object> row : rows) {
				row.put(link.resultKey(), List.of());
			}
			return;
		}
		if (keys.size() > XSqlBuilder.maxLinkIds()) {
			throw new XsqlException("parent keys for link query exceed the limit of " + XSqlBuilder.maxLinkIds() + "; reduce limit and retry");
		}

		XSqlBuilder.Fragment frag = XSqlBuilder.expandFragment(link.batchSql(),
				Map.of("IN_linkIds", new ArrayList<>(keys)));
		List<Map<String, Object>> children = query.query(frag.sql(), frag.args());
		if (children == null) {
			children = List.of();
		}

		Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
		for (Map<String, Object> child : children) {
			Map<String, Object> c = childKeyMapper == null ? child : childKeyMapper.apply(child);
			Object k = getIgnoreCase(c, link.childKey());
			if (k != null) {
				grouped.computeIfAbsent(String.valueOf(k), x -> new ArrayList<>()).add(c);
			}
		}
		for (Map<String, Object> row : rows) {
			Object owner = getIgnoreCase(row, link.ownerKey());
			row.put(link.resultKey(),
					owner == null ? List.of() : grouped.getOrDefault(String.valueOf(owner), List.of()));
		}
	}

	/** Normalizes a JDBC row map. */
	public static Map<String, Object> toCamelKeys(Map<String, Object> row) {
		if (row == null || row.isEmpty()) {
			return row == null ? Map.of() : row;
		}
		return SqlRows.normalize(row);
	}

	static Object getIgnoreCase(Map<String, Object> row, String key) {
		if (row == null || key == null) {
			return null;
		}
		if (row.containsKey(key)) {
			return row.get(key);
		}
		for (Map.Entry<String, Object> e : row.entrySet()) {
			if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
				return e.getValue();
			}
		}
		String camel = snakeToCamel(key);
		if (!camel.equals(key) && row.containsKey(camel)) {
			return row.get(camel);
		}
		String snake = camelToSnake(key);
		if (!snake.equals(key) && row.containsKey(snake)) {
			return row.get(snake);
		}
		return null;
	}

	static String snakeToCamel(String s) {
		if (s == null || s.isEmpty() || s.indexOf('_') < 0) {
			return s;
		}
		StringBuilder sb = new StringBuilder(s.length());
		boolean up = false;
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (c == '_') {
				up = true;
			} else if (up) {
				sb.append(Character.toUpperCase(c));
				up = false;
			} else {
				sb.append(c);
			}
		}
		return sb.toString();
	}

	static String camelToSnake(String s) {
		if (s == null || s.isEmpty()) {
			return s;
		}
		StringBuilder sb = new StringBuilder(s.length() + 4);
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			if (Character.isUpperCase(c) && i > 0) {
				sb.append('_');
			}
			sb.append(Character.toLowerCase(c));
		}
		return sb.toString();
	}

	/** Returns active BATCH link names. */
	public static List<String> batchLinkNames(XSqlTemplate tpl, Set<String> active) {
		if (tpl == null || active == null || active.isEmpty()) {
			return List.of();
		}
		List<String> out = new ArrayList<>();
		for (String n : active) {
			XSqlTemplate.Link l = tpl.links().get(n);
			if (l != null && l.isBatch()) {
				out.add(n);
			}
		}
		return List.copyOf(out);
	}
}
