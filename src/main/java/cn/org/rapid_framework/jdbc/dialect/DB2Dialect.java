package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Classic DB2: {@code rownumber() over(...)} wrap.
 * Prefer {@link DB2V11Dialect} for LUW 11.1+ OFFSET/FETCH.
 */
public class DB2Dialect extends Dialect {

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
		return "db2";
	}

	@Override
	public String displayName() {
		return "DB2 (rownumber)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	private static String getRowNumber(String sql) {
		StringBuilder rownumber = new StringBuilder(50).append("rownumber() over(");
		int orderByIndex = sql.toLowerCase(Locale.ROOT).indexOf("order by");
		if (orderByIndex > 0 && !hasDistinct(sql)) {
			rownumber.append(sql.substring(orderByIndex));
		}
		rownumber.append(") as rownumber_,");
		return rownumber.toString();
	}

	private static boolean hasDistinct(String sql) {
		return sql.toLowerCase(Locale.ROOT).contains("select distinct");
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		int startOfSelect = sql.toLowerCase(Locale.ROOT).indexOf("select");
		StringBuilder pagingSelect = new StringBuilder(sql.length() + 100)
				.append(sql, 0, startOfSelect)
				.append("select * from ( select ")
				.append(getRowNumber(sql));
		if (hasDistinct(sql)) {
			pagingSelect.append(" row_.* from ( ")
					.append(sql.substring(startOfSelect))
					.append(" ) as row_");
		} else {
			pagingSelect.append(sql.substring(startOfSelect + 6));
		}
		pagingSelect.append(" ) as temp_ where rownumber_ ");
		if (offset > 0) {
			String endString = offsetPlaceholder + "+" + limitPlaceholder;
			pagingSelect.append("between ").append(offsetPlaceholder).append("+1 and ").append(endString);
		} else {
			pagingSelect.append("<= ").append(limitPlaceholder);
		}
		return pagingSelect.toString();
	}

	@Override
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(OFFSET_KEY, offset);
		binds.put(LIMIT_KEY, limit);
		binds.put(ROW_START_KEY, offset + 1);
		binds.put(ROW_END_KEY, offset + limit);

		int startOfSelect = sql.toLowerCase(Locale.ROOT).indexOf("select");
		StringBuilder pagingSelect = new StringBuilder(sql.length() + 100)
				.append(sql, 0, startOfSelect)
				.append("select * from ( select ")
				.append(getRowNumber(sql));
		if (hasDistinct(sql)) {
			pagingSelect.append(" row_.* from ( ")
					.append(sql.substring(startOfSelect))
					.append(" ) as row_");
		} else {
			pagingSelect.append(sql.substring(startOfSelect + 6));
		}
		pagingSelect.append(" ) as temp_ where rownumber_ ");
		if (offset > 0) {
			pagingSelect.append("between :").append(ROW_START_KEY).append(" and :").append(ROW_END_KEY);
		} else {
			pagingSelect.append("<= :").append(LIMIT_KEY);
		}
		return new LimitSql(pagingSelect.toString(), binds);
	}
}
