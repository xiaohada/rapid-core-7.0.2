package cn.org.rapid_framework.jdbc.dialect;

/**
 * OceanBase in Oracle-compatible tenant/mode.
 * Uses Oracle 12c-style {@code OFFSET/FETCH}; identifier quotes: double-quote.
 */
public class OceanBaseOracleDialect extends Oracle12cDialect {

	@Override
	public String family() {
		return "oceanbase";
	}

	@Override
	public String displayName() {
		return "OceanBase Oracle mode (OFFSET/FETCH)";
	}
}
