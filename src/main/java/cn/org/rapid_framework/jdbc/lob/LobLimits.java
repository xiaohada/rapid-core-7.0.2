package cn.org.rapid_framework.jdbc.lob;

/** Upper bounds for LOB and JSON values, configurable via system properties. */
public final class LobLimits {

	public static final long DEFAULT_MAX_BLOB_BYTES = 16L * 1024 * 1024;
	public static final long DEFAULT_MAX_CLOB_CHARS = 2_000_000L;
	public static final long DEFAULT_MAX_JSON_CHARS = 1_000_000L;

	private LobLimits() {
	}

	public static long maxBlobBytes() {
		return longProp("rapid.lob.maxBlobBytes", DEFAULT_MAX_BLOB_BYTES);
	}

	public static long maxClobChars() {
		return longProp("rapid.lob.maxClobChars", DEFAULT_MAX_CLOB_CHARS);
	}

	public static long maxJsonChars() {
		return longProp("rapid.lob.maxJsonChars", DEFAULT_MAX_JSON_CHARS);
	}

	/** Whether a column name looks like a JSON column ({@code xxx_json} / {@code xxxJson} / Json suffix) */
	public static boolean looksLikeJsonColumn(String column) {
		if (column == null || column.isBlank()) {
			return false;
		}
		String c = column.trim();
		if (c.regionMatches(true, c.length() - 5, "_json", 0, 5)) {
			return true;
		}
		return c.length() >= 4 && c.regionMatches(true, c.length() - 4, "Json", 0, 4);
	}

	private static long longProp(String key, long def) {
		String v = System.getProperty(key);
		if (v == null || v.isBlank()) {
			return def;
		}
		try {
			long n = Long.parseLong(v.trim());
			return n > 0 ? n : def;
		} catch (NumberFormatException e) {
			return def;
		}
	}
}
