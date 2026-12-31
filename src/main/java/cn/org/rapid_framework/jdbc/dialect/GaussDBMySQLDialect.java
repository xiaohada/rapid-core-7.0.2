package cn.org.rapid_framework.jdbc.dialect;

/**
 * Huawei GaussDB for MySQL (MySQL-compatible edition).
 * Pagination: {@code LIMIT count OFFSET offset}; quotes: backticks.
 */
public class GaussDBMySQLDialect extends MySQL8Dialect {

	@Override
	public String family() {
		return "gaussdb";
	}

	@Override
	public String displayName() {
		return "GaussDB for MySQL (LIMIT/OFFSET)";
	}
}
