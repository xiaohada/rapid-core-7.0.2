package cn.org.rapid_framework.jdbc.lob;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.Reader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Types;
import java.util.Collection;
import java.util.Map;

/** JDBC 4 streaming binders for BLOB, CLOB and JSON. */
public final class LobBinder {

	public enum Dialect {
		GENERIC, MYSQL, POSTGRES, ORACLE
	}

	private LobBinder() {
	}

	public static void setBlob(PreparedStatement ps, int index, byte[] bytes) throws SQLException {
		if (bytes == null) {
			ps.setNull(index, Types.BLOB);
			return;
		}
		if (bytes.length > LobLimits.maxBlobBytes()) {
			throw new LobException("BLOB exceeds the limit of " + LobLimits.maxBlobBytes() + " bytes");
		}
		ps.setBinaryStream(index, new ByteArrayInputStream(bytes), bytes.length);
	}

	public static void setBlob(PreparedStatement ps, int index, InputStream in, long length) throws SQLException {
		if (in == null) {
			ps.setNull(index, Types.BLOB);
			return;
		}
		if (length > LobLimits.maxBlobBytes()) {
			throw new LobException("BLOB exceeds the limit of " + LobLimits.maxBlobBytes() + " bytes");
		}
		if (length >= 0) {
			ps.setBinaryStream(index, in, length);
		} else {
			ps.setBinaryStream(index, in);
		}
	}

	public static void setClob(PreparedStatement ps, int index, String text) throws SQLException {
		if (text == null) {
			ps.setNull(index, Types.CLOB);
			return;
		}
		if (text.length() > LobLimits.maxClobChars()) {
			throw new LobException("CLOB exceeds the limit of " + LobLimits.maxClobChars() + " characters");
		}
		ps.setCharacterStream(index, new StringReader(text), text.length());
	}

	public static void setClob(PreparedStatement ps, int index, Reader reader, long length) throws SQLException {
		if (reader == null) {
			ps.setNull(index, Types.CLOB);
			return;
		}
		if (length > LobLimits.maxClobChars()) {
			throw new LobException("CLOB exceeds the limit of " + LobLimits.maxClobChars() + " characters");
		}
		if (length >= 0) {
			ps.setCharacterStream(index, reader, length);
		} else {
			ps.setCharacterStream(index, reader);
		}
	}

	/** Writes a Map/List/JsonValue/String into a JSON column */
	public static void setJson(PreparedStatement ps, int index, Object value) throws SQLException {
		setJson(ps, index, value, Dialect.GENERIC);
	}

	public static void setJson(PreparedStatement ps, int index, Object value, Dialect dialect) throws SQLException {
		if (value == null) {
			ps.setNull(index, Types.VARCHAR);
			return;
		}
		String json = JsonTexts.toJson(value);
		Dialect d = dialect == null ? Dialect.GENERIC : dialect;
		switch (d) {
		case POSTGRES -> ps.setObject(index, json, Types.OTHER);
		case ORACLE -> ps.setCharacterStream(index, new StringReader(json), json.length());
		default -> ps.setString(index, json); /* MySQL JSON / TEXT / VARCHAR */
		}
	}

	/** Binds a value by type (BLOB, CLOB, JSON or setObject). */
	public static void set(PreparedStatement ps, int index, Object value) throws SQLException {
		set(ps, index, value, Dialect.GENERIC);
	}

	public static void set(PreparedStatement ps, int index, Object value, Dialect dialect) throws SQLException {
		if (value == null) {
			ps.setObject(index, null);
			return;
		}
		if (value instanceof JsonTexts.JsonValue || value instanceof Map<?, ?> || value instanceof Collection<?>) {
			setJson(ps, index, value, dialect);
			return;
		}
		if (value instanceof byte[] b) {
			setBlob(ps, index, b);
			return;
		}
		if (value instanceof InputStream in) {
			setBlob(ps, index, in, -1);
			return;
		}
		if (value instanceof Reader r) {
			setClob(ps, index, r, -1);
			return;
		}
		if (value instanceof CharSequence cs && cs.length() > 4000) {
			setClob(ps, index, cs.toString());
			return;
		}
		ps.setObject(index, value);
	}

	/** Normalizes a bind value and checks LOB limits. */
	public static Object toBindable(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof JsonTexts.JsonValue jv) {
			return jv.asText();
		}
		if (value instanceof byte[] b) {
			if (b.length > LobLimits.maxBlobBytes()) {
				throw new LobException("BLOB exceeds the limit of " + LobLimits.maxBlobBytes() + " bytes");
			}
			return b;
		}
		if (value instanceof CharSequence cs) {
			String s = cs.toString();
			if (s.length() > LobLimits.maxClobChars()) {
				throw new LobException("CLOB exceeds the limit of " + LobLimits.maxClobChars() + " characters");
			}
			return s;
		}
		return value;
	}

	/** Serializes Map/List values for JSON-looking columns. */
	public static Object toBindableForColumn(String columnOrParam, Object value) {
		if (value != null && LobLimits.looksLikeJsonColumn(columnOrParam)
				&& (value instanceof Map<?, ?> || value instanceof Collection<?>)) {
			return JsonTexts.toJson(value);
		}
		return toBindable(value);
	}

	/** UTF-8 text to BLOB bytes */
	public static byte[] utf8Bytes(String text) {
		return text == null ? null : text.getBytes(StandardCharsets.UTF_8);
	}
}
