package cn.org.rapid_framework.jdbc.dialect;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DialectPagingTest {

	private static final String SQL = "SELECT id FROM t ORDER BY id";

	@Test
	void mysql57_usesCommaLimit() {
		Dialect d = new MySQL57Dialect();
		Assertions.assertEquals("SELECT id FROM t ORDER BY id LIMIT 10,20", d.getLimitString(SQL, 10, 20));
		Dialect.LimitSql named = d.paginateNamed(SQL, 10, 20);
		Assertions.assertTrue(named.sql().contains("LIMIT :__offset,:__limit"), named.sql());
		Assertions.assertEquals('`', d.openQuote());
	}

	@Test
	void mysql8_usesLimitOffset() {
		Dialect d = new MySQL8Dialect();
		Assertions.assertEquals("SELECT id FROM t ORDER BY id LIMIT 20 OFFSET 10", d.getLimitString(SQL, 10, 20));
		Dialect.LimitSql named = d.paginateNamed(SQL, 10, 20);
		Assertions.assertTrue(named.sql().contains("LIMIT :__limit OFFSET :__offset"), named.sql());
		Assertions.assertNotEquals(new MySQL57Dialect().getLimitString(SQL, 10, 20), d.getLimitString(SQL, 10, 20));
	}

	@Test
	void postgresql_and_h2() {
		Assertions.assertTrue(new PostgreSQLDialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertTrue(new H2Dialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertEquals('"', new PostgreSQLDialect().openQuote());
	}

	@Test
	void oracle_versions_differ() {
		String o11 = new OracleDialect().getLimitString(SQL, 10, 20);
		Assertions.assertTrue(o11.toLowerCase().contains("rownum"), o11);
		String o12 = new Oracle12cDialect().getLimitString(SQL, 10, 20);
		Assertions.assertTrue(o12.contains("OFFSET") && o12.contains("FETCH NEXT"), o12);
		Dialect.LimitSql named = new OracleDialect().paginateNamed(SQL, 10, 20);
		Assertions.assertEquals(30, named.binds().get(Dialect.ROW_END_KEY));
	}

	@Test
	void sqlServer_versions() {
		Assertions.assertThrows(UnsupportedOperationException.class,
				() -> new SQLServerDialect().getLimitString(SQL, 10, 20));
		String top = new SQLServerDialect().getLimitString(SQL, 0, 20);
		Assertions.assertTrue(top.toLowerCase().contains(" top 20"), top);

		String rn = new SQLServer2005Dialect().paginateNamed(SQL, 10, 20).sql();
		Assertions.assertTrue(rn.contains("ROW_NUMBER"), rn);
		Assertions.assertTrue(rn.contains(":" + Dialect.ROW_START_KEY), rn);

		String fetch = new SQLServer2012Dialect().getLimitString(SQL, 10, 20);
		Assertions.assertTrue(fetch.contains("OFFSET") && fetch.contains("FETCH NEXT"), fetch);
		Assertions.assertEquals('[', new SQLServer2012Dialect().openQuote());
	}

	@Test
	void hsqldb_versions_differ() {
		String v1 = new HSQLDialect().getLimitString(SQL, 10, 20).toLowerCase();
		Assertions.assertTrue(v1.contains("limit 10 20"), v1);
		String v2 = new HSQL2Dialect().getLimitString(SQL, 10, 20);
		Assertions.assertTrue(v2.endsWith("LIMIT 20 OFFSET 10"), v2);
	}

	@Test
	void db2_and_derby() {
		String classic = new DB2Dialect().paginateNamed(SQL, 10, 20).sql().toLowerCase();
		Assertions.assertTrue(classic.contains("rownumber"), classic);
		Assertions.assertTrue(new DB2V11Dialect().getLimitString(SQL, 10, 20).contains("OFFSET"));
		Assertions.assertTrue(new DerbyDialect().getLimitString(SQL, 0, 20).contains("FETCH NEXT"));
	}

	@Test
	void quote_per_family() {
		Assertions.assertEquals("`name`", new MySQL8Dialect().quote("name"));
		Assertions.assertEquals("\"name\"", new PostgreSQLDialect().quote("name"));
		Assertions.assertEquals("[name]", new SQLServer2012Dialect().quote("name"));
	}

	@Test
	void chinaDomestic_pagination() {
		Assertions.assertTrue(new OceanBaseMySQLDialect().getLimitString(SQL, 10, 20)
				.endsWith("LIMIT 20 OFFSET 10"));
		Assertions.assertTrue(new OceanBaseOracleDialect().getLimitString(SQL, 10, 20)
				.contains("OFFSET") && new OceanBaseOracleDialect().getLimitString(SQL, 10, 20).contains("FETCH"));
		Assertions.assertTrue(new KingbaseDialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertTrue(new GaussDBDialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertTrue(new OpenGaussDialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertTrue(new DamengDialect().getLimitString(SQL, 5, 10).endsWith("LIMIT 10 OFFSET 5"));
		Assertions.assertEquals('`', new OceanBaseMySQLDialect().openQuote());
		Assertions.assertEquals('"', new KingbaseDialect().openQuote());
		Assertions.assertEquals('"', new GaussDBDialect().openQuote());
	}

	@Test
	void sqlServer2012_injectsOrderByWhenMissing() {
		String noOrder = new SQLServer2012Dialect().getLimitString("SELECT id FROM t", 0, 10);
		Assertions.assertTrue(noOrder.contains("ORDER BY (SELECT NULL)"), noOrder);
		Assertions.assertTrue(noOrder.contains("OFFSET"), noOrder);
	}

	@Test
	void dialects_callWith_switchesQuoteStyle() {
		String mysql = Dialects.callWith(new MySQL8Dialect(),
				() -> Dialects.current().quote("name"));
		String pg = Dialects.callWith(new KingbaseDialect(),
				() -> Dialects.current().quote("name"));
		Assertions.assertEquals("`name`", mysql);
		Assertions.assertEquals("\"name\"", pg);
	}
}
