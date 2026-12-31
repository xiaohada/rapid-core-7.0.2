package cn.org.rapid_framework.jdbc.dialect;

/**
 * MySQL 5.7.x (and MariaDB-compatible classic form): {@code LIMIT offset, count}.
 * Identifier quotes: backticks.
 */
public class MySQL57Dialect extends Dialect {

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
		return '`';
	}

	@Override
	public char closeQuote() {
		return '`';
	}

	@Override
	public String family() {
		return "mysql";
	}

	@Override
	public String displayName() {
		return "MySQL 5.7 (LIMIT offset,count)";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		if (offset > 0) {
			return sql + " LIMIT " + offsetPlaceholder + "," + limitPlaceholder;
		}
		return sql + " LIMIT " + limitPlaceholder;
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "(" + columnExpr + " REGEXP " + patternExpr + ")";
	}
}
