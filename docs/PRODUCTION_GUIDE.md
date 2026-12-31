# rapid-core 7.0.2 Production Guide

| Item | Value |
|---|---|
| Maven coordinates | `com.googlecode.rapid-framework:rapid-core:7.0.2` |
| Runtime | JDK 21, Spring Boot 4, Jakarta EE |
| Scope | Xsql dynamic SQL + JDBC helpers for Spring Boot host apps |

Business DAOs, transactions and auth remain in the host application. Legacy Web / Session / template / cache-AOP components were removed; see section 8.

## 1. Dependency

```xml
<dependency>
    <groupId>com.googlecode.rapid-framework</groupId>
    <artifactId>rapid-core</artifactId>
    <version>7.0.2</version>
</dependency>
```

Spring, Jakarta Persistence and Commons APIs are `provided` by the host.

```bash
mvn clean install
```

## 2. Packages

| Package | Role | Production |
|---|---|---|
| `cn.org.rapid_framework.xsql` | Dynamic SQL engines | Yes |
| `cn.org.rapid_framework.jdbc` | `RapidQueries` named-SQL facade | Yes |
| `cn.org.rapid_framework.jdbc.lob` | BLOB/CLOB/JSON bind + row normalize | Yes |
| `cn.org.rapid_framework.jdbc.dialect` | Versioned pagination + quoting (`DialectResolver`) | Yes |
| `cn.org.rapid_framework.jdbc.sqlgenerator.metadata` | JPA → table/column metadata | Yes |
| `cn.org.rapid_framework.jdbc.entity` | `EntitySql` / `EntityDao` (query + soft-delete) | Yes |
| `cn.org.rapid_framework.spring` | `@Import` + Boot auto-config | Yes |
| `cn.org.rapid_framework.page` / `util.page` | Page models | Yes |
| `beanutils` / `lang` / `util` | Helpers | Optional |

### Spring Boot wiring

- **Boot 4**: `RapidCoreAutoConfiguration` registers `Dialect` + `RapidXsqlBuilder` + `RapidQueries` when a `NamedParameterJdbcTemplate` bean exists.
- **Property**: `rapid.jdbc.dialect=mysql8|oceanbase|oceanbase_oracle|kingbase|gaussdb|opengauss|gaussdb_mysql|...` (blank → JDBC metadata).
- **Plain Spring**: `@Import(RapidCoreConfiguration.class)`.
- **Manual**: `RapidQueries.of(namedJdbc, dialect)`.

### Dialects (same DB, different versions / China domestic)

| Name / auto-detect | Form |
|---|---|
| MySQL major &lt; 8 → `MySQL57Dialect` | `LIMIT offset,count` + backticks |
| MySQL major ≥ 8 → `MySQL8Dialect` (default) | `LIMIT count OFFSET offset` + backticks |
| MariaDB | classic comma-LIMIT + backticks |
| OceanBase (default / MySQL mode) → `OceanBaseMySQLDialect` | MySQL 8-style LIMIT/OFFSET + backticks |
| OceanBase Oracle mode (URL hint) → `OceanBaseOracleDialect` | Oracle 12c OFFSET/FETCH |
| KingbaseES (金仓) → `KingbaseDialect` | PostgreSQL LIMIT/OFFSET |
| GaussDB / openGauss → `GaussDBDialect` / `OpenGaussDialect` | PostgreSQL LIMIT/OFFSET |
| GaussDB for MySQL → `GaussDBMySQLDialect` | MySQL 8-style LIMIT/OFFSET |
| Dameng (达梦) → `DamengDialect` | LIMIT/OFFSET (PG-like) |
| Oracle &lt; 12 / ≥ 12 | ROWNUM vs `OFFSET/FETCH` |
| SQL Server &lt;9 / 9–10 / ≥11 | TOP / ROW_NUMBER / OFFSET-FETCH |
| HSQLDB &lt;2 / ≥2 | SELECT LIMIT inject vs trailing LIMIT/OFFSET |
| DB2 &lt;11 / ≥11 | rownumber wrap vs OFFSET-FETCH |

`RapidQueries` / `EntityDao` / `XSqlBuilder` / `XSqlAutoQuery` all call `Dialect.paginateNamed` or `getLimitString`. EntitySql / SqlBuildUtils emit **unquoted** validated identifiers so names fold with typical unquoted DDL across dialects; reserve-word columns must be avoided or quoted in host RapidQueries templates. `Dialects.setDefault` clears `EntitySql` caches.

**REGEXP_:** `Dialect.regexpMatch` — MySQL family `REGEXP`, PG/金仓/高斯 `~`, Oracle/达梦/DB2/SQL Server `REGEXP_LIKE`, HSQLDB `REGEXP_MATCHES`. Derby/Sybase emit `REGEXP_LIKE` (register a UDF if needed).

**LIKE:** `Dialect.likeMatch` appends `ESCAPE '\'` so `RapidXsqlBuilder.escapeLike` is portable; hand RapidQueries templates should include `ESCAPE '\'` next to `LIKE {LK_…}`.

**Soft-delete:** numeric `0` active / `2` deleted (no quoted strings).

**CRUD generator:** removed. Host apps own INSERT/UPDATE/physical DELETE.

SQL Server 2012+ injects `ORDER BY (SELECT NULL)` when ORDER BY is missing so FETCH is legal.

