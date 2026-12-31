package cn.org.rapid_framework.jdbc.entity;

import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.jdbc.sqlgenerator.SpringNamedSqlGenerator;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Column;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.MetadataCreateUtils;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Table;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.SqlBuildUtils;
import cn.org.rapid_framework.xsql.XSqlAutoQuery;

import java.beans.BeanInfo;
import java.beans.Introspector;
import java.beans.PropertyDescriptor;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * Entity-first CRUD and query SQL facade for {@code NamedParameterJdbcTemplate}.
 * Table/column identifiers from JPA metadata are validated; quoting/pagination follow {@link Dialect}.
 */
public final class EntitySql {

	private static final Pattern SAFE_ALIAS = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
	private static final ConcurrentHashMap<String, EntitySql> CACHE = new ConcurrentHashMap<>();

	private final Class<?> entityClass;
	private final Table table;
	private final SpringNamedSqlGenerator generator;
	private final String softDeleteColumn;
	private final Dialect dialect;

	private EntitySql(Class<?> entityClass, Dialect dialect) {
		this.entityClass = entityClass;
		this.dialect = dialect == null ? Dialects.getDefault() : dialect;
		this.table = MetadataCreateUtils.createTable(entityClass);
		validateIdentifiers(table);
		this.generator = new SpringNamedSqlGenerator(table);
		this.softDeleteColumn = detectSoftDelete(table);
	}

	/** Validates table and column names from JPA metadata. */
	private static void validateIdentifiers(Table table) {
		String tn = table.getTableName();
		if (tn == null || !tn.matches("^[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?$")) {
			throw new cn.org.rapid_framework.xsql.XsqlException("invalid SQL table name: " + tn);
		}
		for (Column c : table.getColumns()) {
			String cn = c.getSqlName();
			if (cn == null || !cn.matches("^[A-Za-z_][A-Za-z0-9_]*$")) {
				throw new cn.org.rapid_framework.xsql.XsqlException("invalid SQL column name: " + cn);
			}
		}
	}

	public static EntitySql of(Class<?> entityClass) {
		return of(entityClass, Dialects.getDefault());
	}

	public static EntitySql of(Class<?> entityClass, Dialect dialect) {
		if (entityClass == null) {
			throw new IllegalArgumentException("entityClass required");
		}
		Dialect d = dialect == null ? Dialects.getDefault() : dialect;
		String key = entityClass.getName() + "@" + d.getClass().getName();
		return CACHE.computeIfAbsent(key, k -> new EntitySql(entityClass, d));
	}

	public static void clearCache() {
		CACHE.clear();
		MetadataCreateUtils.clearCache();
		SqlBuildUtils.clearMetaCache();
	}

	public Class<?> entityClass() {
		return entityClass;
	}

	public Dialect dialect() {
		return dialect;
	}

	public Table table() {
		return table;
	}

	public SpringNamedSqlGenerator generator() {
		return generator;
	}

	public String tableName() {
		return table.getTableName();
	}

	public String insert() {
		return generator.getInsertSql();
	}

	/** INSERT with the listed insertable properties. */
	public String insert(Collection<String> includeProperties) {
		return generator.getInsertSql(includeProperties);
	}

	public String updateByPk() {
		return generator.getUpdateByPkSql();
	}

	/** UPDATE by PK with the listed properties. */
	public String updateByPk(Collection<String> includeProperties) {
		return generator.getUpdateByPkSql(includeProperties);
	}

	/** INSERT with non-empty properties only. */
	public SqlParams insertSelective(Object entity) {
		Map<String, Object> all = toParamMap(entity);
		Map<String, Object> nonNull = nonEmptyParams(all, true);
		if (nonNull.isEmpty()) {
			throw new IllegalStateException(tableName() + " insertSelective: no non-null columns");
		}
		return new SqlParams(generator.getInsertSql(nonNull.keySet()), nonNull);
	}

