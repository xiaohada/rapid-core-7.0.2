package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Sybase ASE: {@code SELECT TOP n} without offset (similar to legacy SQL Server).
 */
public class SybaseDialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
		return false;
	}

	@Override
	public String family() {
		return "sybase";
	}

	@Override
	public String displayName() {
		return "Sybase ASE (TOP, no offset)";
	}

	/**
	 * ASE has no built-in regex; emits {@code REGEXP_LIKE} for hosts that install a UDF
	 * or override {@link Dialect#regexpMatch}.
	 */
	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		String lim = limitPlaceholder != null && !limitPlaceholder.startsWith(":")
				? limitPlaceholder : Integer.toString(limit);
		String lower = sql.toLowerCase(Locale.ROOT);
		int selectAt = lower.indexOf("select");
		if (selectAt < 0) {
			throw new IllegalArgumentException("SybaseDialect pagination requires a SELECT statement");
		}
		int insert = selectAt + 6;
		return new StringBuilder(sql.length() + 16).append(sql).insert(insert, " top " + lim).toString();
	}

	@Override
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		String lower = sql.toLowerCase(Locale.ROOT);
		int selectAt = lower.indexOf("select");
		if (selectAt < 0) {
			throw new IllegalArgumentException("SybaseDialect pagination requires a SELECT statement");
		}
		int insert = selectAt + 6;
		String out = new StringBuilder(sql.length() + 16).append(sql).insert(insert, " top " + limit).toString();
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(LIMIT_KEY, limit);
		binds.put(OFFSET_KEY, offset);
		return new LimitSql(out, binds);
	}
}
