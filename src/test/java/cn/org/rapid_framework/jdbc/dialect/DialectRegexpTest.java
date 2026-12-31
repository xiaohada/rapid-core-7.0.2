package cn.org.rapid_framework.jdbc.dialect;

import cn.org.rapid_framework.xsql.SqlBuildUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.Map;

class DialectRegexpTest {

	@Test
	void regexpMatch_perFamily() {
		Assertions.assertEquals("(`c` REGEXP :p)", new MySQL8Dialect().regexpMatch("`c`", ":p"));
		Assertions.assertEquals("(\"c\" ~ :p)", new PostgreSQLDialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("REGEXP_LIKE(\"c\", :p)", new Oracle12cDialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("REGEXP_LIKE([c], :p)", new SQLServer2012Dialect().regexpMatch("[c]", ":p"));
		Assertions.assertEquals("REGEXP_MATCHES(\"c\", :p)", new HSQL2Dialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("(`c` REGEXP :p)", new OceanBaseMySQLDialect().regexpMatch("`c`", ":p"));
		Assertions.assertEquals("(\"c\" ~ :p)", new KingbaseDialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("(\"c\" ~ :p)", new GaussDBDialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("REGEXP_LIKE(\"c\", :p)", new DamengDialect().regexpMatch("\"c\"", ":p"));
		Assertions.assertEquals("REGEXP_LIKE(\"c\", :p)", new DB2V11Dialect().regexpMatch("\"c\"", ":p"));
	}

	@Test
	void sqlBuildUtils_namedRegexp_followsCurrentDialect() {
		String mysql = Dialects.callWith(new MySQL8Dialect(),
				() -> SqlBuildUtils.buildNamedConditionsByKeys("t", Map.of("REGEXP_name", "a.+")));
		String pg = Dialects.callWith(new PostgreSQLDialect(),
				() -> SqlBuildUtils.buildNamedConditionsByKeys("t", Map.of("REGEXP_name", "a.+")));
		String ora = Dialects.callWith(new Oracle12cDialect(),
				() -> SqlBuildUtils.buildNamedConditionsByKeys("t", Map.of("REGEXP_name", "a.+")));
		Assertions.assertTrue(mysql.contains(" REGEXP {REGEXP_name}"), mysql);
		Assertions.assertTrue(pg.contains(" ~ {REGEXP_name}"), pg);
		Assertions.assertTrue(ora.contains("REGEXP_LIKE("), ora);
	}
}
