package cn.org.rapid_framework.xsql;

import cn.org.rapid_framework.jdbc.entity.EntitySql;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.List;
import java.util.Map;

/** Offline security and regression tests for Xsql engines. */
class XsqlSecurityRegressionTest {

	private final RapidXsqlBuilder builder = new RapidXsqlBuilder();

	@Test
	void stripOrderByAndLimit_preservesTrailingConditionBlocks() {
		String tpl = "SELECT id FROM t WHERE 1=1"
				+ " /~ AND a = {S_a} ~/"
				+ " ORDER BY [sortColumns]"
				+ " /~ AND b = {S_b} ~/"
				+ " LIMIT {limit}";
		String stripped = RapidXsqlBuilder.stripOrderByAndLimit(tpl);
		Assertions.assertTrue(stripped.contains("/~ AND a = {S_a} ~/"), stripped);
		Assertions.assertTrue(stripped.contains("/~ AND b = {S_b} ~/"), stripped);
		Assertions.assertFalse(stripped.toLowerCase().contains("order by"), stripped);
		Assertions.assertFalse(stripped.toLowerCase().contains("limit"), stripped);
		int opens = stripped.split("/~", -1).length - 1;
		int closes = stripped.split("~/", -1).length - 1;
		Assertions.assertEquals(opens, closes, "unbalanced block delimiters: " + stripped);
		RapidXsqlBuilder.FilterResult fr = builder.generate(RapidXsqlBuilder.wrapCount(tpl),
				Map.of("S_a", 1, "S_b", 2));
		Assertions.assertTrue(fr.xsql().startsWith("SELECT COUNT(*) FROM ("), fr.xsql());
		Assertions.assertEquals(1, fr.acceptedFilters().get("S_a"));
		Assertions.assertEquals(2, fr.acceptedFilters().get("S_b"));
	}

	@Test
	void generate_rejectsEmptyRequiredParameterOutsideBlock() {
		String tpl = "SELECT id FROM t WHERE status = {S_status}";
		XsqlException ex = Assertions.assertThrows(XsqlException.class,
				() -> builder.generate(tpl, Map.of()));
		Assertions.assertTrue(ex.getMessage().contains("S_status"), ex.getMessage());
	}

	@Test
	void generate_onlyAddsSortParameterWhenPlaceholderPresent() {
		RapidXsqlBuilder.FilterResult fr = builder.generate("SELECT id FROM t WHERE id = {S_id}",
				Map.of("S_id", 7));
		Assertions.assertFalse(fr.acceptedFilters().containsKey("sortColumns"));
	}

	@Test
	void namedConditions_nullSwitchHonorsValue() {
		Map<String, Object> filters = Map.of("NULL_deletedAt", false, "NOTNULL_code", true);
		String cond = SqlBuildUtils.buildNamedQueryConditions(SwitchEntity.class, "t", filters);
		RapidXsqlBuilder.FilterResult fr = builder.generate("SELECT id FROM demo_switch t WHERE 1=1 " + cond, filters);
		Assertions.assertFalse(fr.xsql().contains("IS NULL"), fr.xsql());
		Assertions.assertTrue(fr.xsql().contains("IS NOT NULL"), fr.xsql());
	}

	@Test
	void namedConditions_rejectsMaliciousColumnIdentifier() {
		XsqlException ex = Assertions.assertThrows(XsqlException.class,
				() -> SqlBuildUtils.buildNamedQueryConditions(InjectedEntity.class, "t", Map.of("S_x", 1)));
		Assertions.assertTrue(ex.getMessage().contains("identifier"), ex.getMessage());
	}

	@Test
	void entitySql_page_appliesSoftDeleteFilter() {
		EntitySql es = EntitySql.of(SoftDeleteEntity.class);
		XSqlAutoQuery.Result r = es.page(Map.of("limit", 10));
		Assertions.assertTrue(r.sql().contains("`del_flag` = '0'"), r.sql());
		Assertions.assertTrue(r.countSql().contains("`del_flag` = '0'"), r.countSql());
	}

	@Test
	void prepareFilters_ignoresBetweenSuffixKeys() {
		Map<String, Object> prepared = SqlBuildUtils.prepareFilters(Map.of(
				"BETWEEN_createTime_start", "2026-01-01",
				"BETWEEN_createTime_end", "2026-12-31"));
		Assertions.assertTrue(prepared.keySet().stream().noneMatch(k -> k.endsWith("_start_start")),
				prepared.toString());
	}

