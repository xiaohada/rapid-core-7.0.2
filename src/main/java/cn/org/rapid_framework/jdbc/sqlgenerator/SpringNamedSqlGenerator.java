package cn.org.rapid_framework.jdbc.sqlgenerator;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;

import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Column;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Table;

/**
 * Generates CRUD SQL with Spring named parameters ({@code :propertyName}) for a {@link Table}.
 * Suitable for {@code NamedParameterJdbcTemplate}. Selective INSERT/UPDATE accept optional
 * property whitelists so null fields do not overwrite database defaults.
 *
 * @see Table
 * @see SqlGenerator
 */
public class SpringNamedSqlGenerator implements SqlGenerator {
	private final Table table;

	public SpringNamedSqlGenerator(Table table) {
		this.table = table;
	}

	public List<Column> getColumns() {
		return table.getColumns();
	}

	public String getTableName() {
		return table.getTableName();
	}

	public List<Column> getPrimaryKeyColumns() {
		return table.getPrimaryKeyColumns();
	}

	public Table getTable() {
		return table;
	}

	public boolean isMultiPrimaryKey() {
		return getPrimaryKeyColumns().size() > 1;
	}

	public boolean isSinglePrimaryKey() {
		return getPrimaryKeyColumns().size() == 1;
	}

	public String getInsertSql() {
		return getInsertSql(null);
	}

	/**
	 * INSERT with an optional property whitelist.
	 * {@code null}/{@code empty} includeProperties means all insertable columns (same as {@link #getInsertSql()}).
	 * Used by selective insert so null fields do not overwrite DB defaults.
	 */
	public String getInsertSql(Collection<String> includeProperties) {
		Set<String> want = toPropertySet(includeProperties);
		StringBuilder sb = new StringBuilder("INSERT INTO ").append(getTableName()).append(" (");

		List<String> insertColumns = new ArrayList<>(getColumns().size());
		List<String> insertPlaceholderColumns = new ArrayList<>(getColumns().size());
		for (int i = 0; i < getColumns().size(); i++) {
			Column c = getColumns().get(i);
			if (!c.isInsertable()) {
				continue;
			}
			if (want != null && !want.contains(c.getPropertyName())) {
				continue;
			}
			insertColumns.add(c.getSqlName());
			insertPlaceholderColumns.add(getColumnPlaceholder(c));
		}
		if (insertColumns.isEmpty()) {
			throw new IllegalStateException("no insertable columns for table:" + getTableName());
		}

		sb.append(StringUtils.join(insertColumns.iterator(), ","));
		sb.append(" ) VALUES ( ");
		sb.append(StringUtils.join(insertPlaceholderColumns.iterator(), ","));
		sb.append(" ) ");
		return sb.toString();
	}

	public String getDeleteByPkSql() {
		if(isMultiPrimaryKey()) {
			return getDeleteByMultiPkSql();
		}else if(isSinglePrimaryKey()) {
			return getDeleteBySinglePkSql();
		}
		throw new IllegalStateException("not found primary key config on table:"+table.getTableName());
	}

	public String getSelectByPkSql() {
		if(isMultiPrimaryKey()) {
			return getSelectByMultiPkSql();
		}else if(isSinglePrimaryKey()) {
			return getSelectBySinglePkSql();
		}
		throw new IllegalStateException("not found primary key config on table:"+table.getTableName());
	}

	public String getUpdateByPkSql() {
		return getUpdateByPkSql(null);
	}

	/**
	 * UPDATE SET with optional property whitelist (null = all updatable non-PK columns).
	 * Empty whitelist after filtering throws; callers should skip update when no fields change.
	 */
	public String getUpdateByPkSql(Collection<String> includeProperties) {
		if (getPrimaryKeyColumns().isEmpty()) {
			throw new IllegalStateException("not found primary key config on table:" + table.getTableName());
		}

		List<String> updateColumns = getUpdateColumnFragments(includeProperties);
		if (updateColumns.isEmpty()) {
			throw new IllegalStateException("no updatable columns for table:" + getTableName());
		}

		StringBuilder sb = new StringBuilder("UPDATE ").append(getTableName()).append(" SET ");
		sb.append(StringUtils.join(updateColumns.iterator(), ","));
		sb.append(" WHERE ");

		for (int i = 0; i < getPrimaryKeyColumns().size(); i++) {
			Column c = getPrimaryKeyColumns().get(i);
			sb.append(c.getSqlName()).append(" = ").append(getColumnPlaceholder(c));
			if (i < getPrimaryKeyColumns().size() - 1) {
				sb.append(" AND ");
			}
		}
		return sb.toString();
	}

