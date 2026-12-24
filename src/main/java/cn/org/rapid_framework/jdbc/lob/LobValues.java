package cn.org.rapid_framework.jdbc.lob;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringWriter;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.sql.Blob;
import java.sql.Clob;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLXML;
import java.util.Base64;

/**
 * BLOB / CLOB / streaming large object reads (with size limits). For writes see {@link LobBinder}.
 */
public final class LobValues {

	private LobValues() {
	}

	/** Unwraps Blob, Clob, SQLXML and JsonValue into Java values. */
	public static Object unwrap(Object value) {
		if (value == null) {
			return null;
		}
		try {
			if (value instanceof JsonTexts.JsonValue jv) {
				return jv.asText();
			}
			if (value instanceof byte[] b) {
				ensureBlobSize(b.length);
				return b;
			}
			if (value instanceof Blob blob) {
				return readBlob(blob);
			}
			if (value instanceof Clob clob) {
				return readClob(clob);
			}
			if (value instanceof SQLXML xml) {
				String t = xml.getString();
				ensureClobSize(t == null ? 0 : t.length());
				return t;
			}
			if (value instanceof InputStream in) {
				return readBytes(in, LobLimits.maxBlobBytes());
			}
			if (value instanceof Reader r) {
				return readChars(r, LobLimits.maxClobChars());
			}
			return value;
		} catch (SQLException | IOException e) {
			throw new LobException("failed to unwrap large object: " + e.getMessage(), e);
		}
	}

	public static byte[] asBytes(Object value) {
		Object u = unwrap(value);
		if (u == null) {
			return null;
		}
		if (u instanceof byte[] b) {
			return b;
		}
		if (u instanceof String s) {
			/* Keeps Base64 text as-is when stored in the database */
			String t = s.trim();
			if (t.startsWith("base64:")) {
				return Base64.getDecoder().decode(t.substring(7));
			}
			return s.getBytes(StandardCharsets.UTF_8);
		}
		throw new LobException("cannot convert to byte[]: " + u.getClass().getName());
	}

	public static String asString(Object value) {
		return asString(value, StandardCharsets.UTF_8);
	}

	public static String asString(Object value, Charset charset) {
		Object u = unwrap(value);
		if (u == null) {
			return null;
		}
		if (u instanceof String s) {
			return s;
		}
		if (u instanceof byte[] b) {
			return new String(b, charset == null ? StandardCharsets.UTF_8 : charset);
		}
		return String.valueOf(u);
	}

	public static byte[] getBlob(ResultSet rs, String column) throws SQLException {
		Blob blob = rs.getBlob(column);
		if (blob == null || rs.wasNull()) {
			return null;
		}
		try {
			return readBlob(blob);
		} catch (IOException e) {
			throw new LobException("failed to read BLOB column: " + column, e);
		}
	}

	public static byte[] getBlob(ResultSet rs, int index) throws SQLException {
		Blob blob = rs.getBlob(index);
		if (blob == null || rs.wasNull()) {
			return null;
		}
		try {
			return readBlob(blob);
		} catch (IOException e) {
			throw new LobException("failed to read BLOB column: #" + index, e);
		}
	}

	public static String getClob(ResultSet rs, String column) throws SQLException {
		Clob clob = rs.getClob(column);
		if (clob == null || rs.wasNull()) {
			return null;
		}
		try {
			return readClob(clob);
		} catch (IOException e) {
			throw new LobException("failed to read CLOB column: " + column, e);
		}
	}

	public static String getClob(ResultSet rs, int index) throws SQLException {
		Clob clob = rs.getClob(index);
		if (clob == null || rs.wasNull()) {
			return null;
		}
		try {
			return readClob(clob);
		} catch (IOException e) {
			throw new LobException("failed to read CLOB column: #" + index, e);
		}
	}

	/** MySQL JSON / TEXT: prefer getString, then fall back to Clob */
	public static String getJsonText(ResultSet rs, String column) throws SQLException {
		try {
			String s = rs.getString(column);
			if (s != null) {
				ensureJsonSize(s.length());
				return s;
			}
		} catch (SQLException ignore) {
			/* fall through */
		}
		return getClob(rs, column);
	}

	public static Object getJson(ResultSet rs, String column) throws SQLException {
		String text = getJsonText(rs, column);
		if (text == null || text.isBlank()) {
			return null;
		}
		return JsonTexts.parse(text);
	}

	private static byte[] readBlob(Blob blob) throws SQLException, IOException {
		long len = blob.length();
		ensureBlobSize(len);
		if (len == 0) {
			return new byte[0];
		}
		if (len <= Integer.MAX_VALUE) {
			return blob.getBytes(1, (int) len);
		}
		try (InputStream in = blob.getBinaryStream()) {
			return readBytes(in, LobLimits.maxBlobBytes());
		}
	}

	private static String readClob(Clob clob) throws SQLException, IOException {
		long len = clob.length();
		ensureClobSize(len);
		if (len == 0) {
			return "";
		}
		if (len <= Integer.MAX_VALUE) {
			return clob.getSubString(1, (int) len);
		}
		try (Reader r = clob.getCharacterStream()) {
			return readChars(r, LobLimits.maxClobChars());
		}
	}

	public static byte[] readBytes(InputStream in, long max) throws IOException {
		if (in == null) {
			return null;
		}
		ByteArrayOutputStream bos = new ByteArrayOutputStream(Math.min(8192, (int) Math.min(max, 8192)));
		byte[] buf = new byte[8192];
		long total = 0;
		int n;
		while ((n = in.read(buf)) >= 0) {
			total += n;
			if (total > max) {
				throw new LobException("BLOB exceeds the limit of " + max + " bytes");
			}
			bos.write(buf, 0, n);
		}
		return bos.toByteArray();
	}

	public static String readChars(Reader r, long max) throws IOException {
		if (r == null) {
			return null;
		}
		StringWriter sw = new StringWriter(Math.min(8192, (int) Math.min(max, 8192)));
		char[] buf = new char[4096];
		long total = 0;
		int n;
		while ((n = r.read(buf)) >= 0) {
			total += n;
			if (total > max) {
				throw new LobException("CLOB exceeds the limit of " + max + " characters");
			}
			sw.write(buf, 0, n);
		}
		return sw.toString();
	}

	private static void ensureBlobSize(long len) {
		if (len < 0) {
			throw new LobException("invalid BLOB length");
		}
		if (len > LobLimits.maxBlobBytes()) {
			throw new LobException("BLOB exceeds the limit of " + LobLimits.maxBlobBytes() + " bytes");
		}
	}

	private static void ensureClobSize(long len) {
		if (len < 0) {
			throw new LobException("invalid CLOB length");
		}
		if (len > LobLimits.maxClobChars()) {
			throw new LobException("CLOB exceeds the limit of " + LobLimits.maxClobChars() + " characters");
		}
	}

	private static void ensureJsonSize(long len) {
		if (len > LobLimits.maxJsonChars()) {
			throw new LobException("JSON exceeds the limit of " + LobLimits.maxJsonChars() + " characters");
		}
	}
}