	/** UPDATE by PK with non-empty properties only. */
	public SqlParams updateSelective(Object entity) {
		Map<String, Object> all = toParamMap(entity);
		Column pk = singlePk();
		Object pkVal = all.get(pk.getPropertyName());
		if (RapidXsqlBuilder.isEmpty(pkVal)) {
			throw new IllegalStateException(tableName() + " updateSelective requires primary key");
		}
		Map<String, Object> set = nonEmptyParams(all, false);
		set.remove(pk.getPropertyName());
		if (set.isEmpty()) {
			throw new IllegalStateException(tableName() + " updateSelective: no columns to update");
		}
		Map<String, Object> params = new LinkedHashMap<>(set);
		params.put(pk.getPropertyName(), pkVal);
		return new SqlParams(generator.getUpdateByPkSql(set.keySet()), params);
	}

	/** Named SQL with its bind parameter map. */
	public record SqlParams(String sql, Map<String, Object> params) {
	}

	private Map<String, Object> nonEmptyParams(Map<String, Object> all, boolean forInsert) {
		Map<String, Object> out = new LinkedHashMap<>();
		Map<String, Column> byProp = new LinkedHashMap<>();
		for (Column c : table.getColumns()) {
			byProp.put(c.getPropertyName(), c);
		}
		for (Map.Entry<String, Object> e : all.entrySet()) {
			if (RapidXsqlBuilder.isEmpty(e.getValue())) {
				continue;
			}
			Column c = byProp.get(e.getKey());
			if (c == null) {
				continue;
			}
			if (forInsert && !c.isInsertable()) {
				continue;
			}
			if (!forInsert && (c.isPrimaryKey() || !c.isUpdatable())) {
				continue;
			}
			out.put(e.getKey(), e.getValue());
		}
		return out;
	}

	public String deleteByPk() {
		return generator.getDeleteByPkSql();
	}

	/**
	 * Logical delete SQL when a delete-flag column exists ({@code del_flag}/{@code deleted}/{@code is_deleted}),
	 * otherwise falls back to physical {@link #deleteByPk()}. Uses a named PK bind for
	 * {@code NamedParameterJdbcTemplate}.
	 */
	public String softDeleteByPk() {
		if (softDeleteColumn == null) {
			return deleteByPk();
		}
		Column pk = singlePk();
		return "UPDATE " + tableName() + " SET " + softDeleteColumn + " = '2' WHERE "
				+ pk.getSqlName() + " = :" + pk.getPropertyName();
	}

	public String selectByPk() {
		return generator.getSelectByPkSql();
	}

	public String columns() {
		return generator.getColumnsSql();
	}

	public String columns(String alias) {
		return generator.getColumnsSql(alias);
	}

	/** Builds a RapidXsql template with S_/LK_/IN_ blocks for non-PK columns. */
	public String namedQueryTemplate(String alias) {
		String a = safeAlias(alias);
		StringBuilder sb = new StringBuilder();
		sb.append("SELECT ").append(columns(a)).append("\nFROM ").append(tableName()).append(' ').append(a);
		sb.append("\nWHERE 1=1\n");
		sb.append(softDeleteClause(a));
		for (Column c : table.getColumns()) {
			if (c.isPrimaryKey()) {
				continue;
			}
			String prop = c.getPropertyName();
			String q = a + "." + dialect.quote(c.getSqlName());
			sb.append("/~ AND ").append(q).append(" = {S_").append(prop).append("} ~/\n");
			if (isLikeFriendly(c)) {
				sb.append("/~ AND ").append(q).append(" LIKE {LK_").append(prop).append("} ~/\n");
			}
			sb.append("/~ AND ").append(q).append(" IN ({IN_").append(prop).append("}) ~/\n");
		}
		sb.append("ORDER BY [sortColumns]\n");
		return sb.toString();
	}

	private static boolean isLikeFriendly(Column c) {
		Class<?> t = c.getJavaType();
		if (t == null) {
			return true;
		}
		if (t == String.class || CharSequence.class.isAssignableFrom(t)) {
			return true;
		}
		return c.isLob() && !byte[].class.equals(t) && !Byte[].class.equals(t);
	}

