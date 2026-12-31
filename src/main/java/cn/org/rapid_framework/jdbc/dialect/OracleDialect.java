package cn.org.rapid_framework.jdbc.dialect;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Oracle 11g and earlier: ROWNUM wrap. Prefer {@link Oracle12cDialect} for 12c+.
 */
public class OracleDialect extends Dialect {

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
		return "oracle";
	}

	@Override
	public String displayName() {
		return "Oracle 11g (ROWNUM)";
	}

	@Override
	public String regexpMatch(String columnExpr, String patternExpr) {
		return "REGEXP_LIKE(" + columnExpr + ", " + patternExpr + ")";
	}

	@Override
	public String getLimitString(String sql, int offset, String offsetPlaceholder, int limit, String limitPlaceholder) {
		requireLimit(offset);
		boolean[] forUpdate = new boolean[1];
		sql = trimForUpdate(sql, forUpdate);

		StringBuilder pagingSelect = new StringBuilder(sql.length() + 100);
		if (offset > 0) {
			pagingSelect.append("select * from ( select row_.*, rownum rownum_ from ( ");
		} else {
			pagingSelect.append("select * from ( ");
		}
		pagingSelect.append(sql);
		if (offset > 0) {
			String endString = offsetPlaceholder + "+" + limitPlaceholder;
			pagingSelect.append(" ) row_ ) where rownum_ <= ").append(endString)
					.append(" and rownum_ > ").append(offsetPlaceholder);
		} else {
			pagingSelect.append(" ) where rownum <= ").append(limitPlaceholder);
		}
		if (forUpdate[0]) {
			pagingSelect.append(" for update");
		}
		return pagingSelect.toString();
	}

	@Override
	public LimitSql paginateNamed(String sql, int offset, int limit) {
		requireLimit(offset);
		// Avoid offset+limit expression in SQL: bind precomputed row_end.
		boolean[] forUpdate = new boolean[1];
		String body = trimForUpdate(sql, forUpdate);
		Map<String, Object> binds = new LinkedHashMap<>();
		binds.put(OFFSET_KEY, offset);
		binds.put(LIMIT_KEY, limit);
		binds.put(ROW_END_KEY, offset + limit);

		StringBuilder pagingSelect = new StringBuilder(body.length() + 120);
		if (offset > 0) {
			pagingSelect.append("select * from ( select row_.*, rownum rownum_ from ( ")
					.append(body)
					.append(" ) row_ ) where rownum_ <= :").append(ROW_END_KEY)
					.append(" and rownum_ > :").append(OFFSET_KEY);
		} else {
			pagingSelect.append("select * from ( ")
					.append(body)
					.append(" ) where rownum <= :").append(LIMIT_KEY);
		}
		if (forUpdate[0]) {
			pagingSelect.append(" for update");
		}
		return new LimitSql(pagingSelect.toString(), binds);
	}
}
