package cn.org.rapid_framework.spring;

import cn.org.rapid_framework.jdbc.RapidQueries;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Optional Spring wiring for host apps.
 * <pre>{@code
 * @SpringBootApplication
 * @Import(RapidCoreConfiguration.class)
 * public class App { }
 * }</pre>
 * Requires a {@link NamedParameterJdbcTemplate} bean (usually from {@code DataSource} auto-config).
 */
@Configuration
public class RapidCoreConfiguration {

	@Bean
	public RapidXsqlBuilder rapidXsqlBuilder() {
		return new RapidXsqlBuilder();
	}

	@Bean
	public RapidQueries rapidQueries(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
			RapidXsqlBuilder rapidXsqlBuilder) {
		return RapidQueries.of(namedParameterJdbcTemplate, rapidXsqlBuilder);
	}
}
