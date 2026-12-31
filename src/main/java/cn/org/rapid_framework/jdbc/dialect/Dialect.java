package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * Database dialect focused on pagination and identifier quoting.
 * Prefer version-specific subclasses (e.g. {@link MySQL57Dialect} vs {@link MySQL8Dialect})
 * resolved via {@link DialectResolver}.
 */
public class Dialect {

	public static final String OFFSET_KEY = "__offset";
	public static final String LIMIT_KEY = "__limit";
	public static final String ROW_START_KEY = "__row_start";
	public static final String ROW_END_KEY = "__row_end";

	/** Named-parameter pagination result for {@code NamedParameterJdbcTemplate}. */
	public record LimitSql(String sql, Map<String, Object> binds) {
		public LimitSql {
			Objects.requireNonNull(sql, "sql");
			binds = binds == null ? Map.of() : Map.copyOf(binds);
		}
	}

	public boolean supportsLimit() {
		return false;
	}

	public boolean supportsLimitOffset() {
		return supportsLimit();
	}

	/** True when {@link #paginateNamed} can use bind placeholders (not inlined literals). */
	public boolean supportsVariableLimit() {
		return supportsLimit();
	}

	public char openQuote() {
		return '"';
	}

	public char closeQuote() {
		return '"';
	}

	/** Quotes a validated simple identifier (no schema dots). */
	public String quote(String ident) {
		if (ident == null || ident.isBlank()) {
			throw new IllegalArgumentException("identifier required");
		}
		String s = ident.trim();
		char o = openQuote();
		char c = closeQuote();
		String esc = String.valueOf(c);
		return o + s.replace(esc, esc + esc) + c;
	}

	/** Quotes {@code schema.table} or a single name. */
	public String quoteQualified(String name) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException("name required");
		}
		String[] parts = name.split("\\.");
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < parts.length; i++) {
			if (i > 0) {
				sb.append('.');
			}
			sb.append(quote(parts[i]));
		}
		return sb.toString();
	}

	/**
	 * Converts SQL into a paginated statement with numeric literals.
	 * Safe when offset/limit are already validated ints (used by {@code ?}-style builders).
	 */
	public String getLimitString(String sql, int offset, int limit) {
		return getLimitString(sql, offset, Integer.toString(offset), limit, Integer.toString(limit));
	}

	/**
	 * Converts SQL into a paginated statement by substituting offset/limit placeholders.
	 */
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		throw new UnsupportedOperationException(getClass().getSimpleName() + ": paged queries not supported");
	}

	/**
	 * Named-parameter pagination for Spring {@code NamedParameterJdbcTemplate}.
	 * Extra binds use {@link #OFFSET_KEY} / {@link #LIMIT_KEY} (and row keys when needed).
	 */
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		String out = getLimitString(sql, offset, ":" + OFFSET_KEY, limit, ":" + LIMIT_KEY);
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(OFFSET_KEY, offset);
		binds.put(LIMIT_KEY, limit);
		return new LimitSql(out, binds);
	}

	protected final void requireLimit(int offset) {
		if (!supportsLimit()) {
			throw new UnsupportedOperationException(getClass().getSimpleName() + ": LIMIT not supported");
		}
		if (offset > 0 && !supportsLimitOffset()) {
			throw new UnsupportedOperationException(getClass().getSimpleName() + ": LIMIT offset not supported");
		}
	}

	/**
	 * LIKE predicate with a portable {@code ESCAPE '\'} so {@link cn.org.rapid_framework.xsql.RapidXsqlBuilder#escapeLike}
	 * backslash escaping works on MySQL, PostgreSQL, H2, Oracle, SQL Server, and domestic PG-family engines.
	 */
	public String likeMatch(String columnExpr, String patternExpr) {
		return columnExpr + " LIKE " + patternExpr + " ESCAPE '\\'";
	}

	/**
	 * Boolean regex predicate. {@code patternExpr} is a bind placeholder ({@code ?} / {@code :name} / {@code {name}}).
	 * Default: POSIX {@code column ~ pattern} (PostgreSQL family).
	 */
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "(" + columnExpr + " ~ " + patternExpr + ")";
	}

	public boolean supportsRegexp() {
		return true;
	}

	public String family() {
		return "generic";
	}

	public String displayName() {
		return getClass().getSimpleName();
	}

	@Override
	public String toString() {
		return displayName();
	}

	protected static String trimForUpdate(String sql, boolean[] forUpdateOut) {
		String s = sql.trim();
		String lower = s.toLowerCase(Locale.ROOT);
		if (lower.endsWith(" for update")) {
			forUpdateOut[0] = true;
			return s.substring(0, s.length() - 11);
		}
		forUpdateOut[0] = false;
		return s;
	}
}
