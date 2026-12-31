# rapid-core 7.0.2

[![Java](https://img.shields.io/badge/Java-21+-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.x-green)](https://spring.io/projects/spring-boot)
[![License](https://img.shields.io/badge/License-Apache%202.0-blue.svg)](LICENSE)
[![GitHub stars](https://img.shields.io/github/stars/xiaohada/rapid-core-7.0.2?style=social)](https://github.com/xiaohada/rapid-core-7.0.2)

**Secure Xsql dynamic SQL + JDBC toolkit for JDK 21 / Spring Boot 4 / Jakarta EE.**

面向生产的安全动态 SQL：参数绑定、排序白名单、多库分页方言（含达梦 / 金仓 / OceanBase / GaussDB），5 分钟接入 Boot 4。

⭐ **If this saves you time, star the repo** — it helps others find a safer JDBC/Xsql stack.

| Why | What you get |
|---|---|
| Safer by default | Values as `:param` / `?`; sort & identifiers sanitized; LIKE escaped + `ESCAPE '\'` |
| Boot 4 ready | Auto-config on `NamedParameterJdbcTemplate` + dialect |
| Multi-DB | MySQL 5.7/8, MariaDB, PG, Oracle, SQL Server, DB2, H2… + **Dameng / Kingbase / OceanBase / GaussDB** |
| Two APIs | `RapidQueries` (template) · `EntityDao` (JPA-annotated query/page/soft-delete) |

Full notes: [PRODUCTION_GUIDE.md](docs/PRODUCTION_GUIDE.md)

---

## Requirements

| Item | Value |
|---|---|
| JDK | 21+ |
| Spring | host provides `spring-core`, `spring-beans`, `spring-context`, `spring-jdbc` (Boot 4.x typical) |
| JPA annotations | `jakarta.persistence-api` is **provided** — pure JDBC hosts that use `EntitySql` / `EntityDao` must declare it; Boot/JPA apps usually already have it |
| Other provided | `commons-lang3`, `commons-beanutils:1.9.4`, `jakarta.validation-api`, `slf4j-api` |
| Databases | MySQL 5.7/8, MariaDB, PostgreSQL, Oracle, SQL Server, DB2, H2, HSQLDB, Derby, Sybase; China: OceanBase, KingbaseES, GaussDB/openGauss, Dameng |

## 5-minute quick start

### 1. Install the jar locally

```bash
git clone https://github.com/xiaohada/rapid-core-7.0.2.git
cd rapid-core-7.0.2
mvn clean install -DskipTests
```

Host `pom.xml`:

```xml
<dependency>
    <groupId>com.googlecode.rapid-framework</groupId>
    <artifactId>rapid-core</artifactId>
    <version>7.0.2</version>
</dependency>
<!-- pure JDBC (no spring-boot-starter-data-jpa) still needs: -->
<dependency>
    <groupId>jakarta.persistence</groupId>
    <artifactId>jakarta.persistence-api</artifactId>
</dependency>
```

### 2. Wire Spring Boot 4 (auto-config)

Ensure a `DataSource` / `NamedParameterJdbcTemplate` exists (Boot JDBC starter is enough).

```yaml
# application.yml — optional; blank = detect from DataSource
rapid.jdbc.dialect: mysql8   # mysql57 | postgresql | kingbase | oceanbase | gaussdb | dameng | oracle12c | sqlserver2012 | ...
```

Inject and use:

```java
@Autowired RapidQueries queries;

String tpl = """
    SELECT id, code, name FROM wms_item WHERE del_flag = 0
    /~ AND warehouse_id = {S_warehouseId} ~/
    /~ AND name LIKE {LK_name} ESCAPE '\\' ~/
    /~ AND id IN ({IN_ids}) ~/
    ORDER BY [sortColumns]
    """;

Map<String, Object> filters = SqlBuildUtils.filtersOf(
        "S_warehouseId", 3,
        "LK_name", "bolt",
        "IN_ids", List.of(101, 102),
        "sortColumns", "code asc",
        "start", 0,
        "limit", 20);

List<Map<String, Object>> rows = queries.queryForList(tpl, filters);
RapidQueries.PageResult page = queries.page(tpl, filters); // dialect LIMIT/OFFSET + COUNT
```

Plain Spring (no Boot auto-config):

```java
@Import(cn.org.rapid_framework.spring.RapidCoreConfiguration.class)
```

Or manually:

```java
@Bean
RapidQueries rapidQueries(NamedParameterJdbcTemplate namedJdbc, Dialect dialect) {
    return RapidQueries.of(namedJdbc, dialect);
}
```

### 3. Typed entity query (`EntityDao`)

```java
@Entity
@Table(name = "wms_item")
public class WmsItem {
    @Id
    private Long id;
    @Column(name = "unit_sn")
    private String unitSn;
    @Column(name = "del_flag")
    private Integer delFlag;
    // getters/setters...
}

EntityDao<WmsItem> items = EntityDao.of(namedJdbc, WmsItem.class); // uses Dialects.getDefault()
// or pin dialect:
EntityDao<WmsItem> items = EntityDao.of(namedJdbc, WmsItem.class, DialectResolver.fromName("kingbase"));

EntityDao.Page<WmsItem> page = items.page(Map.of("LK_unitSn", "CTU", "limit", 20));
items.softDeleteById(1L); // SET del_flag = 2 WHERE id = :id
```

EntitySql / EntityDao only cover **query / page / soft-delete**. INSERT / UPDATE / physical DELETE stay in your app.

### 4. Mental model

| You want… | Use |
|---|---|
| Ad-hoc named SQL + filters + page | `RapidQueries` |
| Entity metadata → list/page/soft-delete | `EntityDao` / `EntitySql` |
| `JdbcTemplate` + `?` + whitelist template | `XSqlTemplate` + `XSqlBuilder` |
| Pin / auto DB dialect | `rapid.jdbc.dialect` or `DialectResolver` |

**Xsql rules (named engine):**

- `/~ ... ~/` — include block only when every `{param}` inside is non-empty
- `{param}` → `:param` bind; required params outside a block throw
- `[sortColumns]` — sanitized ORDER BY (default `id desc`)
- Filter prefixes: `S_`, `LK_`/`LIKE_`, `LLK_`, `RLK_`, `IN_`/`NOTIN_`, `BETWEEN_`, `GT_`/`GTE_`/`LT_`/`LTE_`/`NE_`, `NULL_`/`NOTNULL_`, `REGEXP_`
- Control keys: `start`, `limit` (cap 500), `sortColumns`

## Dialects (pagination)

EntitySql emits **unquoted** validated identifiers so names fold with typical unquoted DDL (MySQL + H2/Oracle/PG-style folders). Avoid reserved words in `@Column(name=...)`, or quote yourself inside RapidQueries templates.

| Dialects | Pagination |
|---|---|
| `mysql57` / MariaDB | `LIMIT offset,count` |
| `mysql8` (default), OceanBase MySQL, GaussDB-MySQL | `LIMIT count OFFSET offset` |
| PostgreSQL / H2 / HSQLDB 2 / Kingbase / GaussDB / openGauss / Dameng | `LIMIT/OFFSET` |
| Oracle 11g | ROWNUM wrap |
| Oracle 12c+ / OceanBase Oracle | `OFFSET/FETCH` |
| SQL Server 2012+ / DB2 11+ / Derby | `OFFSET/FETCH` |
| SQL Server 2005/2008 | `ROW_NUMBER()` |
| SQL Server legacy / Sybase | `TOP n` (no offset) |
| DB2 classic / HSQLDB 1.x | rownumber / SELECT LIMIT |

**Known limits**

- Derby / Sybase: `REGEXP_` emits `REGEXP_LIKE` — register a UDF if the engine has none
- Legacy SQL Server / Sybase `TOP`: cannot page with offset
- No CRUD SQL generator — host owns INSERT/UPDATE/physical DELETE
- Soft-delete convention: numeric `0` active / `2` deleted
- Hand-written `LIKE {LK_…}` templates should include `ESCAPE '\'` (EntityDao auto-SQL already does via `Dialect.likeMatch`)

## Template registry (`JdbcTemplate`, `?`)

```java
XSqlTemplate tpl = XSqlTemplate.of("wms_item", "Item")
        .select("t.id, t.code, t.name")
        .from("wms_item t WHERE t.del_flag = 0 /~ AND t.name LIKE {LK_name} ESCAPE '\\' ~/")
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

## Security (short)

| Area | Measure |
|---|---|
| Values | Bound as `:param` / `?`; missing required params fail fast |
| Sort | Sanitized / whitelist only |
| Identifiers | Validated before SQL |
| LIKE | `%` `_` `\` escaped + `ESCAPE '\'` on generated predicates |
| Limits | `IN` 10000, `limit` 500, link parents 500 |

## Build

```bash
mvn clean install -DskipTests
```

Produces `rapid-core-7.0.2.jar` and `-sources.jar`.

## License

Apache License 2.0. See [LICENSE](LICENSE).
