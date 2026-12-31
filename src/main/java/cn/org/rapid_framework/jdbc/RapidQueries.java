package cn.org.rapid_framework.jdbc;

import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder.FilterResult;
import cn.org.rapid_framework.xsql.XsqlException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Convenience wrapper around {@link NamedParameterJdbcTemplate} + {@link RapidXsqlBuilder}.
 * Typical host wiring:
 * <pre>{@code
 * @Bean
 * RapidQueries rapidQueries(NamedParameterJdbcTemplate namedJdbc) {
 *     return RapidQueries.of(namedJdbc);
 * }
 * }</pre>
 * Or {@code @Import(cn.org.rapid_framework.spring.RapidCoreConfiguration.class)}.
 */
public final class RapidQueries {

	public static final int DEFAULT_LIMIT = 20;
	public static final int MAX_LIMIT = 500;

	private final NamedParameterJdbcTemplate jdbc;
	private final RapidXsqlBuilder builder;

	private RapidQueries(NamedParameterJdbcTemplate jdbc, RapidXsqlBuilder builder) {
		this.jdbc = Objects.requireNonNull(jdbc, "NamedParameterJdbcTemplate required");
		this.builder = builder == null ? new RapidXsqlBuilder() : builder;
	}

	public static RapidQueries of(NamedParameterJdbcTemplate jdbc) {
		return new RapidQueries(jdbc, new RapidXsqlBuilder());
	}

	public static RapidQueries of(NamedParameterJdbcTemplate jdbc, RapidXsqlBuilder builder) {
		return new RapidQueries(jdbc, builder);
	}

	public NamedParameterJdbcTemplate jdbc() {
		return jdbc;
	}

	public RapidXsqlBuilder builder() {
		return builder;
	}

	/** Builds SQL + binds without executing. */
	public FilterResult compile(String template, Map<String, ?> filters) {
		return builder.generate(template, filters);
	}

	public List<Map<String, Object>> queryForList(String template, Map<String, ?> filters) {
		FilterResult fr = builder.generate(template, filters);
		return jdbc.queryForList(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
	}

	public <T> List<T> query(String template, Map<String, ?> filters, RowMapper<T> rowMapper) {
		FilterResult fr = builder.generate(template, filters);
		return jdbc.query(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()), rowMapper);
	}

	public <T> List<T> query(String template, Map<String, ?> filters, Class<T> elementType) {
		return query(template, filters, org.springframework.jdbc.core.BeanPropertyRowMapper.newInstance(elementType));
	}

	/** COUNT(*) over the same filter template ({@link RapidXsqlBuilder#wrapCount}). */
	public int count(String template, Map<String, ?> filters) {
		FilterResult fr = builder.generate(RapidXsqlBuilder.wrapCount(template), filters);
		Integer n = jdbc.queryForObject(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()), Integer.class);
		return n == null ? 0 : n;
	}

	public int update(String template, Map<String, ?> filters) {
		FilterResult fr = builder.generate(template, filters);
		return jdbc.update(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
	}

	/**
	 * Runs data query with {@code LIMIT start,limit} plus a matching COUNT.
	 * {@code start}/{@code limit} keys inside filters are consumed as paging controls when present.
	 */
	public PageResult page(String template, Map<String, ?> filters) {
		Map<String, Object> f = filters == null ? new LinkedHashMap<>() : new LinkedHashMap<>(filters);
		int start = intVal(pull(f, "start"), 0);
		int limit = intVal(pull(f, "limit"), DEFAULT_LIMIT);
		if (start < 0) {
			start = 0;
		}
		if (limit <= 0) {
			limit = DEFAULT_LIMIT;
		}
		if (limit > MAX_LIMIT) {
			limit = MAX_LIMIT;
		}
		return page(template, f, start, limit);
	}

	public PageResult page(String template, Map<String, ?> filters, int start, int limit) {
		if (template == null || template.isBlank()) {
			throw new XsqlException("page template required");
		}
		if (start < 0) {
			start = 0;
		}
		if (limit <= 0) {
			limit = DEFAULT_LIMIT;
		}
		if (limit > MAX_LIMIT) {
			limit = MAX_LIMIT;
		}
		FilterResult data = builder.generate(template, filters);
		Map<String, Object> params = new LinkedHashMap<>(data.acceptedFilters());
		params.put("__start", start);
		params.put("__limit", limit);
		String sql = data.xsql() + " LIMIT :__start, :__limit";
		List<Map<String, Object>> rows = jdbc.queryForList(sql, new MapSqlParameterSource(params));
		int total = count(template, filters);
		return new PageResult(rows, total, start, limit);
	}

	/** Page slice for named-parameter list APIs. */
	public record PageResult(List<Map<String, Object>> rows, int total, int start, int limit) {
		public int pageNumber() {
			if (limit <= 0) {
				return 1;
			}
			return start / limit + 1;
		}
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
