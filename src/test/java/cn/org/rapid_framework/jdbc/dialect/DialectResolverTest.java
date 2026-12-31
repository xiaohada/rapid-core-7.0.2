package cn.org.rapid_framework.jdbc.dialect;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class DialectResolverTest {

	@Test
	void fromName_aliases() {
		Assertions.assertInstanceOf(MySQL8Dialect.class, DialectResolver.fromName("mysql"));
		Assertions.assertInstanceOf(MySQL57Dialect.class, DialectResolver.fromName("mysql57"));
		Assertions.assertInstanceOf(MySQL8Dialect.class, DialectResolver.fromName("mysql8"));
		Assertions.assertInstanceOf(DamengDialect.class, DialectResolver.fromName("dameng"));
		Assertions.assertInstanceOf(DamengDialect.class, DialectResolver.fromName("dm8"));
		Assertions.assertInstanceOf(MariaDBDialect.class, DialectResolver.fromName("mariadb"));
		Assertions.assertInstanceOf(PostgreSQLDialect.class, DialectResolver.fromName("postgres"));
		Assertions.assertInstanceOf(Oracle12cDialect.class, DialectResolver.fromName("oracle12c"));
		Assertions.assertInstanceOf(OracleDialect.class, DialectResolver.fromName("oracle11g"));
		Assertions.assertInstanceOf(SQLServer2012Dialect.class, DialectResolver.fromName("sqlserver"));
		Assertions.assertInstanceOf(SQLServer2005Dialect.class, DialectResolver.fromName("sqlserver2008"));
		Assertions.assertInstanceOf(HSQL2Dialect.class, DialectResolver.fromName("hsqldb"));
		Assertions.assertInstanceOf(HSQLDialect.class, DialectResolver.fromName("hsql_legacy"));
		Assertions.assertInstanceOf(OceanBaseMySQLDialect.class, DialectResolver.fromName("oceanbase"));
		Assertions.assertInstanceOf(OceanBaseOracleDialect.class, DialectResolver.fromName("oceanbase_oracle"));
		Assertions.assertInstanceOf(KingbaseDialect.class, DialectResolver.fromName("kingbase"));
		Assertions.assertInstanceOf(KingbaseDialect.class, DialectResolver.fromName("jincang"));
		Assertions.assertInstanceOf(GaussDBDialect.class, DialectResolver.fromName("gaussdb"));
		Assertions.assertInstanceOf(OpenGaussDialect.class, DialectResolver.fromName("opengauss"));
		Assertions.assertInstanceOf(GaussDBMySQLDialect.class, DialectResolver.fromName("gaussdb_mysql"));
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
	void fromProduct_chinaDomestic() {
		Assertions.assertInstanceOf(OceanBaseMySQLDialect.class,
				DialectResolver.fromProduct("OceanBase", 4, 2, "jdbc:oceanbase://127.0.0.1:2881/test", "OceanBase Connector/J"));
		Assertions.assertInstanceOf(OceanBaseOracleDialect.class,
				DialectResolver.fromProduct("OceanBase", 4, 2, "jdbc:oceanbase:oracle://127.0.0.1:2881/orcl", "OceanBase Connector/J"));
		Assertions.assertInstanceOf(KingbaseDialect.class,
				DialectResolver.fromProduct("KingbaseES", 8, 6));
		Assertions.assertInstanceOf(GaussDBDialect.class,
				DialectResolver.fromProduct("GaussDB", 5, 0));
		Assertions.assertInstanceOf(OpenGaussDialect.class,
				DialectResolver.fromProduct("openGauss", 5, 0));
		Assertions.assertInstanceOf(GaussDBMySQLDialect.class,
				DialectResolver.fromProduct("GaussDB", 8, 0, "jdbc:gaussdb:mysql://127.0.0.1:3306/db", "GaussDB JDBC Driver"));
		Assertions.assertInstanceOf(DamengDialect.class,
				DialectResolver.fromProduct("DM DBMS", 8, 1, "jdbc:dm://127.0.0.1:5236", "DmJdbcDriver"));
	}

	@Test
	void unknownName_throws() {
		Assertions.assertThrows(IllegalArgumentException.class, () -> DialectResolver.fromName("nope"));
	}
}
