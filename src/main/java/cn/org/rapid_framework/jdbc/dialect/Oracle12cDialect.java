package cn.org.rapid_framework.jdbc.dialect;

/**
 * Oracle 12c+: ANSI {@code OFFSET n ROWS FETCH NEXT m ROWS ONLY}.
 */
public class Oracle12cDialect extends Dialect {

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
		return "oracle";
	}

	@Override
	public String displayName() {
		return "Oracle 12c+ (OFFSET/FETCH)";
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
		return sql + " FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
	}
}
