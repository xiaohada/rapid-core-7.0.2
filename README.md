# rapid-core 7.0.2

Xsql dynamic SQL and JDBC toolkit for JDK 21 / Spring Boot 4 / Jakarta EE.

All SQL values are bound through parameters; table, column and sort identifiers are checked against whitelists. Legacy high-risk components (SSRF, session deserialization, database-backed template loading) have been removed from both source and jar.

## Requirements

| Item | Value |
|---|---|
| JDK | 21+ |
| Spring Boot | 4.x (host provides `spring-core`, `spring-beans`, `spring-context`, `spring-jdbc`) |
| JPA annotations | `jakarta.persistence-api` (`provided` — pure JDBC hosts using `EntitySql`/`EntityDao` must declare it explicitly; Boot/JPA apps usually already have it) |
| Other provided | `commons-lang3`, `commons-beanutils:1.9.4`, `jakarta.validation-api`, `slf4j-api` |
| Databases | MySQL 5.7/8, MariaDB, PostgreSQL, Oracle 11g/12c+, SQL Server, DB2, H2, HSQLDB, Derby, Sybase; China: OceanBase, KingbaseES, GaussDB/openGauss, Dameng |

```xml
<dependency>
    <groupId>com.googlecode.rapid-framework</groupId>
    <artifactId>rapid-core</artifactId>
    <version>7.0.2</version>
</dependency>
```

## Install

```bash
git clone https://github.com/xiaohada/rapid-core-7.0.2.git
cd rapid-core-7.0.2
mvn clean install
```

Then depend on the local Maven artifact (or copy `target/rapid-core-7.0.2.jar`). The build also attaches `-sources` and `-javadoc` jars.

## Spring Boot wiring

On Boot 4, `Dialect` + `RapidQueries` are auto-configured when a `NamedParameterJdbcTemplate` bean exists. Override by defining your own `@Bean`.

```yaml
# optional — pin a versioned dialect; blank = auto-detect from DataSource metadata
rapid.jdbc.dialect: mysql8   # also: oceanbase | oceanbase_oracle | kingbase | gaussdb | opengauss | gaussdb_mysql | ...
```

Plain Spring: `@Import(cn.org.rapid_framework.spring.RapidCoreConfiguration.class)`

```java
RapidQueries.of(namedJdbc, DialectResolver.fromName("kingbase"));
EntityDao.of(namedJdbc, User.class, new OceanBaseMySQLDialect());
```

### Dialect matrix (pagination)

| Dialect | Pagination | Quotes |
|---|---|---|
| `mysql57` / MariaDB | `LIMIT offset,count` | `` ` `` |
| `mysql8` (default) | `LIMIT count OFFSET offset` | `` ` `` |
| `oceanbase` (MySQL mode) | `LIMIT count OFFSET offset` | `` ` `` |
| `oceanbase_oracle` | `OFFSET/FETCH` | `"` |
| `kingbase` (金仓) | `LIMIT/OFFSET` | `"` |
| `gaussdb` / `opengauss` | `LIMIT/OFFSET` | `"` |
| `gaussdb_mysql` | `LIMIT/OFFSET` | `` ` `` |
| `dameng` / `dm` (达梦) | `LIMIT/OFFSET` | `"` |
| PostgreSQL / H2 / HSQLDB 2 | `LIMIT count OFFSET offset` | `"` |
| Oracle 11g | ROWNUM wrap | `"` |
| Oracle 12c+ | `OFFSET/FETCH` | `"` |
| SQL Server 2012+ | `OFFSET/FETCH` | `[]` |
| SQL Server 2005/2008 | `ROW_NUMBER()` | `[]` |
| SQL Server legacy / Sybase | `TOP n` (no offset) | `[]` / `"` |
| DB2 11+ / Derby | `OFFSET/FETCH` | `"` |
| DB2 classic / HSQLDB 1.x | rownumber / SELECT LIMIT | `"` |

Same product, different versions/modes are **not** interchangeable (MySQL 5.7 vs 8; OceanBase MySQL vs Oracle mode). Auto-detect uses JDBC product name, major version, and URL hints.

**Known limits:** Derby/Sybase emit `REGEXP_LIKE` and need a host UDF if the engine has no native regex; legacy SQL Server/Sybase `TOP` cannot page with offset; insert/update SQL is host-owned (no CRUD generator in the jar).

## Quick start

### RapidQueries (recommended named-SQL facade)

```java
@Autowired RapidQueries queries;

String template = """
    SELECT id, code, name FROM wms_item WHERE del_flag = 0
    /~ AND warehouse_id = {S_warehouseId} ~/
    /~ AND name LIKE {LK_name} ~/
    /~ AND id IN ({IN_ids}) ~/
    ORDER BY [sortColumns]
    """;

Map<String, Object> filters = SqlBuildUtils.filtersOf(
        "S_warehouseId", 3,
        "LK_name", "bolt",
        "IN_ids", List.of(101, 102, 103),
        "sortColumns", "code asc",
        "start", 0,
        "limit", 20);

List<Map<String, Object>> rows = queries.queryForList(template, filters);
RapidQueries.PageResult page = queries.page(template, filters); // total + LIMIT
int total = queries.count(template, filters);
```