	private List<String> getUpdateColumnFragments(Collection<String> includeProperties) {
		Set<String> want = toPropertySet(includeProperties);
		List<Column> columns = getColumns();
		List<String> updateColumns = new ArrayList<>(columns.size());
		for (int i = 0; i < columns.size(); i++) {
			Column c = columns.get(i);
			if (!c.isUpdatable() || c.isPrimaryKey()) {
				continue;
			}
			if (want != null && !want.contains(c.getPropertyName())) {
				continue;
			}
			updateColumns.add(c.getSqlName() + " = " + getColumnPlaceholder(c));
		}
		return updateColumns;
	}

	/** null means no filter; an empty collection matches no columns. */
	private static Set<String> toPropertySet(Collection<String> includeProperties) {
		if (includeProperties == null) {
			return null;
		}
		Set<String> want = new HashSet<>();
		for (String p : includeProperties) {
			if (p != null && !p.isBlank()) {
				want.add(p);
			}
		}
		return want;
	}

	public String getDeleteByMultiPkSql() {
		StringBuilder sb = new StringBuilder("DELETE FROM ").append(getTableName());

		sb.append(" WHERE ");

		List<Column> primaryKeyColumns = getPrimaryKeyColumns();
		for(int i = 0; i < primaryKeyColumns.size(); i++) {
			Column c = primaryKeyColumns.get(i);
			sb.append(c.getSqlName()+" = "+getColumnPlaceholder(c));
			if(i < primaryKeyColumns.size() - 1)
				sb.append(" AND ");
		}
		return sb.toString();
	}

	public String getDeleteBySinglePkSql() {
		checkIsSinglePrimaryKey();
		List<Column> primaryKeyColumns = getPrimaryKeyColumns();

		StringBuilder sb = new StringBuilder("DELETE FROM ").append(getTableName());

		sb.append(" WHERE ");

		sb.append(getSinglePrimaryKeyWhere());
		return sb.toString();
	}

	public String getSelectByMultiPkSql() {
		StringBuilder sb = new StringBuilder("SELECT "+getColumnsSql()+" FROM " + getTableName()+" WHERE ");
		List<Column> primaryKeyColumns = getPrimaryKeyColumns();
		for(int i = 0; i < primaryKeyColumns.size(); i++) {
			Column c = primaryKeyColumns.get(i);
			sb.append(c.getSqlName()+" = "+getColumnPlaceholder(c));
			if(i < primaryKeyColumns.size() - 1)
				sb.append(" AND ");
		}
		return sb.toString();
	}

	public String getSelectBySinglePkSql() {
		checkIsSinglePrimaryKey();
		List<Column> primaryKeyColumns = getPrimaryKeyColumns();

		StringBuilder sb = new StringBuilder("SELECT "+getColumnsSql()+" FROM " + getTableName()+" WHERE ");
		sb.append(getSinglePrimaryKeyWhere());
		return sb.toString();
	}

	public String getColumnsSql() {
		return getColumnsSql(null);
	}

	public String getColumnsSql(String columnPrefix) {
		String realPrefix = "";
		if (StringUtils.isNotEmpty(columnPrefix)) {
			if (!columnPrefix.matches("^[A-Za-z_][A-Za-z0-9_]*$")) {
				throw new IllegalArgumentException("invalid column prefix/alias: " + columnPrefix);
			}
			realPrefix = columnPrefix + ".";
		}
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < getColumns().size(); i++) {
			Column c = getColumns().get(i);
			sb.append(realPrefix).append(c.getSqlName()).append(' ').append(c.getPropertyName());
			if (i < getColumns().size() - 1) {
				sb.append(',');
			}
		}
		return sb.toString();
	}
	
	/** Named bind placeholder, e.g. {@code :userId}. */
	protected String getColumnPlaceholder(Column c) {
		return ":" + c.getPropertyName();
	}

	/**
	 * Single-PK WHERE fragment using a named parameter (same style as composite PK).
	 * Example: {@code user_id = :userId}
	 */
	protected String getSinglePrimaryKeyWhere() {
		Column c = getPrimaryKeyColumns().get(0);
		return c.getSqlName() + " = " + getColumnPlaceholder(c);
	}

	private void checkIsSinglePrimaryKey() {
		if(getPrimaryKeyColumns().size() != 1) {
			throw new IllegalStateException("expected single primary key on table:"+getTableName()+",but was primary keys:"+getPrimaryKeyColumns());
		}
	}


}
