package cn.org.rapid_framework.jdbc.dialect;

import java.util.Locale;

/**
 * Apache Derby 10.5+: {@code OFFSET n ROWS FETCH NEXT m ROWS ONLY}.
 * Adds a synthetic ORDER BY when missing (Derby requires ORDER BY with OFFSET).
 */
public class DerbyDialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
		return true;
	}

	@Override
	public String family() {
		return "derby";
	}

	@Override
	public String displayName() {
		return "Derby 10.5+ (OFFSET/FETCH)";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		String body = ensureOrderBy(sql);
		if (offset > 0) {
			return body + " OFFSET " + offsetPlaceholder + " ROWS FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
		}
		return body + " FETCH NEXT " + limitPlaceholder + " ROWS ONLY";
	}

	private static String ensureOrderBy(String sql) {
		String s = sql == null ? "" : sql.trim();
		if (s.isEmpty()) {
			return s;
		}
		if (s.toLowerCase(Locale.ROOT).contains("order by")) {
			return s;
		}
		return s + " ORDER BY 1";
	}
}
