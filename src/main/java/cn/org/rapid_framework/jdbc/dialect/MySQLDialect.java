package cn.org.rapid_framework.jdbc.dialect;

/**
 * Backward-compatible MySQL dialect alias for classic {@code LIMIT offset,count}.
 * Prefer {@link MySQL57Dialect} or {@link MySQL8Dialect} for explicit version targeting.
 */
public class MySQLDialect extends MySQL57Dialect {

	@Override
	public String displayName() {
		return "MySQL (classic LIMIT offset,count)";
	}
}
