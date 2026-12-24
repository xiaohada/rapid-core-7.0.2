# rapid-core 7.0.2

[English](README.en.md) | 中文

面向 JDK 21 / Spring Boot 4 / Jakarta EE 的 Xsql 动态 SQL 与 JDBC 工具集。

所有 SQL 值一律走参数绑定，标识符走白名单校验；不依赖 MyBatis、Hibernate、FreeMarker、Velocity 等运行时框架，引入即可使用。高风险历史遗留组件（SSRF、Session 反序列化、数据库模板加载等）已从源码与 jar 中彻底移除。

## 环境要求

| 项 | 要求 |
|---|---|
| JDK | 21+ |
| Spring Boot | 4.x（宿主提供 `spring-core` / `spring-beans` / `spring-context` / `spring-jdbc`） |
| JPA 注解 | `jakarta.persistence-api`（提供 `@Table` / `@Column` 等元数据注解） |
| 其他 provided | `commons-lang3`、`commons-beanutils:1.9.4`、`jakarta.validation-api`、`slf4j-api` |
| 数据库 | MySQL 系默认；分页方言覆盖 MySQL / PostgreSQL / Oracle / SQL Server / DB2 / Derby / H2 / HSQLDB / Sybase |

Maven 坐标：

```xml
<dependency>
    <groupId>com.googlecode.rapid-framework</groupId>
    <artifactId>rapid-core</artifactId>
    <version>7.0.2</version>
</dependency>
```

## 快速开始

### 1. 命名参数引擎（推荐，适配 `NamedParameterJdbcTemplate`）

```java
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder.FilterResult;
import cn.org.rapid_framework.xsql.SqlBuildUtils;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

String template = """
    SELECT id, code, name FROM wms_item WHERE del_flag = '0'
    /~ AND warehouse_id = {S_warehouseId} ~/
    /~ AND name LIKE {LK_name} ~/
    /~ AND id IN ({IN_ids}) ~/
    /~ AND create_time BETWEEN {BETWEEN_createTime_start} AND {BETWEEN_createTime_end} ~/
    ORDER BY [sortColumns]
    """;

Map<String, Object> filters = SqlBuildUtils.filtersOf(
        "S_warehouseId", 3,
        "LK_name", "螺丝",
        "IN_ids", List.of(101, 102, 103),
        "BETWEEN_createTime", "2026-01-01 00:00:00,2026-12-31 23:59:59",
        "sortColumns", "code asc");

FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
List<Map<String, Object>> rows = namedJdbc.queryForList(
        fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
```

生成结果（节选）：

```sql
SELECT id, code, name FROM wms_item WHERE del_flag = '0'
 AND warehouse_id = :S_warehouseId
 AND name LIKE :LK_name
 AND id IN (:IN_ids)
 AND create_time BETWEEN :BETWEEN_createTime_start AND :BETWEEN_createTime_end
ORDER BY code asc
```

绑定参数：`LK_name` 自动转义为 `%螺丝%`，`IN_ids` 展开为集合，`sortColumns` 经消毒后写入。**所有值都是命名参数，不拼接进 SQL 文本。**

分页 COUNT 模板：

```java
String countSql = RapidXsqlBuilder.wrapCount(template);
FilterResult countFr = new RapidXsqlBuilder().generate(countSql, filters);
Integer total = namedJdbc.queryForObject(countFr.xsql(),
        new MapSqlParameterSource(countFr.acceptedFilters()), Integer.class);
```

`wrapCount` 只剔除 ORDER BY / LIMIT 及其专用块，其余 `/~ ... ~/` 条件块与 `{param}` 占位符原样保留。

### 2. 模板注册表引擎（适配 `JdbcTemplate` 的 `?` 占位符）

适用于条件键、排序字段、关联查询均需在代码内集中声明的场景：

```java
XSqlTemplate tpl = XSqlTemplate.of("wms_item", "物料")
        .select("t.id, t.code, t.name")
        .from("wms_item t WHERE t.del_flag = '0' /~ AND t.name LIKE {LK_name} ~/")
        .baseMinimal("t.id", "t.create_time")
        .sort("id", "t.id")
        .sort("code", "t.code")
        .filters("LK_name")
        .orderBy("t.id DESC")
        .build();

XSqlBuilder.Result r = XSqlBuilder.page(tpl, Map.of("LK_name", "螺丝", "start", 0, "limit", 20));
List<Map<String, Object>> rows = jdbc.queryForList(r.sql(), r.args().toArray())
        .stream().map(XSqlBatchLinker::toCamelKeys).toList();
```

- 未注册的过滤键、排序字段、关联名一律忽略或抛 `XsqlException`，不接受终端输入直接决定表名、列名或 JOIN。
- `start` 小于 0 归零，`limit` 默认 20、上限 500。
- 一对多关联用 `linkBatch` + `XSqlBatchLinker.attach` 批量取回，避免 N+1；父键超过 `XSqlBuilder.maxLinkIds()`（500）直接拒绝。

### 3. 实体门面（少写 SQL）

```java
EntitySql es = EntitySql.of(AgvUnit.class);
namedJdbc.update(es.insertSelective(unit).sql(), es.insertSelective(unit).params());
XSqlAutoQuery.Result page = es.page(Map.of("LK_unitSn", "CTU", "limit", 20));
```

