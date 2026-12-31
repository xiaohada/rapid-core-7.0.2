package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * SQL Server 2005/2008: ROW_NUMBER() window wrapper with offset support.
 * Prefer {@link SQLServer2012Dialect} when available.
 */
public class SQLServer2005Dialect extends Dialect {

	@Override
	public boolean supportsLimit() {
		return true;
	}

	@Override
	public boolean supportsLimitOffset() {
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
		return "SQL Server 2005/2008 (ROW_NUMBER)";
	}

	/** Prefer upgrading to 2022+ for native regex; emits {@code REGEXP_LIKE} for forward-compatible engines. */
	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String querySqlString, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		int rowStart = offset + 1;
		int rowEnd = offset + limit;
		String startPh = offsetPlaceholder;
		String endPh;
		// When placeholders look like :name, still fall back to computed literals for BETWEEN
		// because SQL Server cannot express offset+limit as a single named bind expression reliably.
		if (startPh != null && startPh.startsWith(":")) {
			return buildWithLiterals(querySqlString, rowStart, rowEnd);
		}
		endPh = String.valueOf(rowEnd);
		startPh = String.valueOf(rowStart);
		return buildWithLiterals(querySqlString, Integer.parseInt(startPh), Integer.parseInt(endPh));
	}

	@Override
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		int rowStart = offset + 1;
		int rowEnd = offset + limit;
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(OFFSET_KEY, offset);
		binds.put(LIMIT_KEY, limit);
		binds.put(ROW_START_KEY, rowStart);
		binds.put(ROW_END_KEY, rowEnd);

		String orderby = getOrderByPart(sql);
		String distinctStr = "";
		String loweredString = sql.toLowerCase(Locale.ROOT);
		String sqlPartString = sql;
		if (loweredString.trim().startsWith("select")) {
			int index = 6;
			if (loweredString.trim().startsWith("select distinct")) {
				distinctStr = "DISTINCT ";
				index = 15;
			}
			sqlPartString = sqlPartString.trim().substring(index);
		}
		if (orderby == null || orderby.isEmpty()) {
			orderby = "ORDER BY CURRENT_TIMESTAMP";
		}
		String result = "WITH query AS (SELECT " + distinctStr + "TOP 100 PERCENT "
				+ " ROW_NUMBER() OVER (" + orderby + ") as __row_number__, "
				+ sqlPartString
				+ ") SELECT * FROM query WHERE __row_number__ BETWEEN :" + ROW_START_KEY
				+ " AND :" + ROW_END_KEY + " ORDER BY __row_number__";
		return new LimitSql(result, binds);
	}

	private static String buildWithLiterals(String querySqlString, int rowStart, int rowEnd) {
		String orderby = getOrderByPart(querySqlString);
		String distinctStr = "";
		String loweredString = querySqlString.toLowerCase(Locale.ROOT);
		String sqlPartString = querySqlString;
		if (loweredString.trim().startsWith("select")) {
			int index = 6;
			if (loweredString.trim().startsWith("select distinct")) {
				distinctStr = "DISTINCT ";
				index = 15;
			}
			sqlPartString = sqlPartString.trim().substring(index);
		}
		if (orderby == null || orderby.isEmpty()) {
			orderby = "ORDER BY CURRENT_TIMESTAMP";
		}
		return "WITH query AS (SELECT " + distinctStr + "TOP 100 PERCENT "
				+ " ROW_NUMBER() OVER (" + orderby + ") as __row_number__, "
				+ sqlPartString
				+ ") SELECT * FROM query WHERE __row_number__ BETWEEN "
				+ rowStart + " AND " + rowEnd + " ORDER BY __row_number__";
	}

	static String getOrderByPart(String sql) {
		String loweredString = sql.toLowerCase(Locale.ROOT);
		int orderByIndex = loweredString.lastIndexOf("order by");
		if (orderByIndex != -1) {
			return sql.substring(orderByIndex);
		}
		return "";
	}
}
