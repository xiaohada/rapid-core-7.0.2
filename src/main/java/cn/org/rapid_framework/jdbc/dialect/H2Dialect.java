package cn.org.rapid_framework.jdbc.dialect;

/**
 * H2 (1.4 / 2.x): {@code LIMIT count OFFSET offset}. Quotes: double-quote (ANSI mode).
 * When H2 runs in MySQL mode, prefer pinning {@link MySQL57Dialect}/{@link MySQL8Dialect} explicitly.
 */
public class H2Dialect extends Dialect {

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
		return "h2";
	}

	@Override
	public String displayName() {
		return "H2 (LIMIT/OFFSET)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "(" + columnExpr + " REGEXP " + patternExpr + ")";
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
