package cn.org.rapid_framework.jdbc.dialect;

import cn.org.rapid_framework.jdbc.entity.EntitySql;
import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

/** Ensures EntitySql / XSqlAutoQuery quoting follows the dialect instance, not a stale global default. */
class DialectQuoteConsistencyTest {

	@Table(name = "demo_user")
	public static class DemoUser {
		@Id
		@Column(name = "id")
		private Long id;
		@Column(name = "user_name")
		private String userName;
		@Column(name = "del_flag")
		private String delFlag;

		public Long getId() {
			return id;
		}

		public void setId(Long id) {
			this.id = id;
		}

		public String getUserName() {
			return userName;
		}

		public void setUserName(String userName) {
			this.userName = userName;
		}

		public String getDelFlag() {
			return delFlag;
		}

		public void setDelFlag(String delFlag) {
			this.delFlag = delFlag;
		}
	}

	@BeforeEach
	@AfterEach
	void reset() {
		Dialects.setDefault(new MySQL8Dialect());
	}

	@Test
	void entitySql_page_usesDialectQuotes() {
		EntitySql mysql = EntitySql.of(DemoUser.class, new MySQL8Dialect());
		EntitySql kingbase = EntitySql.of(DemoUser.class, new KingbaseDialect());

		String mysqlSql = mysql.page(Map.of("S_userName", "a", "limit", 10)).sql();
		String kbSql = kingbase.page(Map.of("S_userName", "a", "limit", 10)).sql();

		Assertions.assertTrue(mysqlSql.contains("`user_name`") || mysqlSql.contains("`del_flag`"), mysqlSql);
		Assertions.assertTrue(kbSql.contains("\"user_name\"") || kbSql.contains("\"del_flag\""), kbSql);
		Assertions.assertFalse(kbSql.contains("`"), kbSql);
	}

	@Test
	void namedQueryTemplate_quotesPerDialect() {
		String mysql = EntitySql.of(DemoUser.class, new OceanBaseMySQLDialect()).namedQueryTemplate("t");
		String pg = EntitySql.of(DemoUser.class, new GaussDBDialect()).namedQueryTemplate("t");
		Assertions.assertTrue(mysql.contains("`user_name`"), mysql);
		Assertions.assertTrue(pg.contains("\"user_name\""), pg);
	}
}
