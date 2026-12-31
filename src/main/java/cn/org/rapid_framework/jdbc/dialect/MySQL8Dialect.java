package cn.org.rapid_framework.jdbc.dialect;

/**
 * MySQL 8.0+ preferred pagination: {@code LIMIT count OFFSET offset} (ANSI-aligned).
 * Classic {@code LIMIT offset,count} still works on 8.x; this dialect standardizes on OFFSET form
 * so bind order matches PostgreSQL/H2 and avoids the ambiguous comma form.
 * Identifier quotes: backticks. Window functions / CTE are available on the server but not required here.
 */
public class MySQL8Dialect extends Dialect {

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
		return "MySQL 8 (LIMIT count OFFSET offset)";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		if (offset > 0) {
			return sql + " LIMIT " + limitPlaceholder + " OFFSET " + offsetPlaceholder;
		}
		return sql + " LIMIT " + limitPlaceholder;
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "(" + columnExpr + " REGEXP " + patternExpr + ")";
	}
}
