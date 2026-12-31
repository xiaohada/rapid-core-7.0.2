package cn.org.rapid_framework.jdbc.dialect;

/**
 * HSQLDB 2.x+: trailing {@code LIMIT count OFFSET offset} (PostgreSQL-like).
 */
public class HSQL2Dialect extends Dialect {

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
		return "hsqldb";
	}

	@Override
	public String displayName() {
		return "HSQLDB 2.x (LIMIT/OFFSET)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_MATCHES(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		if (offset > 0) {
			return sql + " LIMIT " + limitPlaceholder + " OFFSET " + offsetPlaceholder;
		}
		return sql + " LIMIT " + limitPlaceholder;
	}
}
