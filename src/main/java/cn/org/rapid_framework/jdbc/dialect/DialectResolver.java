package cn.org.rapid_framework.jdbc.dialect;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Objects;

/**
 * Resolves a {@link Dialect} from an explicit name or JDBC metadata (product + major version + URL hints).
 * <p>
 * Version / product mapping highlights:
 * <ul>
 *   <li>MySQL major &lt; 8 → {@link MySQL57Dialect}; ≥ 8 → {@link MySQL8Dialect}</li>
 *   <li>Oracle major &lt; 12 → {@link OracleDialect}; ≥ 12 → {@link Oracle12cDialect}</li>
 *   <li>SQL Server major &lt; 9 → legacy TOP; 9–10 → 2005 ROW_NUMBER; ≥ 11 → 2012 OFFSET/FETCH</li>
 *   <li>HSQLDB major &lt; 2 → legacy SELECT LIMIT; ≥ 2 → trailing LIMIT/OFFSET</li>
 *   <li>DB2 major ≥ 11 → OFFSET/FETCH; else rownumber wrap</li>
 *   <li>OceanBase → MySQL mode by default; Oracle mode when URL/driver hints say so</li>
 *   <li>KingbaseES → PostgreSQL-compatible {@link KingbaseDialect}</li>
 *   <li>GaussDB / openGauss → {@link GaussDBDialect}; GaussDB-for-MySQL → {@link GaussDBMySQLDialect}</li>
 *   <li>Dameng (达梦) → {@link DamengDialect}</li>
 * </ul>
 */
public final class DialectResolver {

	private DialectResolver() {
	}

	/** Alias / explicit name → dialect. Empty/null → default MySQL 8. */
	public static Dialect fromName(String name) {
		if (name == null || name.isBlank()) {
			return Dialects.getDefault();
		}
		String n = name.trim().toLowerCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
		return switch (n) {
			case "mysql", "mysql8", "mysql_8", "mysql80", "mysql_8_0" -> new MySQL8Dialect();
			case "mysql57", "mysql_57", "mysql5", "mysql5_7", "mysql_5_7" -> new MySQL57Dialect();
			case "mariadb", "maria" -> new MariaDBDialect();
			case "postgresql", "postgres", "pg" -> new PostgreSQLDialect();
			case "oracle", "oracle11", "oracle11g", "oracle_11g" -> new OracleDialect();
			case "oracle12", "oracle12c", "oracle_12c", "oracle19", "oracle21", "oracle23" -> new Oracle12cDialect();
			case "sqlserver", "mssql", "sql_server" -> new SQLServer2012Dialect();
			case "sqlserver2012", "sqlserver_2012", "mssql2012" -> new SQLServer2012Dialect();
			case "sqlserver2005", "sqlserver_2005", "sqlserver2008", "mssql2005" -> new SQLServer2005Dialect();
			case "sqlserver_legacy", "sqlserver2000", "mssql_top" -> new SQLServerDialect();
			case "h2" -> new H2Dialect();
			case "hsql", "hsqldb", "hsql2", "hsqldb2" -> new HSQL2Dialect();
			case "hsql1", "hsqldb1", "hsql_legacy" -> new HSQLDialect();
			case "db2" -> new DB2V11Dialect();
			case "db2_classic", "db2_rownumber" -> new DB2Dialect();
			case "db2v11", "db2_11" -> new DB2V11Dialect();
			case "derby" -> new DerbyDialect();
			case "sybase", "ase" -> new SybaseDialect();
			// China domestic
			case "oceanbase", "ocean_base", "ob", "oceanbase_mysql", "ob_mysql" -> new OceanBaseMySQLDialect();
			case "oceanbase_oracle", "ob_oracle", "oceanbase_ora" -> new OceanBaseOracleDialect();
			case "kingbase", "kingbasees", "kingbase_es", "jincang", "kb" -> new KingbaseDialect();
			case "gaussdb", "gauss", "huawei_gauss", "huawei_gaussdb" -> new GaussDBDialect();
			case "opengauss", "open_gauss" -> new OpenGaussDialect();
			case "gaussdb_mysql", "gauss_mysql", "gaussdb_for_mysql" -> new GaussDBMySQLDialect();
			case "dameng", "dm", "dm8", "达梦" -> new DamengDialect();
			default -> throw new IllegalArgumentException(
					"Unknown dialect '" + name + "'. Use e.g. mysql8, mysql57, oceanbase, kingbase, gaussdb, dameng, postgresql, oracle12c, sqlserver2012");
		};
	}

