package cn.org.rapid_framework.jdbc.entity;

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

/** Offline tests for EntitySql and JPA metadata. */
class EntitySqlTest {

	@BeforeEach
	void clear() {
		EntitySql.clearCache();
	}

	@Test
	void jpaMetadata_and_entitySql() {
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
		String insert = es.insert();
		Assertions.assertFalse(insert.contains("(id,"));
		Assertions.assertTrue(insert.contains("biz_name") && insert.contains("payload"));

		DemoEntity e = new DemoEntity();
		e.setName("n1");
		e.setStatus(Status.ON);
		Map<String, Object> params = es.toParamMap(e);
		Assertions.assertEquals("ON", params.get("status"));
		Assertions.assertEquals("n1", params.get("name"));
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
	void insertSelective_skipsNull_preservesDefaults() {
		EntitySql es = EntitySql.of(DemoEntity.class);
		DemoEntity e = new DemoEntity();
		e.setName("only-name");
		/* status / payload / orderId left null are omitted from INSERT */
		EntitySql.SqlParams sp = es.insertSelective(e);
		Assertions.assertTrue(sp.sql().contains("biz_name"));
		Assertions.assertFalse(sp.sql().contains("status"));
		Assertions.assertFalse(sp.sql().contains("payload"));
		Assertions.assertEquals("only-name", sp.params().get("name"));
		Assertions.assertFalse(sp.params().containsKey("status"));
	}

	@Test
	void updateSelective_requiresPk_and_skipsNull() {
		EntitySql es = EntitySql.of(DemoEntity.class);
		DemoEntity e = new DemoEntity();
		e.setId(9L);
		e.setName("n2");
		EntitySql.SqlParams sp = es.updateSelective(e);
		Assertions.assertTrue(sp.sql().toUpperCase().startsWith("UPDATE"));
		Assertions.assertTrue(sp.sql().contains("biz_name"));
		Assertions.assertFalse(sp.sql().contains("status ="));
		Assertions.assertEquals(9L, sp.params().get("id"));
		Assertions.assertEquals("n2", sp.params().get("name"));
	}

	@Test
	void selectDeleteByPk_useNamedPlaceholders() {
		EntitySql es = EntitySql.of(DemoEntity.class);
		String select = es.selectByPk();
		String delete = es.deleteByPk();
		Assertions.assertTrue(select.contains("id = :id"), select);
		Assertions.assertFalse(select.contains("= ?"), select);
		Assertions.assertTrue(delete.contains("id = :id"), delete);
		Assertions.assertFalse(delete.contains("= ?"), delete);
	}

	@Test
	void softDeleteByPk_usesNamedPlaceholder_whenDelFlagPresent() {
		EntitySql es = EntitySql.of(SoftDemo.class);
		String sql = es.softDeleteByPk();
		Assertions.assertTrue(sql.contains("del_flag = '2'"), sql);
		Assertions.assertTrue(sql.contains("id = :id"), sql);
		Assertions.assertFalse(sql.contains("= ?"), sql);
	}

	@Test
	void page_rejectsUnsafeAlias() {
		EntitySql es = EntitySql.of(DemoEntity.class);
		Assertions.assertThrows(cn.org.rapid_framework.xsql.XsqlException.class,
				() -> es.page("t;drop", Map.of("limit", 10)));
		Assertions.assertThrows(IllegalArgumentException.class,
				() -> es.columns("t`x"));
	}

	@jakarta.persistence.Entity
	@jakarta.persistence.Table(name = "soft_demo")
	public static class SoftDemo {
		@Id
		private Long id;
		@jakarta.persistence.Column(name = "del_flag")
		private String delFlag;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public String getDelFlag() { return delFlag; }
		public void setDelFlag(String delFlag) { this.delFlag = delFlag; }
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
