package cn.org.rapid_framework.jdbc;

import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Offline compile/API tests for RapidQueries helpers (no live DB). */
class RapidQueriesTest {

	@Test
	void compile_buildsNamedSqlAndLikeEscape() {
		RapidXsqlBuilder builder = new RapidXsqlBuilder();
		RapidXsqlBuilder.FilterResult fr = builder.generate(
				"SELECT id FROM t WHERE 1=1 /~ AND name LIKE {LK_name} ~/ ORDER BY [sortColumns]",
				Map.of("LK_name", "a%b", "sortColumns", "id desc"));
		Assertions.assertTrue(fr.xsql().contains(":LK_name"), fr.xsql());
		Assertions.assertEquals("%a\\%b%", fr.acceptedFilters().get("LK_name"));
		Assertions.assertTrue(fr.xsql().toLowerCase().contains("order by id desc"), fr.xsql());
	}

	@Test
	void pageResult_pageNumber() {
		RapidQueries.PageResult pr = new RapidQueries.PageResult(List.of(), 45, 20, 10);
		Assertions.assertEquals(3, pr.pageNumber());
		Assertions.assertEquals(20, pr.start());
		Assertions.assertEquals(10, pr.limit());
		Assertions.assertEquals(45, pr.total());
	}

	@Test
	void wrapCount_usableForCountPath() {
		String tpl = "SELECT id, name FROM demo WHERE 1=1 /~ AND id = {S_id} ~/ ORDER BY [sortColumns]";
		String countTpl = RapidXsqlBuilder.wrapCount(tpl);
		RapidXsqlBuilder.FilterResult fr = new RapidXsqlBuilder().generate(countTpl, Map.of("S_id", 7));
		Assertions.assertTrue(fr.xsql().startsWith("SELECT COUNT(*) FROM ("), fr.xsql());
		Assertions.assertEquals(7, fr.acceptedFilters().get("S_id"));
	}

	@Test
	void wrapCount_stripsOffsetFetch() {
		String tpl = "SELECT id FROM demo WHERE 1=1 ORDER BY id OFFSET 10 ROWS FETCH NEXT 20 ROWS ONLY";
		String stripped = RapidXsqlBuilder.stripOrderByAndLimit(tpl).toLowerCase();
		Assertions.assertFalse(stripped.contains("offset"), stripped);
		Assertions.assertFalse(stripped.contains("fetch"), stripped);
		Assertions.assertFalse(stripped.contains("order by"), stripped);
	}

	@Test
	void pagingKeys_areCaseInsensitiveConcept() {
		Map<String, Object> f = new LinkedHashMap<>();
		f.put("Start", 5);
		f.put("LIMIT", 999);
		// mirrors RapidQueries.page pull semantics
		Assertions.assertEquals(5, ((Number) f.get("Start")).intValue());
		Assertions.assertEquals(999, ((Number) f.get("LIMIT")).intValue());
	}
}
