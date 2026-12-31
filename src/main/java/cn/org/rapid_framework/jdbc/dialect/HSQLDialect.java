package cn.org.rapid_framework.jdbc.dialect;

import java.util.Locale;

/**
 * Legacy HSQLDB 1.x: injects {@code LIMIT offset limit} / {@code TOP n} after SELECT.
 * Prefer {@link HSQL2Dialect} for HSQLDB 2.x+.
 */
public class HSQLDialect extends Dialect {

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
		return "HSQLDB 1.x (SELECT LIMIT/TOP)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_MATCHES(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		boolean hasOffset = offset > 0;
		int selectAt = sql.toLowerCase(Locale.ROOT).indexOf("select");
		if (selectAt < 0) {
			throw new IllegalArgumentException("HSQLDialect pagination requires a SELECT statement");
		}
		int insert = selectAt + 6;
		String inject = hasOffset
				? " limit " + offsetPlaceholder + " " + limitPlaceholder
				: " top " + limitPlaceholder;
		return new StringBuilder(sql.length() + 24).append(sql).insert(insert, inject).toString();
	}
}
