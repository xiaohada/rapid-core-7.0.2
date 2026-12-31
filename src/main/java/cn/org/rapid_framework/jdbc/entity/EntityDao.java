package cn.org.rapid_framework.jdbc.entity;

import cn.org.rapid_framework.jdbc.RapidQueries;
import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Column;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.XsqlException;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Thin entity DAO over {@link EntitySql} + {@link NamedParameterJdbcTemplate}.
 * Pagination and identifier quoting follow the configured {@link Dialect}.
 */
public final class EntityDao<T> {

	private final NamedParameterJdbcTemplate jdbc;
	private final EntitySql sql;
	private final Class<T> entityClass;
	private final RapidQueries queries;
	private final Dialect dialect;
	private final BeanPropertyRowMapper<T> rowMapper;

	private EntityDao(NamedParameterJdbcTemplate jdbc, Class<T> entityClass, Dialect dialect) {
		this.jdbc = Objects.requireNonNull(jdbc, "NamedParameterJdbcTemplate required");
		this.entityClass = Objects.requireNonNull(entityClass, "entityClass required");
		this.dialect = dialect == null ? Dialects.getDefault() : dialect;
		this.sql = EntitySql.of(entityClass, this.dialect);
		this.queries = RapidQueries.of(jdbc, this.dialect);
		this.rowMapper = BeanPropertyRowMapper.newInstance(entityClass);
	}

	public static <T> EntityDao<T> of(NamedParameterJdbcTemplate jdbc, Class<T> entityClass) {
		return new EntityDao<>(jdbc, entityClass, Dialects.getDefault());
	}

	public static <T> EntityDao<T> of(NamedParameterJdbcTemplate jdbc, Class<T> entityClass, Dialect dialect) {
		return new EntityDao<>(jdbc, entityClass, dialect);
	}

	public EntitySql sql() {
		return sql;
	}

	public Dialect dialect() {
		return dialect;
	}

	public Class<T> entityClass() {
		return entityClass;
	}

	public int insert(T entity) {
		return jdbc.update(sql.insert(), new MapSqlParameterSource(sql.toParamMap(entity)));
	}

	public int insertSelective(T entity) {
		EntitySql.SqlParams sp = sql.insertSelective(entity);
		return jdbc.update(sp.sql(), new MapSqlParameterSource(sp.params()));
	}

	public int updateByPk(T entity) {
		return jdbc.update(sql.updateByPk(), new MapSqlParameterSource(sql.toParamMap(entity)));
	}

	public int updateSelective(T entity) {
		EntitySql.SqlParams sp = sql.updateSelective(entity);
		return jdbc.update(sp.sql(), new MapSqlParameterSource(sp.params()));
	}

	public int deleteById(Object id) {
		return jdbc.update(sql.deleteByPk(), pkSource(id));
	}

	public int softDeleteById(Object id) {
		return jdbc.update(sql.softDeleteByPk(), pkSource(id));
	}

	public Optional<T> findById(Object id) {
		List<T> rows = jdbc.query(sql.selectByPk(), pkSource(id), rowMapper);
		if (rows == null || rows.isEmpty()) {
			return Optional.empty();
		}
		return Optional.ofNullable(rows.get(0));
	}

	/** Named-parameter list using {@link EntitySql#namedQuery(Map)}. */
	public List<T> list(Map<String, ?> filters) {
		RapidXsqlBuilder.FilterResult fr = sql.namedQuery(filters);
		return jdbc.query(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()), rowMapper);
	}

	/**
	 * Typed page + total count. Consumes {@code start}/{@code limit} from filters when present.
	 */
	public Page<T> page(Map<String, ?> filters) {
		Map<String, Object> f = filters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filters);
		int start = intVal(pull(f, "start"), 0);
		int limit = intVal(pull(f, "limit"), RapidQueries.DEFAULT_LIMIT);
		if (start < 0) {
			start = 0;
		}
		if (limit <= 0) {
			limit = RapidQueries.DEFAULT_LIMIT;
		}
		if (limit > RapidQueries.MAX_LIMIT) {
			limit = RapidQueries.MAX_LIMIT;
		}

		RapidXsqlBuilder.FilterResult fr = sql.namedQuery(f);
		Dialect.LimitSql lim = dialect.paginateNamed(fr.xsql(), start, limit);
		Map<String, Object> bind = new LinkedHashMap<>(fr.acceptedFilters());
		bind.putAll(lim.binds());
		List<T> rows = jdbc.query(lim.sql(), new MapSqlParameterSource(bind), rowMapper);
		int total = queries.count(sql.namedQueryTemplate("t"), f);
		return new Page<>(rows, total, start, limit);
	}

	/** Typed page result. */
	public record Page<T>(List<T> rows, int total, int start, int limit) {
		public int pageNumber() {
			if (limit <= 0) {
				return 1;
			}
			return start / limit + 1;
		}
	}

	private MapSqlParameterSource pkSource(Object id) {
		if (id == null) {
			throw new XsqlException(sql.tableName() + " primary key value required");
		}
		List<Column> pks = sql.table().getPrimaryKeyColumns();
		if (pks.size() != 1) {
			throw new XsqlException(sql.tableName() + " requires a single primary key for id helpers");
		}
		return new MapSqlParameterSource(pks.get(0).getPropertyName(), id);
	}

	private static Object pull(Map<String, Object> f, String key) {
		Object v = f.remove(key);
		if (v != null) {
			return v;
		}
		for (String k : List.copyOf(f.keySet())) {
			if (k != null && k.equalsIgnoreCase(key)) {
				return f.remove(k);
			}
		}
		return null;
	}

	private static int intVal(Object v, int def) {
		if (v == null) {
			return def;
		}
		if (v instanceof Number n) {
			return n.intValue();
		}
		try {
			return Integer.parseInt(String.valueOf(v).trim());
		} catch (Exception e) {
			return def;
		}
	}
}
