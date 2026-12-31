package cn.org.rapid_framework.jdbc.dialect;

/**
 * Huawei GaussDB / openGauss (PostgreSQL-compatible kernel).
 * Pagination: {@code LIMIT count OFFSET offset}; quotes: double-quote.
 * For GaussDB(for MySQL) use {@link GaussDBMySQLDialect}.
 */
public class GaussDBDialect extends PostgreSQLDialect {

	@Override
	public String family() {
		return "gaussdb";
	}

	@Override
	public String displayName() {
		return "GaussDB / openGauss (LIMIT/OFFSET)";
	}
}
