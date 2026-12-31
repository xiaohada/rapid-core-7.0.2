package cn.org.rapid_framework.jdbc.dialect;

/**
 * MariaDB: classic {@code LIMIT offset, count} (same family as MySQL 5.7).
 * MariaDB 10.x also accepts {@code LIMIT count OFFSET offset}; comma form is the historical default.
 */
public class MariaDBDialect extends MySQL57Dialect {

	@Override
	public String family() {
		return "mariadb";
	}

	@Override
	public String displayName() {
		return "MariaDB (LIMIT offset,count)";
	}
}
