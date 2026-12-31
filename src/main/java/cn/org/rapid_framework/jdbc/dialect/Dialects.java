package cn.org.rapid_framework.jdbc.dialect;

import cn.org.rapid_framework.jdbc.entity.EntitySql;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.function.Supplier;

/**
 * Process-wide default {@link Dialect} plus optional thread-local override used while building SQL
 * (so {@code SqlBuildUtils} quoting matches the dialect passed into {@code XSqlAutoQuery}/{@code EntitySql}).
 */
public final class Dialects {

	private static volatile Dialect DEFAULT = new MySQL8Dialect();
	private static final ThreadLocal<Dialect> CURRENT = new ThreadLocal<>();

	private Dialects() {
	}

	/** Effective dialect: thread-local override, else process default. */
	public static Dialect current() {
		Dialect c = CURRENT.get();
		return c != null ? c : DEFAULT;
	}

	public static Dialect getDefault() {
		return DEFAULT;
	}

	/**
	 * Sets the process default and clears {@link EntitySql} caches so quote/pagination style cannot go stale.
	 */
	public static void setDefault(Dialect dialect) {
		DEFAULT = dialect == null ? new MySQL8Dialect() : dialect;
		EntitySql.clearCache();
	}

	/** Runs work with a thread-local dialect override (nestable). */
	public static <T> T callWith(Dialect dialect, Supplier<T> work) {
		Dialect prev = CURRENT.get();
		CURRENT.set(dialect == null ? DEFAULT : dialect);
		try {
			return work.get();
		} finally {
			if (prev == null) {
				CURRENT.remove();
			} else {
				CURRENT.set(prev);
			}
		}
	}

	public static void runWith(Dialect dialect, Runnable work) {
		callWith(dialect, () -> {
			work.run();
			return null;
		});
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