	@Test
	void autoQuery_doesNotDuplicateWhereWhenFromHasNewline() {
		XSqlAutoQuery.Result r = XSqlAutoQuery.page(SoftDeleteEntity.class, "t",
				"t.id", "demo_soft t\nwhere t.id > 0", "t.id DESC", Map.of("S_name", "x"));
		Assertions.assertEquals(1, r.sql().split("(?i)\\bwhere\\b").length - 1, r.sql());
	}

	@Test
	void sanitizeSort_blocksSqlInjectionPayloads() {
		String[] payloads = {
				"id; DROP TABLE t",
				"id/**/desc",
				"1=1",
				"id INTO outfile",
				"t.id union select password from user"
		};
		for (String p : payloads) {
			Assertions.assertEquals("", RapidXsqlBuilder.sanitizeSort(p), p);
		}
		/* Invalid fragments are dropped from mixed input */
		String mixed = RapidXsqlBuilder.sanitizeSort("id desc, (SELECT 1 FROM dual)");
		Assertions.assertEquals("id desc", mixed);
		Assertions.assertFalse(mixed.toUpperCase().contains("SELECT"), mixed);
	}

	@Test
	void builder_likeEscapeAndInLimit() {
		RapidXsqlBuilder.FilterResult fr = builder.generate(
				"SELECT id FROM t /~ AND name LIKE {LK_name} ~/ /~ AND id IN ({IN_ids}) ~/",
				Map.of("LK_name", "100%_\\A", "IN_ids", List.of(1, 2)));
		Assertions.assertEquals("%100\\%\\_\\\\A%", fr.acceptedFilters().get("LK_name"));
		Assertions.assertTrue(fr.xsql().contains("IN (:IN_ids)"), fr.xsql());

		int limit = SqlBuildUtils.maxInItems();
		if (limit > 0) {
			StringBuilder sb = new StringBuilder();
			for (int i = 0; i <= limit; i++) {
				if (i > 0) sb.append(',');
				sb.append(i);
			}
			Map<String, Object> prepared = SqlBuildUtils.prepareFilters(Map.of("IN_ids", sb.toString()));
			Assertions.assertEquals(limit, ((List<?>) prepared.get("IN_ids")).size());
		}
	}

	@Test
	void xsqlTemplate_enforcesWhitelists() {
		XSqlTemplate tpl = XSqlTemplate.of("demo", "Demo")
				.select("t.id")
				.from("demo_soft t WHERE 1=1 /~ AND t.name LIKE {LK_name} ~/")
				.baseMinimal("t.id", "t.create_time")
				.sort("id", "t.id")
				.filters("LK_name")
				.orderBy("t.id DESC")
				.build();
		XSqlBuilder.Result r = XSqlBuilder.page(tpl, Map.of(
				"LK_name", "a%b", "S_secret", "ignored", "start", "-5", "limit", "9999"));
		Assertions.assertFalse(r.sql().contains("S_secret"), r.sql());
		Assertions.assertEquals(0, r.start());
		Assertions.assertEquals(500, r.limit());
		Assertions.assertEquals("%a\\%b%", r.args().get(0));
		Assertions.assertThrows(XsqlException.class,
				() -> XSqlBuilder.page(tpl, Map.of("link_evil", "1")));
		Assertions.assertThrows(XsqlException.class,
				() -> XSqlBuilder.page(tpl, Map.of("ordername", "id;drop")));
	}

	@jakarta.persistence.Entity
	@Table(name = "demo_switch")
	public static class SwitchEntity {
		@Id
		private Long id;
		@Column(name = "deleted_at")
		private String deletedAt;
		@Column(name = "code")
		private String code;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public String getDeletedAt() { return deletedAt; }
		public void setDeletedAt(String deletedAt) { this.deletedAt = deletedAt; }
		public String getCode() { return code; }
		public void setCode(String code) { this.code = code; }
	}

	@jakarta.persistence.Entity
	@Table(name = "demo_injected")
	public static class InjectedEntity {
		@Id
		private Long id;
		@Column(name = "x` OR 1=1 --")
		private String x;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public String getX() { return x; }
		public void setX(String x) { this.x = x; }
	}

	@jakarta.persistence.Entity
	@Table(name = "demo_soft")
	public static class SoftDeleteEntity {
		@Id
		private Long id;
		@Column(name = "name")
		private String name;
		@Column(name = "del_flag")
		private String delFlag;

		public Long getId() { return id; }
		public void setId(Long id) { this.id = id; }
		public String getName() { return name; }
		public void setName(String name) { this.name = name; }
		public String getDelFlag() { return delFlag; }
		public void setDelFlag(String delFlag) { this.delFlag = delFlag; }
	}
}
