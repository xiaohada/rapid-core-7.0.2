package cn.org.rapid_framework.jdbc.lob;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Normalizes JDBC row maps: unwraps LOBs, parses JSON columns and camelizes keys. */
public final class SqlRows {

	private SqlRows() {
	}

	public record Options(boolean camelCase, boolean unwrapLob, boolean parseJsonColumns) {
		public static Options defaults() {
			return new Options(true, true, parseJsonByDefault());
		}

		public static Options unwrapOnly() {
			return new Options(false, true, false);
		}

		private static boolean parseJsonByDefault() {
			return Boolean.parseBoolean(System.getProperty("rapid.lob.parseJsonColumns", "true"));
		}
	}

	public static Map<String, Object> normalize(Map<String, Object> row) {
		return normalize(row, Options.defaults());
	}

	public static Map<String, Object> normalize(Map<String, Object> row, Options opt) {
		if (row == null) {
			return null;
		}
		Options o = opt == null ? Options.defaults() : opt;
		Map<String, Object> out = new LinkedHashMap<>(row.size());
		for (Map.Entry<String, Object> e : row.entrySet()) {
			String key = e.getKey();
			Object val = e.getValue();
			if (o.unwrapLob()) {
				val = LobValues.unwrap(val);
			}
			if (o.parseJsonColumns() && LobLimits.looksLikeJsonColumn(key) && val instanceof String s
					&& JsonTexts.looksLikeJsonText(s)) {
				try {
					val = JsonTexts.parse(s);
				} catch (LobException ignore) {
					/* Keep original text on parse failure */
				}
			}
			String outKey = o.camelCase() ? toCamel(key) : key;
			out.put(outKey, val);
		}
		return out;
	}

	public static List<Map<String, Object>> normalizeAll(List<Map<String, Object>> rows) {
		return normalizeAll(rows, Options.defaults());
	}

	public static List<Map<String, Object>> normalizeAll(List<Map<String, Object>> rows, Options opt) {
		if (rows == null || rows.isEmpty()) {
			return rows == null ? List.of() : rows;
		}
		List<Map<String, Object>> out = new ArrayList<>(rows.size());
		for (Map<String, Object> r : rows) {
			out.add(normalize(r, opt));
		}
		return out;
	}

	/** Unwraps LOB values only. */
	public static Map<String, Object> unwrapLobs(Map<String, Object> row) {
		return normalize(row, Options.unwrapOnly());
	}

	/** Parses JSON columns stored as strings. */
	public static Map<String, Object> parseJsonFields(Map<String, Object> row, String... columns) {
		if (row == null) {
			return null;
		}
		Map<String, Object> out = new LinkedHashMap<>(row);
		if (columns == null || columns.length == 0) {
			for (Map.Entry<String, Object> e : new ArrayList<>(out.entrySet())) {
				if (LobLimits.looksLikeJsonColumn(e.getKey()) && e.getValue() instanceof String s) {
					out.put(e.getKey(), safeParse(s));
				}
			}
			return out;
		}
		for (String col : columns) {
			if (col == null) {
				continue;
			}
			Object v = getIgnoreCase(out, col);
			if (v instanceof String s) {
				putIgnoreCase(out, col, safeParse(s));
			}
		}
		return out;
	}

	private static Object safeParse(String s) {
		try {
			return JsonTexts.parse(s);
		} catch (LobException e) {
			return s;
		}
	}

	private static Object getIgnoreCase(Map<String, Object> m, String key) {
		if (m.containsKey(key)) {
			return m.get(key);
		}
		for (Map.Entry<String, Object> e : m.entrySet()) {
			if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
				return e.getValue();
			}
		}
		return null;
	}

	private static void putIgnoreCase(Map<String, Object> m, String key, Object val) {
		if (m.containsKey(key)) {
			m.put(key, val);
			return;
		}
		for (String k : m.keySet()) {
			if (k != null && k.equalsIgnoreCase(key)) {
				m.put(k, val);
				return;
			}
		}
		m.put(key, val);
	}

	static String toCamel(String s) {
		if (s == null || s.indexOf('_') < 0) {
			return s;
		}
		String[] p = s.toLowerCase(Locale.ROOT).split("_");
		StringBuilder sb = new StringBuilder(p[0]);
		for (int i = 1; i < p.length; i++) {
			if (p[i].isEmpty()) {
				continue;
			}
			sb.append(Character.toUpperCase(p[i].charAt(0))).append(p[i].substring(1));
		}
		return sb.toString();
	}
}
