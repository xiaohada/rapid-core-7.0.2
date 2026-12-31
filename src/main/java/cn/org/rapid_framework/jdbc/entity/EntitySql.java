package cn.org.rapid_framework.jdbc.entity;

import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Column;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.MetadataCreateUtils;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Table;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.SqlBuildUtils;
import cn.org.rapid_framework.xsql.XSqlAutoQuery;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Entity query facade (no CRUD SQL generator). Soft-delete uses numeric {@code 0}/{@code 2}.
 * Quoting / pagination / {@code REGEXP_} follow {@link Dialect}.
 */
public final class EntitySql {

	/** Soft-delete active row value (numeric). */
	public static final int SOFT_DELETE_ACTIVE = 0;
	/** Soft-delete deleted row value (numeric). */
	public static final int SOFT_DELETE_DELETED = 2;

	private static final Pattern SAFE_ALIAS = Pattern.compile("^[A-Za-z_][A-Za-z0-9_]*$");
	private static final ConcurrentHashMap<String, EntitySql> CACHE = new ConcurrentHashMap<>();

	private final Class<?> entityClass;
	private final Table table;
	private final String softDeleteColumn;
	private final Dialect dialect;

	private EntitySql(Class<?> entityClass, Dialect dialect) {
		this.entityClass = entityClass;
		this.dialect = dialect == null ? Dialects.getDefault() : dialect;
		this.table = MetadataCreateUtils.createTable(entityClass);
		validateIdentifiers(table);
		this.softDeleteColumn = detectSoftDelete(table);
	}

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

	public String tableName() {
		return table.getTableName();
	}

	public String softDeleteColumn() {
		return softDeleteColumn;
	}

	public String columns() {
		return columns("t");
	}

	public String columns(String alias) {
		String a = safeAlias(alias);
		return table.getColumns().stream()
				.map(c -> a + "." + c.getSqlName())
				.collect(Collectors.joining(", "));
	}

	/**
	 * Logical delete SQL when a delete-flag column exists ({@code del_flag}/{@code deleted}/{@code is_deleted}).
	 * Sets the flag to numeric {@link #SOFT_DELETE_DELETED} ({@code 2}).
	 */
	public String softDeleteByPk() {
		if (softDeleteColumn == null) {
			throw new IllegalStateException(tableName() + " has no soft-delete column (del_flag/deleted/is_deleted)");
		}
		Column pk = singlePk();
		return "UPDATE " + tableName() + " SET " + dialect.quote(softDeleteColumn) + " = " + SOFT_DELETE_DELETED
				+ " WHERE " + dialect.quote(pk.getSqlName()) + " = :" + pk.getPropertyName();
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
			if (isLikeFriendly(c)) {
				sb.append("/~ AND ").append(dialect.regexpMatch(q, "{REGEXP_" + prop + "}")).append(" ~/\n");
			}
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
		return Dialects.callWith(dialect, () -> new RapidXsqlBuilder().generate(namedQueryTemplate("t"), f));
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
			from += " WHERE 1=1 AND " + a + "." + dialect.quote(softDeleteColumn) + " = " + SOFT_DELETE_ACTIVE;
		}
		String select = columns(a);
		String defaultOrder = table.getPrimaryKeyColumns().isEmpty() ? a + ".id DESC"
				: a + "." + table.getPrimaryKeyColumns().get(0).getSqlName() + " DESC";
		return XSqlAutoQuery.page(entityClass, a, select, from, defaultOrder, f, dialect);
	}

	private Column singlePk() {
		List<Column> pks = table.getPrimaryKeyColumns();
		if (pks.size() != 1) {
			throw new IllegalStateException(tableName() + " requires single primary key");
		}
		return pks.get(0);
	}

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
		return "AND " + alias + "." + dialect.quote(softDeleteColumn) + " = " + SOFT_DELETE_ACTIVE + "\n";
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
