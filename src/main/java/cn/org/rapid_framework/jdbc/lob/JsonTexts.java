package cn.org.rapid_framework.jdbc.lob;

import java.lang.reflect.Array;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal JSON encoder/decoder for Map, List and scalar values. */
public final class JsonTexts {

	private JsonTexts() {
	}

	/** Binding wrapper: serialized to a JSON string on write */
	public record JsonValue(Object value) {
		public String asText() {
			return toJson(value);
		}
	}

	public static JsonValue wrap(Object value) {
		return new JsonValue(value);
	}

	public static String toJson(Object value) {
		if (value == null) {
			return "null";
		}
		if (value instanceof JsonValue jv) {
			return toJson(jv.value());
		}
		if (value instanceof CharSequence cs) {
			String s = cs.toString().trim();
			if (s.length() > LobLimits.maxJsonChars()) {
				throw new LobException("JSON exceeds the limit of " + LobLimits.maxJsonChars() + " characters");
			}
			/* Already JSON text */
			if (looksLikeJsonText(s)) {
				return s;
			}
			return quote(s);
		}
		StringBuilder sb = new StringBuilder(64);
		write(sb, value, 0);
		String out = sb.toString();
		if (out.length() > LobLimits.maxJsonChars()) {
			throw new LobException("JSON exceeds the limit of " + LobLimits.maxJsonChars() + " characters");
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	public static Object parse(String json) {
		if (json == null) {
			return null;
		}
		String s = json.trim();
		if (s.isEmpty()) {
			return null;
		}
		if (s.length() > LobLimits.maxJsonChars()) {
			throw new LobException("JSON exceeds the limit of " + LobLimits.maxJsonChars() + " characters");
		}
		Parser p = new Parser(s);
		Object v = p.parseValue();
		p.skipWs();
		if (!p.eof()) {
			throw new LobException("JSON trailing characters at " + p.pos);
		}
		return v;
	}

	@SuppressWarnings("unchecked")
	public static Map<String, Object> parseMap(String json) {
		Object v = parse(json);
		if (v == null) {
			return new LinkedHashMap<>();
		}
		if (v instanceof Map<?, ?> m) {
			return (Map<String, Object>) m;
		}
		throw new LobException("JSON root is not an object");
	}

	@SuppressWarnings("unchecked")
	public static List<Object> parseList(String json) {
		Object v = parse(json);
		if (v == null) {
			return new ArrayList<>();
		}
		if (v instanceof List<?> l) {
			return (List<Object>) l;
		}
		throw new LobException("JSON root is not an array");
	}

	public static boolean looksLikeJsonText(String s) {
		if (s == null) {
			return false;
		}
		String t = s.trim();
		if (t.isEmpty()) {
			return false;
		}
		char c = t.charAt(0);
		return c == '{' || c == '[' || "null".equals(t) || "true".equals(t) || "false".equals(t)
				|| (c == '"' && t.endsWith("\"")) || (c == '-' || Character.isDigit(c));
	}

	private static void write(StringBuilder sb, Object value, int depth) {
		if (depth > 64) {
			throw new LobException("JSON nesting too deep");
		}
		if (value == null) {
			sb.append("null");
			return;
		}
		if (value instanceof JsonValue jv) {
			write(sb, jv.value(), depth);
			return;
		}
		if (value instanceof CharSequence cs) {
			sb.append(quote(cs.toString()));
			return;
		}
		if (value instanceof Character ch) {
			sb.append(quote(String.valueOf(ch)));
			return;
		}
		if (value instanceof Boolean || value instanceof Number) {
			if (value instanceof Double d && (d.isNaN() || d.isInfinite())) {
				sb.append("null");
			} else if (value instanceof Float f && (f.isNaN() || f.isInfinite())) {
				sb.append("null");
			} else if (value instanceof BigDecimal bd) {
				sb.append(bd.toPlainString());
			} else {
				sb.append(value);
			}
			return;
		}
		if (value instanceof Map<?, ?> map) {
			sb.append('{');
			boolean first = true;
			for (Map.Entry<?, ?> e : map.entrySet()) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				sb.append(quote(String.valueOf(e.getKey())));
				sb.append(':');
				write(sb, e.getValue(), depth + 1);
			}
			sb.append('}');
			return;
		}
		if (value instanceof Collection<?> col) {
			sb.append('[');
			boolean first = true;
			for (Object o : col) {
				if (!first) {
					sb.append(',');
				}
				first = false;
				write(sb, o, depth + 1);
			}
			sb.append(']');
			return;
		}
		if (value.getClass().isArray()) {
			sb.append('[');
			int n = Array.getLength(value);
			for (int i = 0; i < n; i++) {
				if (i > 0) {
					sb.append(',');
				}
				write(sb, Array.get(value, i), depth + 1);
			}
			sb.append(']');
			return;
		}
		/* Unknown type: use toString as a string */
		sb.append(quote(String.valueOf(value)));
	}

	private static String quote(String s) {
		StringBuilder sb = new StringBuilder(s.length() + 8);
		sb.append('"');
		for (int i = 0; i < s.length(); i++) {
			char c = s.charAt(i);
			switch (c) {
			case '"' -> sb.append("\\\"");
			case '\\' -> sb.append("\\\\");
			case '\b' -> sb.append("\\b");
			case '\f' -> sb.append("\\f");
			case '\n' -> sb.append("\\n");
			case '\r' -> sb.append("\\r");
			case '\t' -> sb.append("\\t");
			default -> {
				if (c < 0x20) {
					sb.append(String.format("\\u%04x", (int) c));
				} else {
					sb.append(c);
				}
			}
			}
		}
		sb.append('"');
		return sb.toString();
	}

	private static final class Parser {
		private final String s;
		private int pos;

		Parser(String s) {
			this.s = s;
		}

		boolean eof() {
			return pos >= s.length();
		}

		void skipWs() {
			while (pos < s.length()) {
				char c = s.charAt(pos);
				if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
					pos++;
				} else {
					break;
				}
			}
		}

		Object parseValue() {
			skipWs();
			if (eof()) {
				throw new LobException("JSON unexpected end");
			}
			char c = s.charAt(pos);
			if (c == '{') {
				return parseObject();
			}
			if (c == '[') {
				return parseArray();
			}
			if (c == '"') {
				return parseString();
			}
			if (c == 't' || c == 'f' || c == 'n' || c == '-' || Character.isDigit(c)) {
				return parseLiteral();
			}
			throw new LobException("invalid JSON at " + pos);
		}

		Map<String, Object> parseObject() {
			pos++; /* { */
			Map<String, Object> m = new LinkedHashMap<>();
			skipWs();
			if (!eof() && s.charAt(pos) == '}') {
				pos++;
				return m;
			}
			while (true) {
				skipWs();
				String key = parseString();
				skipWs();
				expect(':');
				Object val = parseValue();
				m.put(key, val);
				skipWs();
				if (eof()) {
					throw new LobException("JSON object not closed");
				}
				char c = s.charAt(pos++);
				if (c == '}') {
					return m;
				}
				if (c != ',') {
					throw new LobException("JSON object expected ',' or '}' at " + (pos - 1));
				}
			}
		}

		List<Object> parseArray() {
			pos++; /* [ */
			List<Object> list = new ArrayList<>();
			skipWs();
			if (!eof() && s.charAt(pos) == ']') {
				pos++;
				return list;
			}
			while (true) {
				list.add(parseValue());
				skipWs();
				if (eof()) {
					throw new LobException("JSON array not closed");
				}
				char c = s.charAt(pos++);
				if (c == ']') {
					return list;
				}
				if (c != ',') {
					throw new LobException("JSON array expected ',' or ']' at " + (pos - 1));
				}
			}
		}

		String parseString() {
			expect('"');
			StringBuilder sb = new StringBuilder();
			while (!eof()) {
				char c = s.charAt(pos++);
				if (c == '"') {
					return sb.toString();
				}
				if (c == '\\') {
					if (eof()) {
						throw new LobException("JSON string escape truncated");
					}
					char e = s.charAt(pos++);
					switch (e) {
					case '"', '\\', '/' -> sb.append(e);
					case 'b' -> sb.append('\b');
					case 'f' -> sb.append('\f');
					case 'n' -> sb.append('\n');
					case 'r' -> sb.append('\r');
					case 't' -> sb.append('\t');
					case 'u' -> {
						if (pos + 4 > s.length()) {
							throw new LobException("JSON \\u escape truncated");
						}
						try {
							int code = Integer.parseInt(s.substring(pos, pos + 4), 16);
							sb.append((char) code);
						} catch (NumberFormatException ex) {
							throw new LobException("invalid JSON \\u escape at " + (pos - 1));
						}
						pos += 4;
					}
					default -> throw new LobException("invalid escape \\" + e);
					}
				} else {
					sb.append(c);
				}
			}
			throw new LobException("JSON string not closed");
		}

		Object parseLiteral() {
			int start = pos;
			while (pos < s.length()) {
				char c = s.charAt(pos);
				if ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '+' || c == '-'
						|| c == '.' || c == 'e' || c == 'E') {
					pos++;
				} else {
					break;
				}
			}
			String lit = s.substring(start, pos);
			if ("true".equals(lit)) {
				return Boolean.TRUE;
			}
			if ("false".equals(lit)) {
				return Boolean.FALSE;
			}
			if ("null".equals(lit)) {
				return null;
			}
			try {
				if (lit.indexOf('.') >= 0 || lit.indexOf('e') >= 0 || lit.indexOf('E') >= 0) {
					return Double.valueOf(lit);
				}
				long n = Long.parseLong(lit);
				if (n >= Integer.MIN_VALUE && n <= Integer.MAX_VALUE) {
					return (int) n;
				}
				return n;
			} catch (NumberFormatException e) {
				throw new LobException("invalid JSON literal: " + lit);
			}
		}

		void expect(char ch) {
			skipWs();
			if (eof() || s.charAt(pos) != ch) {
				throw new LobException("expected '" + ch + "' at " + pos);
			}
			pos++;
		}
	}

	/** Empty map constant (immutable) */
	public static Map<String, Object> emptyMap() {
		return Collections.emptyMap();
	}
}
