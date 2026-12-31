# rapid-core 7.0.2

[English](README.en.md) | 中文

面向 JDK 21 / Spring Boot 4 / Jakarta EE 的 Xsql 动态 SQL 与 JDBC 工具集。  
所有 SQL **值**一律走参数绑定；表名 / 列名 / 排序标识符走白名单校验。不依赖 MyBatis、Hibernate 运行时、FreeMarker、Velocity。历史高风险遗留组件（SSRF、Session 反序列化、数据库模板加载等）已从源码与 jar 中移除。

## 环境要求

| 项 | 要求 |
|---|---|
| JDK | 21+ |
| Spring Boot | 4.x（宿主提供 `spring-core` / `spring-beans` / `spring-context` / `spring-jdbc`） |
| JPA 注解 | `jakarta.persistence-api`（`@Table` / `@Column` 等） |
| 其他 provided | `commons-lang3`、`commons-beanutils:1.9.4`、`jakarta.validation-api`、`slf4j-api` |
| 数据库 | 默认 MySQL；分页方言覆盖 PostgreSQL / Oracle / SQL Server / DB2 / Derby / H2 / HSQLDB / Sybase |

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
String template = """
    SELECT id, code, name FROM wms_item WHERE del_flag = '0'
    /~ AND warehouse_id = {S_warehouseId} ~/
    /~ AND name LIKE {LK_name} ~/
    /~ AND id IN ({IN_ids}) ~/
    ORDER BY [sortColumns]
    """;

Map<String, Object> filters = SqlBuildUtils.filtersOf(
        "S_warehouseId", 3,
        "LK_name", "螺丝",
        "IN_ids", List.of(101, 102, 103),
        "sortColumns", "code asc");

RapidXsqlBuilder.FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
List<Map<String, Object>> rows = namedJdbc.queryForList(
        fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
```

- `/~ ... ~/`：块内全部 `{param}` 非空才拼入，否则整块丢弃  
- `{param}` → `:param` 进入绑定表；可选条件必须包在 `/~ ... ~/` 内  
- `[sortColumns]`：消毒后替换，默认 `id desc`  
- `RapidXsqlBuilder.wrapCount(template)`：去掉 ORDER BY / LIMIT 后包一层 `COUNT(*)`

### 2. 模板注册表引擎（`JdbcTemplate` + `?`）

适用于条件键、排序字段、关联查询在代码内集中声明的场景。未注册的 filter / sort / link 会被忽略或拒绝。`limit` 上限 500；批量关联父键上限 `XSqlBuilder.maxLinkIds()`（500）。

### 3. 实体门面 `EntitySql`

```java
EntitySql es = EntitySql.of(AgvUnit.class);
namedJdbc.update(es.insertSelective(unit).sql(), es.insertSelective(unit).params());
XSqlAutoQuery.Result page = es.page(Map.of("LK_unitSn", "CTU", "limit", 20));
```

- CRUD（含选择性 INSERT/UPDATE）统一使用 **命名参数**（含单主键 `WHERE id = :id`）  
- 存在 `del_flag` / `deleted` / `is_deleted` 时，`page` / `softDeleteByPk` 自动带软删语义  
- 表别名必须是安全标识符（如 `t`），非法别名直接抛错  

支持的 JPA 注解：`@Table`、`@Entity`、`@Id`、`@GeneratedValue`、`@Column`、`@Transient`、`@Version`、`@Lob`、`@Enumerated`、`@JoinColumn`（仅标量 FK 列名）。

## 过滤前缀

前缀大小写不敏感（`in_ids` ≡ `IN_ids`）。

| 前缀 | 含义 |
|---|---|
| `S_` | 等值 |
| `LK_` / `LIKE_` | `%value%`，自动转义 `%` `_` `\` |
| `LLK_` / `RLK_` | `%value` / `value%` |
| `IN_` / `NOTIN_` | 集合，默认最多 10000 项 |
| `BETWEEN_` | 区间，展开为 `_start` / `_end` |
| `GT_` / `GTE_` / `LT_` / `LTE_` / `NE_` | 比较 |
| `NULL_` / `NOTNULL_` | 空值判断 |
| `REGEXP_` | 正则（勿对不可信输入开放） |

控制键：`start`、`limit`、`sortColumns` / `sort_columns`、`orderName`、`order`、`link_*`。

## 安全要点

| 区域 | 措施 |
|---|---|
| 值注入 | `{param}` 一律绑定；块外缺参快速失败 |
| 排序注入 | `sanitizeSort` + 实体列白名单 |
| 标识符注入 | 表 / 列 / 别名校验后才进入 SQL |
| 通配符注入 | `LK_` 族转义 `%` `_` `\` |
| 资源上限 | IN 10000、limit 500、批量 link 500、LOB 可配置 |
| 软删除 | `EntitySql.page` 数据 SQL 与 COUNT 均带 `del_flag = '0'` |
| 遗留面 | `HttpInclude`、`JdbcSessionStore`、Velocity、缓存 AOP、MyBatis 插件等已移除 |

## 构建

```bash
mvn clean install
```

离线单测，无需数据库。产物：`rapid-core-7.0.2.jar` 与 `rapid-core-7.0.2-sources.jar`。

完整 API 见 [PRODUCTION_GUIDE.md](docs/PRODUCTION_GUIDE.md)（中文）与 [PRODUCTION_GUIDE.en.md](docs/PRODUCTION_GUIDE.en.md)（英文）。

## License

Apache License 2.0. 见 [LICENSE](LICENSE)。
