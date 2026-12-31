package cn.org.rapid_framework.jdbc.entity;

import cn.org.rapid_framework.jdbc.dialect.KingbaseDialect;
import cn.org.rapid_framework.jdbc.dialect.MySQL8Dialect;
import cn.org.rapid_framework.jdbc.dialect.Oracle12cDialect;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Column;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.MetadataCreateUtils;
import cn.org.rapid_framework.jdbc.sqlgenerator.metadata.Table;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.SqlBuildUtils;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;

import java.util.List;
import java.util.Map;

/** Offline tests for EntitySql query facade and JPA metadata. */
class EntitySqlTest {

	@BeforeEach
	void clear() {
		EntitySql.clearCache();
	}

	@Test
	void jpaMetadata_and_columns() {
		Table t = MetadataCreateUtils.createTable(DemoEntity.class);
		Assertions.assertEquals("demo_entity", t.getTableName());
		Assertions.assertEquals("id", t.getPrimaryKeyColumns().get(0).getSqlName());
		Assertions.assertNull(t.getColumnByPropertyName("displayName"));
		Assertions.assertEquals("biz_name", t.getColumnByPropertyName("name").getSqlName());
		Assertions.assertTrue(t.getColumnByPropertyName("ver").isVersion());
		Assertions.assertTrue(t.getColumnByPropertyName("payload").isLob());
		Column st = t.getColumnByPropertyName("status");
		Assertions.assertTrue(st.isEnumerated());
		Assertions.assertFalse(st.isEnumOrdinal());
		Assertions.assertEquals("order_id", t.getColumnByPropertyName("orderId").getSqlName());

		EntitySql es = EntitySql.of(DemoEntity.class);
		Assertions.assertTrue(es.columns("t").contains("t.biz_name"), es.columns("t"));
		Assertions.assertTrue(es.namedQueryTemplate("t").contains("biz_name"), es.namedQueryTemplate("t"));
	}

	@Test
	void filterPrefix_canonicalize_and_likeEscape() {
		Assertions.assertEquals("IN_ids", SqlBuildUtils.canonicalizeFilterKey("in_ids"));
		Assertions.assertEquals("LIKE_name", SqlBuildUtils.canonicalizeFilterKey("like_name"));
		Assertions.assertEquals("a\\%b\\_c", RapidXsqlBuilder.escapeLike("a%b_c"));
		Map<String, Object> prepared = SqlBuildUtils.prepareFilters(Map.of("in_ids", "1,2,3", "lk_name", "x"));
		Assertions.assertInstanceOf(List.class, prepared.get("IN_ids"));
		Assertions.assertEquals("x", prepared.get("LK_name"));
	}

	@Test
	void softDeleteByPk_usesNumericFlag() {
		EntitySql es = EntitySql.of(SoftDemo.class);
		String sql = es.softDeleteByPk();
		Assertions.assertTrue(sql.contains("= " + EntitySql.SOFT_DELETE_DELETED), sql);
		Assertions.assertFalse(sql.contains("'2'"), sql);
		Assertions.assertTrue(sql.contains(":id"), sql);
	}

	@Test
	void page_appliesNumericSoftDelete() {
		EntitySql es = EntitySql.of(SoftDemo.class, new MySQL8Dialect());
		var r = es.page(Map.of("limit", 10));
		Assertions.assertTrue(r.sql().contains("= " + EntitySql.SOFT_DELETE_ACTIVE), r.sql());
		Assertions.assertFalse(r.sql().contains("'0'"), r.sql());
	}

	@Test
	void regexp_inNamedTemplate_isDialectAware() {
		String mysql = EntitySql.of(SoftDemo.class, new MySQL8Dialect()).namedQueryTemplate("t");
		String pg = EntitySql.of(SoftDemo.class, new KingbaseDialect()).namedQueryTemplate("t");
		String ora = EntitySql.of(SoftDemo.class, new Oracle12cDialect()).namedQueryTemplate("t");
		Assertions.assertTrue(mysql.contains(" REGEXP {REGEXP_"), mysql);
		Assertions.assertTrue(pg.contains(" ~ {REGEXP_"), pg);
		Assertions.assertTrue(ora.contains("REGEXP_LIKE("), ora);
	}

	@Test
	void page_rejectsUnsafeAlias() {
		EntitySql es = EntitySql.of(DemoEntity.class);
		Assertions.assertThrows(cn.org.rapid_framework.xsql.XsqlException.class,
				() -> es.page("t;drop", Map.of("limit", 10)));
		Assertions.assertThrows(cn.org.rapid_framework.xsql.XsqlException.class,
				() -> es.columns("t`x"));
	}

	@jakarta.persistence.Entity
	@jakarta.persistence.Table(name = "soft_demo")
	public static class SoftDemo {
		@Id
		private Long id;
		@jakarta.persistence.Column(name = "del_flag")
		private Integer delFlag;
		@jakarta.persistence.Column(name = "name")
		private String name;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public Integer getDelFlag() { return delFlag; }
		public void setDelFlag(Integer delFlag) { this.delFlag = delFlag; }
		public String getName() { return name; }
		public void setName(String name) { this.name = name; }
	}

	@jakarta.persistence.Entity
	@jakarta.persistence.Table(name = "demo_entity")
	public static class DemoEntity {
		@Id
		@GeneratedValue(strategy = GenerationType.IDENTITY)
		private Long id;
		@jakarta.persistence.Column(name = "biz_name")
		private String name;
		@Version
		private Long ver;
		@Lob
		private byte[] payload;
		@Enumerated(EnumType.STRING)
		private Status status;
		@JoinColumn(name = "order_id")
		private Long orderId;
		@Transient
		private String displayName;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public String getName() { return name; }
		public void setName(String name) { this.name = name; }
		public Long getVer() { return ver; }
		public void setVer(Long ver) { this.ver = ver; }
		public byte[] getPayload() { return payload; }
		public void setPayload(byte[] payload) { this.payload = payload; }
		public Status getStatus() { return status; }
		public void setStatus(Status status) { this.status = status; }
		public Long getOrderId() { return orderId; }
		public void setOrderId(Long orderId) { this.orderId = orderId; }
		public String getDisplayName() { return displayName; }
		public void setDisplayName(String displayName) { this.displayName = displayName; }
	}

	public enum Status { ON, OFF }
}