	public static Dialect fromDataSource(DataSource dataSource) {
		Objects.requireNonNull(dataSource, "dataSource");
		try (Connection c = dataSource.getConnection()) {
			return fromMetaData(c.getMetaData());
		} catch (SQLException e) {
			throw new IllegalStateException("Failed to resolve dialect from DataSource", e);
		}
	}

	public static Dialect fromMetaData(DatabaseMetaData meta) throws SQLException {
		Objects.requireNonNull(meta, "meta");
		String product = meta.getDatabaseProductName();
		int major = meta.getDatabaseMajorVersion();
		int minor = meta.getDatabaseMinorVersion();
		String url = "";
		String driver = "";
		try {
			url = meta.getURL();
		} catch (SQLException ignored) {
			// optional
		}
		try {
			driver = meta.getDriverName();
		} catch (SQLException ignored) {
			// optional
		}
		return fromProduct(product, major, minor, url, driver);
	}

	public static Dialect fromProduct(String productName, int majorVersion, int minorVersion) {
		return fromProduct(productName, majorVersion, minorVersion, null, null);
	}

	public static Dialect fromProduct(String productName, int majorVersion, int minorVersion,
			String jdbcUrl, String driverName) {
		String p = productName == null ? "" : productName.toLowerCase(Locale.ROOT);
		String url = jdbcUrl == null ? "" : jdbcUrl.toLowerCase(Locale.ROOT);
		String driver = driverName == null ? "" : driverName.toLowerCase(Locale.ROOT);
		String hint = url + " " + driver;

		// --- China domestic (check before generic mysql/oracle/postgres) ---
		if (p.contains("oceanbase") || hint.contains("oceanbase")) {
			if (hint.contains("oracle") || hint.contains("oboracle") || p.contains("oracle")) {
				return new OceanBaseOracleDialect();
			}
			return new OceanBaseMySQLDialect();
		}
		if (p.contains("kingbase") || hint.contains("kingbase")) {
			return new KingbaseDialect();
		}
		if (p.contains("opengauss") || hint.contains("opengauss")) {
			return new OpenGaussDialect();
		}
		if (p.contains("gaussdb") || p.contains("gauss db") || hint.contains("gaussdb") || hint.contains(":gaussdb")) {
			if (hint.contains("mysql") || p.contains("mysql")) {
				return new GaussDBMySQLDialect();
			}
			return new GaussDBDialect();
		}
		if (p.contains("dm dbms") || p.equals("dm") || p.startsWith("dm ") || p.contains("dameng")
				|| hint.contains(":dm://") || hint.contains("dameng")) {
			return new DamengDialect();
		}

		if (p.contains("mariadb")) {
			return new MariaDBDialect();
		}
		if (p.contains("mysql")) {
			return majorVersion >= 8 ? new MySQL8Dialect() : new MySQL57Dialect();
		}
		if (p.contains("postgres")) {
			return new PostgreSQLDialect();
		}
		if (p.contains("oracle")) {
			return majorVersion >= 12 ? new Oracle12cDialect() : new OracleDialect();
		}
		if (p.contains("microsoft") || p.contains("sql server")) {
			if (majorVersion >= 11) {
				return new SQLServer2012Dialect();
			}
			if (majorVersion >= 9) {
				return new SQLServer2005Dialect();
			}
			return new SQLServerDialect();
		}
		if (p.contains("h2")) {
			return new H2Dialect();
		}
		if (p.contains("hsql")) {
			return majorVersion >= 2 ? new HSQL2Dialect() : new HSQLDialect();
		}
		if (p.contains("db2")) {
			return majorVersion >= 11 ? new DB2V11Dialect() : new DB2Dialect();
		}
		if (p.contains("derby") || p.contains("apache derby")) {
			return new DerbyDialect();
		}
		if (p.contains("sybase") || p.contains("adaptive server")) {
			return new SybaseDialect();
		}
		return new MySQL8Dialect();
	}
}
