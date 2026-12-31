package cn.org.rapid_framework.jdbc.dialect;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DialectResolverTest {

	@Test
	void fromName_aliases() {
		Assertions.assertInstanceOf(MySQL57Dialect.class, DialectResolver.fromName("mysql57"));
		Assertions.assertInstanceOf(MySQL8Dialect.class, DialectResolver.fromName("mysql8"));
		Assertions.assertInstanceOf(MariaDBDialect.class, DialectResolver.fromName("mariadb"));
		Assertions.assertInstanceOf(PostgreSQLDialect.class, DialectResolver.fromName("postgres"));
		Assertions.assertInstanceOf(Oracle12cDialect.class, DialectResolver.fromName("oracle12c"));
		Assertions.assertInstanceOf(OracleDialect.class, DialectResolver.fromName("oracle11g"));
		Assertions.assertInstanceOf(SQLServer2012Dialect.class, DialectResolver.fromName("sqlserver"));
		Assertions.assertInstanceOf(SQLServer2005Dialect.class, DialectResolver.fromName("sqlserver2008"));
		Assertions.assertInstanceOf(HSQL2Dialect.class, DialectResolver.fromName("hsqldb"));
		Assertions.assertInstanceOf(HSQLDialect.class, DialectResolver.fromName("hsql_legacy"));
	}

	@Test
	void fromProduct_mysqlVersions() {
		Assertions.assertInstanceOf(MySQL57Dialect.class, DialectResolver.fromProduct("MySQL", 5, 7));
		Assertions.assertInstanceOf(MySQL8Dialect.class, DialectResolver.fromProduct("MySQL", 8, 0));
		Assertions.assertInstanceOf(MariaDBDialect.class, DialectResolver.fromProduct("MariaDB", 10, 6));
	}

	@Test
	void fromProduct_oracleAndSqlServer() {
		Assertions.assertInstanceOf(OracleDialect.class, DialectResolver.fromProduct("Oracle", 11, 2));
		Assertions.assertInstanceOf(Oracle12cDialect.class, DialectResolver.fromProduct("Oracle", 19, 0));
		Assertions.assertInstanceOf(SQLServerDialect.class, DialectResolver.fromProduct("Microsoft SQL Server", 8, 0));
		Assertions.assertInstanceOf(SQLServer2005Dialect.class, DialectResolver.fromProduct("Microsoft SQL Server", 10, 0));
		Assertions.assertInstanceOf(SQLServer2012Dialect.class, DialectResolver.fromProduct("Microsoft SQL Server", 15, 0));
	}

	@Test
	void fromProduct_hsqlDb2() {
		Assertions.assertInstanceOf(HSQLDialect.class, DialectResolver.fromProduct("HSQL Database Engine", 1, 8));
		Assertions.assertInstanceOf(HSQL2Dialect.class, DialectResolver.fromProduct("HSQL Database Engine", 2, 7));
		Assertions.assertInstanceOf(DB2Dialect.class, DialectResolver.fromProduct("DB2/LINUXX8664", 10, 5));
		Assertions.assertInstanceOf(DB2V11Dialect.class, DialectResolver.fromProduct("DB2/LINUXX8664", 11, 5));
	}

	@Test
	void unknownName_throws() {
		Assertions.assertThrows(IllegalArgumentException.class, () -> DialectResolver.fromName("nope"));
	}
}
