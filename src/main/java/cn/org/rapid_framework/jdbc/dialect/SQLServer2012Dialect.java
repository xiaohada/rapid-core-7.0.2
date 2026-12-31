package cn.org.rapid_framework.jdbc.dialect;

/**
 * SQL Server 2012+: {@code OFFSET n ROWS FETCH NEXT m ROWS ONLY}.
 * Requires an ORDER BY in the inner query for FETCH (caller should include ORDER BY).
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

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		return sql + " OFFSET " + offsetPlaceholder + " ROWS FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
	}
}
