package cn.org.rapid_framework.xsql;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

/** Offline tests for RapidXsqlBuilder and SqlBuildUtils. */
class RapidXsqlBuilderTest {

	private final RapidXsqlBuilder builder = new RapidXsqlBuilder();

	@Test
	void conditionalBlocks_and_likeEscape() {
		String tpl = """
				SELECT id FROM t WHERE 1=1
				/~ AND name LIKE {LK_name} ~/
				/~ AND status = {S_status} ~/
				ORDER BY [sortColumns]
				""";
		RapidXsqlBuilder.FilterResult fr = builder.generate(tpl, Map.of("LK_name", "a%b", "sortColumns", "id desc"));
		Assertions.assertTrue(fr.xsql().contains("name LIKE :LK_name"));
		Assertions.assertFalse(fr.xsql().contains("status ="));
		Assertions.assertEquals("%a\\%b%", fr.acceptedFilters().get("LK_name"));
		Assertions.assertEquals("id desc", fr.acceptedFilters().get("sortColumns"));
	}

	@Test
	void sanitizeSort_rejectsInjection() {
		/* Drop the whole string when it contains ; */
		Assertions.assertEquals("", RapidXsqlBuilder.sanitizeSort("code asc; drop table x"));
		Assertions.assertEquals("", RapidXsqlBuilder.sanitizeSort("1=1"));
		Assertions.assertEquals("code asc, name desc",
				RapidXsqlBuilder.sanitizeSort("code asc, name desc, drop table"));
		Assertions.assertEquals("t.code desc", RapidXsqlBuilder.sanitizeSort("t.code desc"));
	}

	@Test
	void stripOrderByAndLimit_and_wrapCount() {
		String tpl = "SELECT id FROM t WHERE 1=1 /~ ORDER BY [sortColumns] ~/ LIMIT 10";
		String stripped = RapidXsqlBuilder.stripOrderByAndLimit(tpl);
		Assertions.assertFalse(stripped.toLowerCase().contains("order by"));
		Assertions.assertFalse(stripped.toLowerCase().contains("limit"));
		Assertions.assertTrue(RapidXsqlBuilder.wrapCount(tpl).startsWith("SELECT COUNT(*) FROM ("));
	}

	@Test
	void filtersOf_and_putPresent() {
		Map<String, Object> f = SqlBuildUtils.filtersOf("S_status", "DONE", "LK_name", "", "in_ids", List.of(1, 2));
		Assertions.assertEquals("DONE", f.get("S_status"));
		Assertions.assertFalse(f.containsKey("LK_name"));
		Assertions.assertEquals(List.of(1, 2), f.get("IN_ids"));

		SqlBuildUtils.putPresent(f, "lk_code", "X");
		Assertions.assertEquals("X", f.get("LK_code"));
	}

	@Test
	void inList_prepared() {
		Map<String, Object> prepared = SqlBuildUtils.prepareFilters(Map.of("in_ids", "1,2,3"));
		Assertions.assertInstanceOf(List.class, prepared.get("IN_ids"));
		Assertions.assertEquals(3, ((List<?>) prepared.get("IN_ids")).size());
	}
}
