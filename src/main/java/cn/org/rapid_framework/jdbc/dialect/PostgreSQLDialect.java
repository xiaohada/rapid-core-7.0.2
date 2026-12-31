package cn.org.rapid_framework.jdbc.dialect;

/**
 * PostgreSQL 9+ / compatible: {@code LIMIT count OFFSET offset}, double-quote identifiers.
 */
public class PostgreSQLDialect extends Dialect {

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
		return "postgresql";
	}

	@Override
	public String displayName() {
		return "PostgreSQL (LIMIT/OFFSET)";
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
