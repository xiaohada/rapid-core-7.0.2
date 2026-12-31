package cn.org.rapid_framework.spring;

import cn.org.rapid_framework.jdbc.RapidQueries;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

/**
 * Spring Boot 4 auto-configuration. Active when {@link NamedParameterJdbcTemplate} is on the classpath
 * and present as a bean. Host apps that only use plain Spring can {@code @Import(RapidCoreConfiguration.class)} instead.
 */
@AutoConfiguration
@ConditionalOnClass(NamedParameterJdbcTemplate.class)
@ConditionalOnBean(NamedParameterJdbcTemplate.class)
public class RapidCoreAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean
	public RapidXsqlBuilder rapidXsqlBuilder() {
		return new RapidXsqlBuilder();
	}

	@Bean
	@ConditionalOnMissingBean
	public RapidQueries rapidQueries(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
			RapidXsqlBuilder rapidXsqlBuilder) {
		return RapidQueries.of(namedParameterJdbcTemplate, rapidXsqlBuilder);
	}
}
