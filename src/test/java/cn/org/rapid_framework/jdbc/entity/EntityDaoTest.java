package cn.org.rapid_framework.jdbc.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/** Offline API tests for EntitySql / EntityDao helpers (no live DB). */
class EntityDaoTest {

	@Table(name = "demo_user")
	public static class DemoUser {
		@Id
		@Column(name = "id")
		private Long id;
		@Column(name = "name")
		private String name;
		@Column(name = "del_flag")
		private Integer delFlag;

		public Long getId() {
			return id;
		}

		public void setId(Long id) {
			this.id = id;
		}

		public String getName() {
			return name;
		}

		public void setName(String name) {
			this.name = name;
		}

		public Integer getDelFlag() {
			return delFlag;
		}

		public void setDelFlag(Integer delFlag) {
			this.delFlag = delFlag;
		}
	}

	@Test
	void entitySql_namedQuery_andSoftDelete() {
		EntitySql es = EntitySql.of(DemoUser.class);
		Assertions.assertTrue(es.softDeleteByPk().contains(":id"), es.softDeleteByPk());
		Assertions.assertTrue(es.softDeleteByPk().contains("= 2"), es.softDeleteByPk());
		Assertions.assertTrue(es.namedQueryTemplate("t").contains("del_flag"), es.namedQueryTemplate("t"));
		Assertions.assertTrue(es.namedQueryTemplate("t").contains("= 0"), es.namedQueryTemplate("t"));

		var fr = es.namedQuery(Map.of("LK_name", "ann", "sortColumns", "id desc"));
		Assertions.assertTrue(fr.xsql().contains(":LK_name"), fr.xsql());
		Assertions.assertEquals("%ann%", fr.acceptedFilters().get("LK_name"));
	}

	@Test
	void entityDao_rejectsNullJdbc() {
		Assertions.assertThrows(NullPointerException.class, () -> EntityDao.of(null, DemoUser.class));
		Assertions.assertThrows(NullPointerException.class, () -> EntityDao.of(null, null));
	}

	@Test
	void pageRecord_pageNumber() {
		EntityDao.Page<DemoUser> page = new EntityDao.Page<>(List.of(), 45, 20, 10);
		Assertions.assertEquals(3, page.pageNumber());
		Assertions.assertEquals(45, page.total());
	}
}
