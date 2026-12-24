package cn.org.rapid_framework.jdbc.sqlgenerator;

import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Table;

/**
 * Generates CRUD SQL from a Table object.
 *
 * <h3>API usage</h3>
 * <pre>
 * // table is a metadata class; CRUD SQL is generated from its data
 * Table table = new Table("user",new Column("user_id","userId",true),new Column("user_name","userName"));
 * SqlGenerator singleGenerator = new SpringNamedSqlGenerator(table);
 *
 * // sql value: INSERT user (user_id,user_name) VALUES (:userId,:userName)
 * String sql = singleGenerator.getInsertSql();
 * </pre>
 *
 * @see Table
 * @author badqiu
 *
 */
public interface SqlGenerator {
	/**
	 * @return INSERT user (user_id,user_name,pwd ) VALUES ( :userId,:userName,:pwd )
	 */
	public String getInsertSql();

	/**
	 * Tables with a single primary key use a fixed "?" placeholder; composite keys use each column propertyName as a named parameter.
	 *
	 * <pre>
	 * Single PK: UPDATE user SET (user_id = :userId,user_name = :userName ) WHERE user_id = ?
	 * Composite PK: UPDATE user SET (user_id = :userId,user_name = :userName ) WHERE user_id = :userId AND group_id = :groupId
	 * </pre>
	 */
	public String getUpdateByPkSql();

	/**
	 *
	 * Tables with a single primary key use a fixed "?" placeholder; composite keys use each column propertyName as a named parameter.
	 *
	 * <pre>
	 * Single PK: DELETE FROM user WHERE user_id = ?
	 * Composite PK: DELETE FROM user WHERE user_id = :userId AND group_id = :groupId
	 * </pre>
	 */
	public String getDeleteByPkSql();

	/**
	 * Tables with a single primary key use a fixed "?" placeholder; composite keys use each column propertyName as a named parameter.
	 *
	 * <pre>
	 * Single PK: SELECT user_id userId,user_name userName FROM user WHERE user_id = ?
	 * Composite PK: SELECT user_id userId,user_name userName FROM user WHERE user_id = :userId AND group_id = :groupId
	 * </pre>
	 */
	public String getSelectByPkSql();

	/**
	 * Gets the SQL fragment for columns, to be used in other SQL queries.
	 * @return user_id userId,user_name userName
	 */
	public String getColumnsSql();
	
	/**
	 * Adds a prefix and gets the SQL fragment for columns, to be used in other SQL queries.
	 * @return prefix.user_id prefix.userId,prefix.user_name userName
	 */
	public String getColumnsSql(String columnPrefix);


	public Table getTable();
}
