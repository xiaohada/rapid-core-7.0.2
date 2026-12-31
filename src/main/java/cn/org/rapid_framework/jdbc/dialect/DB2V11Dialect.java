package cn.org.rapid_framework.jdbc.dialect;

/**
 * DB2 LUW 11.1+ / z/OS with OFFSET-FETCH support.
 */
public class DB2V11Dialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
		return true;
	}

	@Override
	public String family() {
		return "db2";
	}

	@Override
	public String displayName() {
		return "DB2 11+ (OFFSET/FETCH)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		if (offset > 0) {
			return sql + " OFFSET " + offsetPlaceholder + " ROWS FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
		}
		return sql + " FETCH FIRST " + limitPlaceholder + " ROWS ONLY";
	}
}
