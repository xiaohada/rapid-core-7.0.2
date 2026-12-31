package cn.org.rapid_framework.jdbc.dialect;

import java.util.Locale;

/**
 * SQL Server 2012+: {@code OFFSET n ROWS FETCH NEXT m ROWS ONLY}.
 * Injects a synthetic {@code ORDER BY (SELECT NULL)} when the SQL has no ORDER BY (required by FETCH).
 */
public class SQLServer2012Dialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
		return true;
	}

	@Override
	public char openQuote() {
		return '[';
	}

	@Override
	public char closeQuote() {
		return ']';
	}

	@Override
	public String family() {
		return "sqlserver";
	}

	@Override
	public String displayName() {
		return "SQL Server 2012+ (OFFSET/FETCH)";
	}

	/** SQL Server 2022+ native {@code REGEXP_LIKE}; enable compatibility level / CU that provides it. */
	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		String body = ensureOrderBy(sql);
		return body + " OFFSET " + offsetPlaceholder + " ROWS FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
	}

	static String ensureOrderBy(String sql) {
		String s = sql == null ? "" : sql.trim();
		if (s.isEmpty()) {
			return s;
		}
		if (s.toLowerCase(Locale.ROOT).contains("order by")) {
			return s;
		}
		return s + " ORDER BY (SELECT NULL)";
	}
}
