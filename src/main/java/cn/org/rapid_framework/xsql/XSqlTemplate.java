package cn.org.rapid_framework.xsql;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable query template metadata: columns, FROM, base fields and whitelists. */
public final class XSqlTemplate {

	/** Standard base field column names. */
	public static final List<String> BASE_FIELDS = List.of("id", "create_by", "create_time", "update_by", "update_time",
			"del_flag");

	/** Association declaration: JOIN fragment or batch SQL. */
	public record Link(String name, String linkTable, String joinSql, String columns, String batchSql, String ownerKey,
			String childKey, String resultKey) {
		public boolean isBatch() {
			return batchSql != null && !batchSql.isBlank();
		}
	}

	private final String key;
	private final String title;
	private final String selectSql;
	private final String fromSql;
	private final Map<String, String> baseFields; /* base field column name to SQL expression */
	private final Map<String, String> sortable; /* sort field (camel/snake) to real column expression */
	private final Set<String> filters; /* allowed condition key whitelist */
	private final Map<String, Link> links; /* link name to association declaration */
	private final String defaultOrderBy; /* default template sort (may be empty) */

	private XSqlTemplate(Builder b) {
		this.key = b.key;
		this.title = b.title;
		this.selectSql = b.selectSql;
		this.fromSql = b.fromSql;
		this.baseFields = Collections.unmodifiableMap(new LinkedHashMap<>(b.baseFields));
		this.sortable = Collections.unmodifiableMap(new LinkedHashMap<>(b.sortable));
		this.filters = Collections.unmodifiableSet(new LinkedHashSet<>(b.filters));
		this.links = Collections.unmodifiableMap(new LinkedHashMap<>(b.links));
		this.defaultOrderBy = b.defaultOrderBy == null ? "" : b.defaultOrderBy;
	}

	public static Builder of(String key, String title) {
		return new Builder(key, title);
	}

	public String key() {
		return key;
	}

	public String title() {
		return title;
	}

	public String selectSql() {
		return selectSql;
	}

	public String fromSql() {
		return fromSql;
	}

	public Map<String, String> baseFields() {
		return baseFields;
	}

	public Map<String, String> sortable() {
		return sortable;
	}

	public Set<String> filters() {
		return filters;
	}

	public Map<String, Link> links() {
		return links;
	}

	public String defaultOrderBy() {
		return defaultOrderBy;
	}

	/** Returns public template metadata without raw SQL. */
	public Map<String, Object> meta() {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("key", key);
		m.put("title", title);
		m.put("baseFields", BASE_FIELDS);
		m.put("sortable", List.copyOf(sortable.keySet()));
		m.put("filters", List.copyOf(filters));
		List<Map<String, Object>> ls = new java.util.ArrayList<>();
		links.forEach((name, l) -> ls.add(Map.of("param", "link_" + name, "table", l.linkTable(), "mode",
				l.isBatch() ? "batch" : "join", "resultKey", l.isBatch() ? l.resultKey() : "-")));
		m.put("links", ls);
		return m;
	}

	public static final class Builder {
		private final String key;
		private final String title;
		private String selectSql = "";
		private String fromSql = "";
		private String defaultOrderBy = "";
		private final Map<String, String> baseFields = new LinkedHashMap<>();
		private final Map<String, String> sortable = new LinkedHashMap<>();
		private final Set<String> filters = new LinkedHashSet<>();
		private final Map<String, Link> links = new LinkedHashMap<>();

		private Builder(String key, String title) {
			this.key = key;
			this.title = title;
		}

		public Builder select(String sql) {
			this.selectSql = sql.strip();
			return this;
		}

		public Builder from(String sql) {
			this.fromSql = sql.strip();
			return this;
		}

		public Builder orderBy(String sql) {
			this.defaultOrderBy = sql.strip();
			return this;
		}

		/** Declares the six base field expressions. */
		public Builder base(String idExpr, String createTimeExpr, String updateTimeExpr, String createByExpr,
				String updateByExpr) {
			baseFields.put("id", idExpr);
			baseFields.put("create_by", createByExpr == null ? "NULL" : createByExpr);
			baseFields.put("create_time", createTimeExpr == null ? "NULL" : createTimeExpr);
			baseFields.put("update_by", updateByExpr == null ? "NULL" : updateByExpr);
			baseFields.put("update_time", updateTimeExpr == null ? "NULL" : updateTimeExpr);
			baseFields.put("del_flag", "'0'");
			return this;
		}

		/** Declares id and create_time only. */
		public Builder baseMinimal(String idExpr, String createTimeExpr) {
			return base(idExpr, createTimeExpr, null, null, null);
		}

		/** Registers a sortable field and its column expression. */
		public Builder sort(String name, String columnExpr) {
			sortable.put(name, columnExpr);
			return this;
		}

		/** Registers allowed filter keys. */
		public Builder filters(String... names) {
			Collections.addAll(filters, names);
			return this;
		}

		/** Registers a JOIN-style link. */
		public Builder linkJoin(String name, String linkTable, String joinSql, String columns) {
			links.put(name, new Link(name, linkTable, joinSql, columns, null, null, null, null));
			return this;
		}

		/** Registers a BATCH-style link. */
		public Builder linkBatch(String name, String linkTable, String batchSql, String ownerKey, String childKey,
				String resultKey) {
			links.put(name, new Link(name, linkTable, null, null, batchSql, ownerKey, childKey, resultKey));
			return this;
		}

		public XSqlTemplate build() {
			return new XSqlTemplate(this);
		}
	}
}
