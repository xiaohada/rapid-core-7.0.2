package cn.org.rapid_framework.jdbc.dialect;

/**
 * KingbaseES (人大金仓): PostgreSQL-compatible.
 * Pagination: {@code LIMIT count OFFSET offset}; quotes: double-quote.
 */
public class KingbaseDialect extends PostgreSQLDialect {

	@Override
	public String family() {
		return "kingbase";
	}

	@Override
	public String displayName() {
		return "KingbaseES (LIMIT/OFFSET)";
	}
}