### RapidQueries

```java
RapidQueries q = RapidQueries.of(namedJdbc); // uses Dialects.getDefault() / Spring bean
q.queryForList(template, filters);
RapidQueries.PageResult page = q.page(template, filters); // dialect pagination + count
```

### EntityDao / EntitySql

Supported JPA metadata: `@Table`, `@Entity`, `@Id`, `@GeneratedValue`, `@Column`, `@Transient`, `@Version`, `@Lob`, `@Enumerated`, `@JoinColumn` (scalar FK name only).  
Not supported: association expansion, `@Embedded`, inheritance — use `XSqlTemplate` JOIN/BATCH instead.

```java
EntityDao<AgvUnit> dao = EntityDao.of(namedJdbc, AgvUnit.class);
EntityDao.Page<AgvUnit> page = dao.page(Map.of("LK_unitSn", "CTU", "limit", 20));
dao.softDeleteById(id); // SET del_flag = 2 WHERE id = :id

EntitySql es = EntitySql.of(AgvUnit.class); // query / page / soft-delete SQL
```

Soft-delete PK predicates use **named** binds. Table aliases must be safe SQL identifiers.

## 3. RapidXsqlBuilder (named parameters)

| Syntax | Meaning |
|---|---|
| `/~ ... ~/` | Conditional block; included only when all `{param}` values are non-empty |
| `{param}` | Becomes `:param` in the bind map |
| `[sortColumns]` | Sanitized ORDER BY fragment; default `id desc` |
| Prefixes | `S_`, `LK_`/`LIKE_`, `LLK_`, `RLK_`, `IN_`/`NOTIN_`, `BETWEEN_`, comparisons, `NULL_`/`NOTNULL_`, `REGEXP_` |

```java
FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
namedJdbc.queryForList(fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
```

Optional conditions must stay inside `/~ ... ~/`. A missing `{param}` outside a block throws `XsqlException`.  
`wrapCount(template)` strips ORDER BY / LIMIT (and their dedicated blocks) then wraps `SELECT COUNT(*) FROM (...) __cnt`.

Helpers: `escapeLike`, `sanitizeSort`, `peekPrepared`, `asList`.

## 4. SqlBuildUtils

- `prepareFilters` — normalize prefixes, expand `BETWEEN_`, cap `IN_` via `rapid.xsql.maxInItems` (default 10000; `<=0` = unlimited)
- `sanitizeSortColumns(order, entityClass, alias)` — entity-column whitelist sort
- `buildNamedQueryConditions` / `buildQueryConditions` — named or `?` condition fragments from entity metadata
- `orLike` / `orEq` — dynamic multi-column filters
- Identifier / alias validation before quoting

Prefer whitelist sort before `RapidXsqlBuilder` for list APIs.

## 5. Template registry (`XSqlTemplate` / `XSqlBuilder` / `XSqlBatchLinker`)

Uses positional `?` binders. Filter keys, sort fields and links must be registered in code; untrusted input must never enter `select` / `from` / `joinSql` / `batchSql`.  
`start` floored at 0; `limit` default 20, max 500; batch parent keys capped by `XSqlBuilder.maxLinkIds()` (500).

## 6. LOB / JSON

```java
LobBinder.setBlob(ps, 1, bytes);
LobBinder.setClob(ps, 2, longText);
LobBinder.setJson(ps, 3, Map.of("unit", "A-01"));
filters.put("S_ruleJson", JsonTexts.wrap(ruleMap));
List<Map<String, Object>> rows = SqlRows.normalizeAll(jdbc.queryForList(sql, args));
```

Caps (system properties): `rapid.lob.maxBlobBytes`, `rapid.lob.maxClobChars`, `rapid.lob.maxJsonChars`, `rapid.lob.parseJsonColumns`.

## 7. Pagination

`PageRequest.setPageSize` resets non-positive sizes to 10 and caps at 500.  
`setSortColumns` rejects length > 200 and runs `RapidXsqlBuilder.sanitizeSort`.

Dialects under `jdbc.dialect` rewrite `LIMIT` for non-MySQL databases; `XSqlBuilder` itself emits MySQL-style `LIMIT start, limit`.

## 8. Removed legacy components

| Removed | Reason | Replacement |
|---|---|---|
| `web.httpinclude.HttpInclude` | SSRF | Controlled HTTP client |
| `web.session.*` / `JdbcSessionStore` | Deserialization | Spring Session |
| Velocity pipeline / Freemarker DB loader | Template injection | MVC / Thymeleaf |
| `cache.aop.*` | No stampede protection | Spring Cache |
| MyBatis `OffsetLimitInterceptor` | Reflective dialect load | MyBatis-Plus / page plugins |

## 9. System properties

| Property | Default | Meaning |
|---|---|---|
| `rapid.lob.maxBlobBytes` | 16777216 | BLOB write cap |
| `rapid.lob.maxClobChars` | 2000000 | CLOB char cap |
| `rapid.lob.maxJsonChars` | 1000000 | JSON char cap |
| `rapid.lob.parseJsonColumns` | true | Parse JSON columns in `SqlRows` |
| `rapid.xsql.maxInItems` | 10000 | IN/NOTIN item cap (`<=0` unlimited) |

---

Host-owned DAOs (`BaseDao`, `XsqlListDao`, …) are outside this library.
