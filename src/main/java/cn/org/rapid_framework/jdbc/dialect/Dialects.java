package cn.org.rapid_framework.jdbc.dialect;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

/**
 * Process-wide default {@link Dialect} used by EntitySql / SqlBuildUtils / XSql* when none is passed.
 * Spring Boot auto-config sets this from {@code rapid.jdbc.dialect} or DataSource metadata.
 */
public final class Dialects {

	private static volatile Dialect DEFAULT = new MySQL8Dialect();

	private Dialects() {
	}

	public static Dialect getDefault() {
		return DEFAULT;
	}

	/** Sets the process default; call {@code EntitySql.clearCache()} if entities were already warmed. */
	public static void setDefault(Dialect dialect) {
		DEFAULT = dialect == null ? new MySQL8Dialect() : dialect;
	}

	public static Dialect resolve(String name) {
		return DialectResolver.fromName(name);
	}

	public static Dialect resolve(DataSource dataSource) {
		return DialectResolver.fromDataSource(dataSource);
	}

	public static Dialect resolve(DatabaseMetaData meta) throws SQLException {
		return DialectResolver.fromMetaData(meta);
	}
}
