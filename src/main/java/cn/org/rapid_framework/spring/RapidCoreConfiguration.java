package cn.org.rapid_framework.spring;

import cn.org.rapid_framework.jdbc.RapidQueries;
import cn.org.rapid_framework.jdbc.dialect.Dialect;
import cn.org.rapid_framework.jdbc.dialect.DialectResolver;
import cn.org.rapid_framework.jdbc.dialect.Dialects;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import javax.sql.DataSource;

/**
 * Optional Spring wiring for host apps.
 * <pre>{@code
 * @Import(RapidCoreConfiguration.class)
 * }</pre>
 * Set {@code rapid.jdbc.dialect=mysql57|mysql8|postgresql|oracle12c|...} or leave blank to auto-detect from DataSource.
 */
@Configuration
public class RapidCoreConfiguration {

	@Bean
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
	public RapidXsqlBuilder rapidXsqlBuilder() {
		return new RapidXsqlBuilder();
	}

	@Bean
	public RapidQueries rapidQueries(NamedParameterJdbcTemplate namedParameterJdbcTemplate,
			RapidXsqlBuilder rapidXsqlBuilder, Dialect rapidDialect) {
		return RapidQueries.of(namedParameterJdbcTemplate, rapidXsqlBuilder, rapidDialect);
	}
}
