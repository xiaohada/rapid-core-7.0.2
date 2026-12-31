package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.Dialects;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Entity-driven paginated query builder. */
public final class XSqlAutoQuery {

	private static final int DEFAULT_LIMIT = 20;
	private static final int MAX_LIMIT = 500;
	private static final Pattern WHERE_CLAUSE = Pattern.compile("\\bwhere\\b", Pattern.CASE_INSENSITIVE);
	private static final Pattern SAFE_IDENT = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");

	private XSqlAutoQuery() {
	}

	public record Result(String sql, String countSql, List<Object> args, List<Object> countArgs, int start, int limit) {
	}

	/** Builds paginated data and COUNT SQL from entity metadata and filters. */
	public static Result page(Class<?> entityClass, String alias, String selectSql, String fromSql,
			String defaultOrderBy, Map<String, Object> filters) {
		return page(entityClass, alias, selectSql, fromSql, defaultOrderBy, filters, Dialects.getDefault());
	}

	public static Result page(Class<?> entityClass, String alias, String selectSql, String fromSql,
			String defaultOrderBy, Map<String, Object> filters, Dialect dialect) {
		requireEntity(entityClass);
		Dialect d = dialect == null ? Dialects.getDefault() : dialect;
		return Dialects.callWith(d, () -> pageUnderDialect(entityClass, alias, selectSql, fromSql, defaultOrderBy,
				filters, d));
	}

	private static Result pageUnderDialect(Class<?> entityClass, String alias, String selectSql, String fromSql,
			String defaultOrderBy, Map<String, Object> filters, Dialect d) {
		Map<String, Object> f = filters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filters);
		int start = intVal(pull(f, "start"), 0);
		int limit = intVal(pull(f, "limit"), DEFAULT_LIMIT);
		String orderName = str(pull(f, "ordername"));
		String order = str(pull(f, "order"));
		if (start < 0)
			start = 0;
		if (limit <= 0)
			limit = DEFAULT_LIMIT;
		if (limit > MAX_LIMIT)
			limit = MAX_LIMIT;

		String a = (alias == null || alias.isBlank()) ? "t" : alias;
		if (!SAFE_IDENT.matcher(a).matches()) {
			throw new XsqlException("invalid table alias: " + a);
		}
		String from = (fromSql == null || fromSql.isBlank()) ? SqlBuildUtils.tableName(entityClass) + " " + a : fromSql;
		String select = (selectSql == null || selectSql.isBlank()) ? (a + ".*") : selectSql;

		SqlBuildUtils.Cond cond = SqlBuildUtils.buildQueryConditions(entityClass, a, f);
		String where = cond.sql();
		String baseFrom = from.trim();
		if (!WHERE_CLAUSE.matcher(baseFrom).find()) {
			baseFrom = baseFrom + " WHERE 1=1";
		}

		String orderBy = SqlBuildUtils.sanitizeSortColumns(orderName, entityClass, a);
		if (!orderBy.isEmpty()) {
			String dir = "desc".equalsIgnoreCase(order) ? "DESC" : "ASC";
			String[] cols = orderBy.split(",");
			List<String> parts = new ArrayList<>();
			for (String c : cols)
				parts.add(c.trim() + " " + dir);
			orderBy = String.join(", ", parts);
		} else if (defaultOrderBy != null && !defaultOrderBy.isBlank()) {
			orderBy = defaultOrderBy;
		} else {
			orderBy = a + ".id DESC";
		}

		List<Object> args = new ArrayList<>(cond.args());
		String baseSql = "SELECT " + select + " FROM " + baseFrom + where + " ORDER BY " + orderBy;
		String sql = d.getLimitString(baseSql, start, limit);
		String countSql = "SELECT COUNT(*) FROM " + baseFrom + where;
		return new Result(sql, countSql, List.copyOf(args), List.copyOf(args), start, limit);
	}

	/** Removes and returns a control key (case-insensitive). */
	private static Object pull(Map<String, Object> f, String key) {
		Object v = f.remove(key);
		if (v != null)
			return v;
		for (String k : new ArrayList<>(f.keySet())) {
			if (k.equalsIgnoreCase(key))
				return f.remove(k);
		}
		if ("ordername".equals(key)) {
			v = f.remove("ORDERNAME");
			if (v != null)
				return v;
		}
		if ("order".equals(key)) {
			v = f.remove("ORDER");
			if (v != null)
				return v;
		}
		return null;
	}

	private static int intVal(Object v, int def) {
		if (v == null)
			return def;
		try {
			return Integer.parseInt(String.valueOf(v).trim());
		} catch (Exception e) {
			return def;
		}
	}

	private static String str(Object v) {
		return v == null ? null : String.valueOf(v).trim();
	}

	public static void requireEntity(Class<?> entityClass) {
		if (entityClass == null)
			throw new XsqlException("dynamic query requires an entity type");
	}
}