	/** Builds a named-parameter query. */
	public RapidXsqlBuilder.FilterResult namedQuery(Map<String, ?> filters) {
		Map<String, Object> f = new LinkedHashMap<>();
		if (filters != null) {
			f.putAll(filters);
		}
		if (!f.containsKey("sortColumns") && !f.containsKey("sort_columns")) {
			Column pk = table.getPrimaryKeyColumns().isEmpty() ? null : table.getPrimaryKeyColumns().get(0);
			f.put("sortColumns", pk == null ? "id desc" : pk.getPropertyName() + " desc");
		}
		return new RapidXsqlBuilder().generate(namedQueryTemplate("t"), f);
	}

	/** Builds paginated data and COUNT SQL with '?' bind parameters. */
	public XSqlAutoQuery.Result page(Map<String, Object> filters) {
		return page("t", filters);
	}

	public XSqlAutoQuery.Result page(String alias, Map<String, Object> filters) {
		String a = safeAlias(alias);
		Map<String, Object> f = filters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filters);
		String from = tableName() + " " + a;
		if (softDeleteColumn != null) {
			from += " WHERE 1=1 AND " + a + "." + dialect.quote(softDeleteColumn) + " = '0'";
		}
		String select = columns(a);
		String defaultOrder = table.getPrimaryKeyColumns().isEmpty() ? a + ".id DESC"
				: a + "." + table.getPrimaryKeyColumns().get(0).getSqlName() + " DESC";
		return XSqlAutoQuery.page(entityClass, a, select, from, defaultOrder, f, dialect);
	}

	/** Converts an entity bean to a named parameter map. */
	public Map<String, Object> toParamMap(Object entity) {
		Map<String, Object> out = new LinkedHashMap<>();
		if (entity == null) {
			return out;
		}
		try {
			BeanInfo info = Introspector.getBeanInfo(entity.getClass());
			Map<String, Column> byProp = new LinkedHashMap<>();
			for (Column c : table.getColumns()) {
				byProp.put(c.getPropertyName(), c);
			}
			for (PropertyDescriptor pd : info.getPropertyDescriptors()) {
				Column col = byProp.get(pd.getName());
				if (col == null || pd.getReadMethod() == null) {
					continue;
				}
				Object v = pd.getReadMethod().invoke(entity);
				out.put(pd.getName(), convertBindValue(col, v));
			}
		} catch (Exception e) {
			throw new IllegalStateException("toParamMap failed for " + entityClass.getName(), e);
		}
		return out;
	}

	private static Object convertBindValue(Column col, Object v) {
		if (v == null) {
			return null;
		}
		if (col.isEnumerated() && v instanceof Enum<?> en) {
			return col.isEnumOrdinal() ? en.ordinal() : en.name();
		}
		return v;
	}

	private Column singlePk() {
		List<Column> pks = table.getPrimaryKeyColumns();
		if (pks.size() != 1) {
			throw new IllegalStateException(tableName() + " requires single primary key");
		}
		return pks.get(0);
	}

	/** Null/blank becomes {@code t}; otherwise must be a simple SQL identifier. */
	private static String safeAlias(String alias) {
		if (alias == null || alias.isBlank()) {
			return "t";
		}
		if (!SAFE_ALIAS.matcher(alias).matches()) {
			throw new cn.org.rapid_framework.xsql.XsqlException("invalid table alias: " + alias);
		}
		return alias;
	}

	private String softDeleteClause(String alias) {
		if (softDeleteColumn == null) {
			return "";
		}
		return "AND " + alias + "." + dialect.quote(softDeleteColumn) + " = '0'\n";
	}

	private static String detectSoftDelete(Table table) {
		for (Column c : table.getColumns()) {
			String s = c.getSqlName().toLowerCase(Locale.ROOT);
			if ("del_flag".equals(s) || "deleted".equals(s) || "is_deleted".equals(s)) {
				return c.getSqlName();
			}
		}
		return null;
	}
}