Low-level builder (same engine):

```java
RapidXsqlBuilder.FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
namedJdbc.queryForList(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
```

- `/~ ... ~/` blocks are included only when all referenced `{param}` values are non-empty.
- `{param}` becomes `:param` in the bind map. Optional conditions must stay inside `/~ ... ~/`; a missing parameter outside a block throws `XsqlException`.
- `[sortColumns]` is replaced after sanitization; default is `id desc`.
- `RapidXsqlBuilder.wrapCount(template)` removes ORDER BY / LIMIT and wraps the fragment in `SELECT COUNT(*) FROM (...) __cnt`.

### EntityDao (typed query + soft-delete)

```java
EntityDao<AgvUnit> units = EntityDao.of(namedJdbc, AgvUnit.class);
EntityDao.Page<AgvUnit> page = units.page(Map.of("LK_unitSn", "CTU", "limit", 20));
units.softDeleteById(1L); // SET del_flag = 2
```

`EntitySql` builds query/page/soft-delete SQL only (CRUD insert/update generators were removed — keep writes in the host app).

- Soft-delete uses **numeric** `0` (active) / `2` (deleted) on `del_flag` / `deleted` / `is_deleted`.
- EntitySql emits identifiers **unquoted** (validated safe names) so queries fold consistently with typical unquoted DDL on every dialect; keep `@Column(name=...)` free of reserved words, or quote in your own SQL via the RapidQueries template.
- `REGEXP_` filters emit dialect-native predicates (`REGEXP`, `~`, `REGEXP_LIKE`, `REGEXP_MATCHES`).
- Table aliases must be safe identifiers (e.g. `t`); unsafe aliases throw.

Supported JPA annotations for metadata: `@Table`, `@Entity`, `@Id`, `@GeneratedValue`, `@Column`, `@Transient`, `@Version`, `@Lob`, `@Enumerated`, `@JoinColumn` (scalar FK column only).

### Template registry engine (`JdbcTemplate`, `?` binders)

```java
XSqlTemplate tpl = XSqlTemplate.of("wms_item", "Item")
        .select("t.id, t.code, t.name")
        .from("wms_item t WHERE t.del_flag = 0 /~ AND t.name LIKE {LK_name} ~/")
        .baseMinimal("t.id", "t.create_time")
        .sort("id", "t.id")
        .sort("code", "t.code")
        .filters("LK_name")
        .orderBy("t.id DESC")
        .build();

XSqlBuilder.Result r = XSqlBuilder.page(tpl, Map.of("LK_name", "bolt", "start", 0, "limit", 20));
List<Map<String, Object>> rows = jdbc.queryForList(r.sql(), r.args().toArray())
        .stream().map(XSqlBatchLinker::toCamelKeys).toList();
```

Unregistered filter keys, sort fields and links are ignored or rejected. `limit` is capped at 500; batch link parent keys are capped at `XSqlBuilder.maxLinkIds()` (500).

## Filter prefixes

Prefixes are case-insensitive (`in_ids` equals `IN_ids`).

| Prefix | Meaning |
|---|---|
| `S_` | equality |
| `LK_` / `LIKE_` | `%value%` with `%`, `_`, `\` escaped |
| `LLK_` / `RLK_` | `%value` / `value%` |
| `IN_` / `NOTIN_` | collection, default limit 10000 items |
| `BETWEEN_` | range, expanded to `_start` / `_end` |
| `GT_` / `GTE_` / `LT_` / `LTE_` / `NE_` | comparison |
| `NULL_` / `NOTNULL_` | explicit null check (`1/true/yes/on`) |
| `REGEXP_` | dialect-native regex (`REGEXP` / `~` / `REGEXP_LIKE` / `REGEXP_MATCHES`; not for untrusted input) |

Control keys: `start`, `limit`, `sortColumns` / `sort_columns`, `orderName`, `order`, `link_*`.

## Security

| Area | Measure |
|---|---|
| Value injection | All `{param}` become `:param` or `?`; missing required parameters fail fast |
| Sort injection | `sanitizeSort` and whitelist resolvers accept only valid column expressions |
| Identifier injection | Table, column and alias names validated before entering SQL |
| Wildcard injection | `LK_` family escapes `%`, `_` and `\` |
| Resource limits | `IN` 10000 items, `limit` 500, batch links 500 parents, configurable LOB caps |
| Soft delete | `EntitySql.page` includes numeric `del_flag = 0`; soft-delete sets `= 2` |
| Legacy surface | `HttpInclude`, `JdbcSessionStore`, `DataSourceTemplateLoader`, Velocity pipeline, cache AOP and MyBatis plugin removed |

## Build

```bash
mvn clean install
```

Produces `rapid-core-7.0.2.jar`, `-sources.jar`, and `-javadoc.jar`.

See [PRODUCTION_GUIDE.md](docs/PRODUCTION_GUIDE.md) for the full API guide.

## License

Apache License 2.0. See [LICENSE](LICENSE).
