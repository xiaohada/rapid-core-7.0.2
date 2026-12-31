package cn.org.rapid_framework.jdbc.dialect;

/**
 * OceanBase in MySQL-compatible tenant/mode (most common deployment in China).
 * Pagination: {@code LIMIT count OFFSET offset}; quotes: backticks.
 * For Oracle-mode tenants use {@link OceanBaseOracleDialect}.
 */
public class OceanBaseMySQLDialect extends MySQL8Dialect {

	@Override
	public String family() {
		return "oceanbase";
	}

	@Override
	public String displayName() {
		return "OceanBase MySQL mode (LIMIT/OFFSET)";
	}
}
