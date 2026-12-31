package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Legacy SQL Server (2000-style): {@code SELECT TOP n ...} without offset.
 * Prefer {@link SQLServer2012Dialect} for 2012+.
 */
public class SQLServerDialect extends Dialect {

	@Override
	public boolean supportsLimitOffset() {
		return false;
	}

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public char openQuote() {
		return '[';
	}

	@Override
	public char closeQuote() {
		return ']';
	}

	@Override
	public String family() {
		return "sqlserver";
	}

	@Override
	public String displayName() {
		return "SQL Server legacy (TOP, no offset)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	static int getAfterSelectInsertPoint(String sql) {
		String lower = sql.toLowerCase(Locale.ROOT);
		int selectIndex = lower.indexOf("select");
		if (selectIndex < 0) {
			throw new IllegalArgumentException("SQLServerDialect pagination requires a SELECT statement");
		}
		int selectDistinctIndex = lower.indexOf("select distinct");
		return selectIndex + (selectDistinctIndex == selectIndex ? 15 : 6);
	}

	@Override
	public String getLimitString(String sql, int offset, int limit) {
		return getLimitString(sql, offset, null, limit, Integer.toString(limit));
	}

	@Override
	public String getLimitString(String querySelect, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		String lim = limitPlaceholder == null ? Integer.toString(limit) : limitPlaceholder;
		// Strip leading ':' if present for TOP — TOP does not accept named params in all versions;
		// literal path uses numeric string; named path handled in paginateNamed.
		if (lim.startsWith(":")) {
			lim = String.valueOf(limit);
		}
		return new StringBuilder(querySelect.length() + 16)
				.append(querySelect)
				.insert(getAfterSelectInsertPoint(querySelect), " top " + lim)
				.toString();
	}

	@Override
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		// TOP (@n) with a declared bind is unreliable across drivers; inline validated int.
		String out = new StringBuilder(sql.length() + 16)
				.append(sql)
				.insert(getAfterSelectInsertPoint(sql), " top " + limit)
				.toString();
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(LIMIT_KEY, limit);
		binds.put(OFFSET_KEY, offset);
		return new LimitSql(out, binds);
	}
}
