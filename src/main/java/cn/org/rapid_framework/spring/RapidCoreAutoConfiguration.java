package cn.org.rapid_framework.spring;

import cn.org.rapid_framework.jdbc.RapidQueries;
import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.DialectResolver;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;

/**
 * Spring Boot 4 auto-configuration: dialect + {@link RapidQueries}.
 * Property {@code rapid.jdbc.dialect} pins a versioned dialect; otherwise JDBC metadata is used.
 */
@AutoConfiguration(afterName = {
		"org.springframework.boot.jdbc.autoconfigure.JdbcTemplateAutoConfiguration",
		"org.springframework.boot.autoconfigure.jdbc.JdbcTemplateAutoConfiguration" })
@ConditionalOnClass(NamedParameterJdbcTemplate.class)
@ConditionalOnBean(NamedParameterJdbcTemplate.class)
public class RapidCoreAutoConfiguration {

	@Bean
	@ConditionalOnMissingBean
	public Dialect rapidDialect(ObjectProvider<DataSource> dataSource,
			@Value("${rapid.jdbc.dialect:}") String dialectName) {
		Dialect dialect;
		if (dialectName != null && !dialectName.isBlank()) {
			dialect = DialectResolver.fromName(dialectName);
		} else {
			DataSource ds = dataSource.getIfAvailable();
			dialect = ds != null ? DialectResolver.fromDataSource(ds) : Dialects.getDefault();
		}
		Dialects.setDefault(dialect);
		return dialect;
	}

	@Bean
	@ConditionalOnMissingBean
	public RapidXsqlBuilder rapidXsqlBuilder() {
		return new RapidXsqlBuilder();
	}

	@Bean
	@ConditionalOnMissingBean
	public RapidQueries rapidQueries(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
			RapidXsqlBuilder rapidXsqlBuilder, Dialect rapidDialect) {
		return RapidQueries.of(namedParameterJdbcTemplate, rapidXsqlBuilder, rapidDialect);
	}
}