JPA 支持 `@Table`、`@Entity`、`@Id`、`@GeneratedValue`、`@Column`、`@Transient`、`@Version`、`@Lob`、`@Enumerated`、`@JoinColumn`（仅标量外键列名）。关联映射、继承策略与 `@Embedded` 不在范围内，请用 `XSqlTemplate` 的 JOIN / BATCH。

## 条件前缀

前缀大小写不敏感（`in_ids` 与 `IN_ids` 等价）。

| 前缀 | 语义 | 备注 |
|---|---|---|
| `S_` | 等值 `=` | |
| `LK_` / `LIKE_` | 模糊 `%值%` | `%`、`_`、`\` 自动转义 |
| `LLK_` / `RLK_` | 左匹配 `%值` / 右匹配 `值%` | 同上 |
| `IN_` / `NOTIN_` | 集合 `IN` / `NOT IN` | 支持 List、数组、逗号串，默认上限 10000 项 |
| `BETWEEN_` | 区间 | 展开为 `_start` / `_end` 两个参数 |
| `GT_` / `GTE_` / `LT_` / `LTE_` / `NE_` | `>` `>=` `<` `<=` `<>` | |
| `NULL_` / `NOTNULL_` | `IS NULL` / `IS NOT NULL` | 需显式传真值 `1/true/yes/on` |
| `REGEXP_` | 正则匹配 | 不对终端输入开放，存在回溯风险 |

控制键：`start`、`limit`、`sortColumns` / `sort_columns`、`orderName`、`order`、`link_*`。

## 安全设计

| 风险面 | 防护 |
|---|---|
| SQL 注入（值） | 所有 `{param}` 转为 `:param` 绑定参数，或 `?` 占位符；块外空参数立即抛 `XsqlException`，不留悬空占位 |
| SQL 注入（排序） | `sanitizeSort` 仅允许 `col` / `alias.col` + `asc|desc`，拒绝关键字与注释片段；`XSqlBuilder` 与 `sanitizeSortColumns` 使用字段白名单 |
| SQL 注入（标识符） | 表名、列名、别名统一正则校验，非法标识符抛 `XsqlException`；`IN` 参数只展开 `?` / `:param`，不拼接元素文本 |
| 通配符合并 | `LK_` 系列对 `%`、`_`、`\` 做反斜杠转义，防止通配符注入 |
| 资源耗尽 | `IN` 默认 10000 项上限、`limit` 上限 500、BATCH 关联父键上限 500、BLOB/CLOB/JSON 上限可配置 |
| 逻辑删除绕过 | `EntitySql.page` 直接把 `del_flag = '0'` 编入 FROM/WHERE，COUNT 与数据查询一致 |
| 遗留攻击面 | 移除 `HttpInclude`（SSRF）、`JdbcSessionStore`（反序列化）、`DataSourceTemplateLoader`（模板注入）、Velocity 管道、缓存 AOP、MyBatis 插件等 |

`rapid.xsql.maxInItems` 设为 `0` 或负数表示不限制（不推荐对外部输入关闭）。

## 大字段与 JSON

```java
LobBinder.setBlob(ps, 1, bytes);
LobBinder.setClob(ps, 2, longText);
LobBinder.setJson(ps, 3, Map.of("unit", "A-01"));
filters.put("S_ruleJson", JsonTexts.wrap(ruleMap));

List<Map<String, Object>> rows = SqlRows.normalizeAll(jdbc.queryForList(sql, args));
```

`SqlRows.normalizeAll` 解包 Blob/Clob、解析 `*_json` / `*Json` 列并将键转为 camelCase。

## 分页与方言

`page.Page` / `page.PageRequest` 提供页码、页大小、排序消毒与偏移量计算；`jdbc.dialect.Dialect` 提供 9 种数据库的分页改写。默认生成的 SQL 为 MySQL `LIMIT start, limit`，非 MySQL 数据库由调用方选用对应方言改写。

## 构建与测试

```bash
mvn clean install
```

离线单元测试 20 个，覆盖条件块、LIKE 转义、排序注入防护、标识符白名单、COUNT 剥离、软删除过滤、NULL_ 开关、模板白名单与 `IN` 上限，无需数据库。产物包含 `rapid-core-7.0.2.jar` 与 `rapid-core-7.0.2-sources.jar`。

详细 API 与包边界见 [docs/PRODUCTION_GUIDE.md](docs/PRODUCTION_GUIDE.md)。

## 系统属性

| 属性 | 默认值 | 说明 |
|---|---|---|
| `rapid.lob.maxBlobBytes` | 16777216（16 MiB） | BLOB 写入上限 |
| `rapid.lob.maxClobChars` | 2000000 | CLOB 字符上限 |
| `rapid.lob.maxJsonChars` | 1000000 | JSON 文本字符上限 |
| `rapid.lob.parseJsonColumns` | true | 是否解析 JSON 列 |
| `rapid.xsql.maxInItems` | 10000 | IN/NOTIN 项上限；0 或负数表示不限制 |

## 来源与许可

基于 rapid-framework 7.0.2 的 Xsql/JDBC 核心重构与安全加固版本，仅保留生产核心包，按 Apache License 2.0 分发（见 [LICENSE](LICENSE)）。业务 DAO、事务边界与鉴权由使用方实现。
