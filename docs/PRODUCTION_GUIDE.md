# rapid-core 7.0.2 使用指南

| 项 | 值 |
|---|---|
| Maven 坐标 | `com.googlecode.rapid-framework:rapid-core:7.0.2` |
| 运行要求 | JDK 21，Spring Boot 4，Hibernate 7，Jakarta EE |
| 源码规模 | 79 个主源码 + 3 个离线测试，编译输出 93 个 class（major version 65） |
| 适用范围 | ERPAGV、WMSAGV、MESAGV、RCSAGV 等 Spring Boot 4 / JDK 21 工程 |

本库定位为 Xsql 动态 SQL 与 JDBC 工具集。业务 DAO、事务边界与鉴权仍由使用方实现。历史遗留的 Web / Session / 模板 / 缓存 AOP 组件已从源码与产物中彻底移除，见第 9 节。

---

## 1. 引入依赖

```xml
<dependency>
    <groupId>com.googlecode.rapid-framework</groupId>
    <artifactId>rapid-core</artifactId>
    <version>7.0.2</version>
</dependency>
```

Spring、Hibernate、Servlet、Freemarker、MyBatis 等依赖在 `pom.xml` 中均为 `provided` 作用域，由宿主工程提供，不会随本库传递。

本地构建并安装（离线单测；不含联库 IT / 不含数据库口令）：

```bash
cd D:\workspace2026\rapid-core-7.0.2
mvn clean install
# 产物：target/rapid-core-7.0.2.jar  +  sources
# 生产请只用指南中的安全核心包（xsql / jdbc.entity / jdbc.lob / dialect / sqlgenerator / page）
```

---

## 2. 包职责

| 包 | 职责 | 生产使用 |
|---|---|---|
| `cn.org.rapid_framework.xsql` | 动态 SQL 引擎 | 是 |
| `cn.org.rapid_framework.jdbc.lob` | BLOB/CLOB/JSON 绑定与结果集规范化 | 是 |
| `cn.org.rapid_framework.jdbc.dialect` | 分页方言 | 是 |
| `cn.org.rapid_framework.jdbc.sqlgenerator` | 实体到 CRUD SQL 的生成 | 是；字段/属性双通道 JPA |
| `cn.org.rapid_framework.jdbc.entity` | `EntitySql` 门面：CRUD + 条件分页，少写 SQL | 是 |
| `cn.org.rapid_framework.page`、`cn.org.rapid_framework.util.page` | 分页模型与分页器 | 是 |
| `cn.org.rapid_framework.beanutils`、`cn.org.rapid_framework.lang`、`cn.org.rapid_framework.util` | Bean 拷贝、枚举与通用工具 | 按需 |

### 2.1 JPA 注解覆盖（`MetadataCreateUtils` / `EntitySql`）

| 注解 | 支持 | 说明 |
|---|---|---|
| `@Table` `@Entity` | 是 | 表名；缺省则类名蛇形 |
| `@Id` `@GeneratedValue` | 是 | 字段或 getter；IDENTITY/AUTO 等不进 INSERT |
| `@Column` | 是 | name / insertable / updatable / unique |
| `@Transient` | 是 | 字段或 getter |
| `@Version` | 是 | 标记 version 列 |
| `@Lob` / `byte[]` | 是 | BLOB/CLOB 元数据 |
| `@Enumerated` | 是 | STRING/ORDINAL；`toParamMap` 按策略转换 |
| `@JoinColumn` | 部分 | 仅标量 FK 列名；**不**展开关联实体 |
| `@OneToMany`/`@ManyToOne` 等 | 否 | 用 `XSqlTemplate` JOIN/BATCH，避免 N+1 |
| `@Embedded` / 继承策略 | 否 | 超出 JDBC SQL 生成范围 |

少写 SQL 示例：

```java
EntitySql es = EntitySql.of(AgvUnit.class);
namedJdbc.update(es.insert(), es.toParamMap(unit));
/* 选择性 INSERT：跳过 null/空白字段，保留库表 DEFAULT / 可空列 */
EntitySql.SqlParams ins = es.insertSelective(unit);
namedJdbc.update(ins.sql(), ins.params());
EntitySql.SqlParams upd = es.updateSelective(unit); // 仅非空非主键列
namedJdbc.update(upd.sql(), upd.params());
var page = es.page(Map.of("LK_unitSn", "CTU", "limit", 20)); // 自动 SELECT/WHERE/COUNT
var fr = es.namedQuery(Map.of("S_status", "DONE", "sortColumns", "id desc"));
/* 单主键也统一命名参数：SELECT/DELETE ... WHERE id = :id；softDeleteByPk 同理 */
```

英文版指南：[PRODUCTION_GUIDE.en.md](PRODUCTION_GUIDE.en.md)。

Dao 分页 COUNT 可用：

```java
String countTpl = RapidXsqlBuilder.wrapCount(dataTpl); // 去掉 ORDER BY / LIMIT 后包一层 COUNT
Map<String, Object> f = SqlBuildUtils.filtersOf("S_status", status, "LK_name", name);
```

---

## 3. RapidXsqlBuilder（命名参数）

类定义：`public final class cn.org.rapid_framework.xsql.RapidXsqlBuilder`，无实例状态，可复用同一实例。

### 3.1 模板语法

| 语法 | 含义 |
|---|---|
| `/~ ... ~/` | 条件块。块内所有具名参数均非空时拼入，否则整块丢弃 |
| `{param}` | 转为命名参数 `:param`，值进入绑定参数表 |
| `[sortColumns]` | 排序占位符，由消毒后的排序串替换；为空时取 `id desc` |
| 前缀 `S_` | 等值 |
| 前缀 `LK_`、`LIKE_` | `LIKE '%值%'`，值内 `%`、`_`、`\` 自动转义 |
| 前缀 `LLK_`、`RLK_` | 左匹配、右匹配 |
| 前缀 `IN_`、`NOTIN_` | 接收 List 或逗号分隔串，默认上限 10000 项，可配置 |
| 前缀 `BETWEEN_` | 接收 `a,b`，展开为 `_start` 与 `_end` 两个参数 |
| 前缀 `GT_`、`GTE_`、`LT_`、`LTE_`、`NE_` | 比较运算 |
| 前缀 `NULL_`、`NOTNULL_` | 空值判断，无绑定参数 |
| 前缀 `REGEXP_` | 正则匹配。不对终端输入开放，存在数据库正则回溯风险 |

前缀大小写不敏感，`in_ids` 与 `IN_ids` 等价。

### 3.2 生成 SQL

```java
/**
 * 生成可执行 SQL 与绑定参数。
 *
 * @param template Xsql 模板，null 或空白时返回空结果
 * @param filters  过滤条件，可为 null
 * @return FilterResult，其中 xsql 为 SQL 文本，acceptedFilters 为绑定参数表
 */
public FilterResult generate(String template, Map<String, ?> filters)

public record FilterResult(String xsql, Map<String, Object> acceptedFilters) {}
```

示例：

```java
import cn.org.rapid_framework.xsql.RapidXsqlBuilder;
import cn.org.rapid_framework.xsql.RapidXsqlBuilder.FilterResult;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

String template = """
    SELECT id, code, name FROM wms_item WHERE del_flag = '0'
    /~ AND warehouse_id = {S_warehouseId} ~/
    /~ AND name LIKE {LK_name} ~/
    /~ AND id IN ({IN_ids}) ~/
    ORDER BY [sortColumns]
    """;

Map<String, Object> filters = new HashMap<>();
filters.put("LK_name", "螺丝");
filters.put("IN_ids", List.of(101, 102, 103));
filters.put("sortColumns", "code asc");

FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
List<Map<String, Object>> rows = namedJdbc.queryForList(
        fr.xsql(), new MapSqlParameterSource(fr.acceptedFilters()));
```

`IN ({IN_ids})` 中的参数必须写成花括号形式。引擎只替换 `{param}`，直接写 `:IN_ids` 不会生成绑定参数。

可选条件必须写在 `/~ ... ~/` 内；块外的 `{param}` 为空时会立即抛 `XsqlException`，避免生成缺少绑定值的悬空 `:param`。`wrapCount` 仅剔除 ORDER BY / LIMIT 及其专用块，完整保留其余条件块和 `{param}` 占位符。

`BETWEEN_` 的模板写法：

```java
filters.put("BETWEEN_createTime", "2026-01-01 00:00:00,2026-12-31 23:59:59");
// 模板：/~ AND create_time BETWEEN {BETWEEN_createTime_start} AND {BETWEEN_createTime_end} ~/
```

### 3.3 辅助方法

```java
/** 对 %, _, \ 加反斜杠转义，用于 MySQL LIKE。 */
public static String escapeLike(String s)

/**
 * 排序串消毒。只允许 col、alias.col、col asc|desc 的逗号分隔形式，
 * 丢弃 SQL 关键字与注入片段。属于格式校验，不是业务列白名单。
 */
public static String sanitizeSort(String sortColumns)

/** 返回 prepareFilters 展开后的条件快照，用于排查参数归一化问题。 */
public static Map<String, Object> peekPrepared(Map<String, ?> filters)

/** 将单值、数组或逗号分隔串归一化为 List。 */
public static List<Object> asList(Object v)
```

---

## 4. SqlBuildUtils

类定义：`public final class cn.org.rapid_framework.xsql.SqlBuildUtils`。

```java
/** IN/NOTIN 项默认上限。 */
public static final int MAX_IN_ITEMS = 10000;

/**
 * 返回当前生效的 IN/NOTIN 项上限。读取系统属性 rapid.xsql.maxInItems；
 * 未设置时取 MAX_IN_ITEMS；设为 0 或负数表示不限制。
 *
 * @return 项数上限，非正数表示无限制
 */
public static int maxInItems()

/**
 * 条件归一化。由 RapidXsqlBuilder.generate 内部调用，一般无需显式调用。
 * 前缀统一为大写；BETWEEN_x 展开为 _start/_end；IN_/NOTIN_ 转为 List 并按 maxInItems() 截断。
 */
public static Map<String, Object> prepareFilters(Map<String, ?> filters)

/**
 * 按实体字段生成列白名单排序。字段名为实体属性名，无法解析的字段被丢弃。
 *
 * @param orderName  逗号分隔的排序串，如 "code,name desc"
 * @param entityClass 实体类，用于读取 JPA 列映射
 * @param alias       表别名，如 "t"；传 null 时不加限定
 * @return 形如 "t.code, t.name desc" 的排序串；无有效字段时返回空串
 */
public static String sanitizeSortColumns(String orderName, Class<?> entityClass, String alias)

/** 读取实体的表名与字段到列的映射，带缓存。 */
public static String tableName(Class<?> entityClass)
public static Map<String, String> fieldColumns(Class<?> entityClass)
public static void clearMetaCache()

/** 生成命名参数形式（:param）或问号形式（?）的条件块，标识符来自实体注解。 */
public static String buildNamedQueryConditions(Class<?> entityClass, String alias, Map<String, ?> query)
public static Cond buildQueryConditions(Class<?> entityClass, String alias, Map<String, ?> query)

/** 多列模糊/等值条件，供动态表使用。 */
public static String orLike(String alias, String filterKey, String... columns)
public static String orEq(String alias, String filterKey, String... columns)

public record Cond(String sql, List<Object> args) {}
```

列表接口的排序应先用 `sanitizeSortColumns` 生成列白名单串，再交给 `RapidXsqlBuilder`：

```java
String sort = SqlBuildUtils.sanitizeSortColumns(
        String.valueOf(filters.getOrDefault("sortColumns", "id desc")), WmsItem.class, "t");
filters.put("sortColumns", sort.isEmpty() ? "t.id desc" : sort);

FilterResult fr = new RapidXsqlBuilder().generate(template, filters);
```

---

## 5. 模板注册表（XSqlTemplate / XSqlBuilder / XSqlBatchLinker）

适用于条件与关联在代码中集中声明的场景。该引擎使用 `?` 占位符，与第 3 节的命名参数引擎相互独立。

### 5.1 声明模板

`XSqlTemplate.Builder` 提供以下方法：

```java
XSqlTemplate.of(String key, String title)
    .select(String sql)          // SELECT 列
    .from(String sql)            // FROM 及 JOIN，可含 {LINK_JOINS}
    .orderBy(String sql)         // 默认排序
    .base(idExpr, createTimeExpr, updateTimeExpr, createByExpr, updateByExpr)
    .baseMinimal(String idExpr, String createTimeExpr)
    .sort(String name, String columnExpr)          // 排序白名单，带表别名
    .filters(String... names)                      // 条件键白名单
    .linkJoin(name, linkTable, joinSql, columns)   // 一对一关联
    .linkBatch(name, linkTable, batchSql, ownerKey, childKey, resultKey) // 一对多关联
    .build();
```

未在 `filters` 中声明的条件键被忽略，不会进入 SQL。未注册的 `link_` 参数抛出 `XsqlException`。

### 5.2 查询与批量关联

```java
public record Result(String sql, String countSql, List<Object> args, List<Object> countArgs,
                     int start, int limit, Set<String> links) {}

public static Result page(XSqlTemplate tpl, Map<String, Object> filters)
public static Result list(XSqlTemplate tpl, Map<String, Object> filters)
```

分页参数从 filters 中读取并在引擎内截断：`start` 小于 0 取 0，`limit` 默认 20、上限 500。

```java
XSqlBuilder.Result r = XSqlBuilder.page(tpl, filters);
List<Map<String, Object>> rows = jdbc.queryForList(r.sql(), r.args().toArray())
        .stream().map(XSqlBatchLinker::toCamelKeys)
        .collect(Collectors.toCollection(ArrayList::new));

XSqlBatchLinker.attach(tpl, r.links(), rows,
        (sql, args) -> jdbc.queryForList(sql, args.toArray()).stream()
                .map(XSqlBatchLinker::toCamelKeys).toList());
```

`linkBatch` 以一次 `IN` 查询取回全部子记录并按 `childKey` 分组挂载，父键数量上限由 `XSqlBuilder.maxLinkIds()` 返回，当前为 500。`select`、`from`、`joinSql`、`batchSql` 只接受代码内常量，不得透传终端输入。

---

## 6. 大字段与 JSON

`cn.org.rapid_framework.jdbc.lob` 提供 JDBC 流式绑定，无需配置 LobHandler。

```java
import cn.org.rapid_framework.jdbc.lob.*;

// 写入 BLOB / CLOB
LobBinder.setBlob(ps, 1, bytes);
LobBinder.setClob(ps, 2, longText);
LobBinder.setJson(ps, 3, Map.of("unit", "A-01"));

// 命名参数中的 JSON：显式包装
filters.put("S_ruleJson", JsonTexts.wrap(ruleMap));

// 读取后规范化：展开 Lob、解析 JSON 列、键转 camelCase
List<Map<String, Object>> rows = SqlRows.normalizeAll(jdbc.queryForList(sql, args));
```

`IN_` 集合不会按 JSON 处理。只有 `JsonTexts.JsonValue` 实例，或键名匹配 `*_json` / `*Json` 且值为 Map/List 时才序列化。

`LobBinder.Dialect` 枚举用于控制 JSON 写入的方言，与 `jdbc.dialect.Dialect` 分页方言不是同一类型。

---

## 7. 分页模型

```java
public class Page<T> implements Serializable, Iterable<T>

public Page(int pageNumber, int pageSize, int totalCount)
public Page(int pageNumber, int pageSize, int totalCount, List<T> result)
public Page(PageRequest p, int totalCount)
public Page(PageQuery p, int totalCount)
```

`PageRequest.setPageSize` 将非正值重置为 10，超过 500 的截断为 500。`PageRequest.setSortColumns` 限制长度不超过 200 字符，并调用 `RapidXsqlBuilder.sanitizeSort` 消毒；无有效字段时置为 null。

分页偏移量由 `Page.getFirstResult()` 返回，可直接传给 `XSqlBuilder` 的 `start` 参数。

---

## 8. 分页方言

`cn.org.rapid_framework.jdbc.dialect.Dialect` 为基类，已提供 MySQL、PostgreSQL、Oracle、SQL Server、DB2、Derby、H2、HSQLDB、Sybase 实现。

```java
public boolean supportsLimit()
public boolean supportsLimitOffset()
public String getLimitString(String sql, int offset, int limit)
public String getLimitString(String sql, int offset, String offsetPlaceholder,
                             int limit, String limitPlaceholder)
```

`XSqlBuilder` 直接生成 MySQL 风格 `LIMIT start, limit`。使用其他数据库时，由业务 DAO 调用对应方言改写，不要在通用层自动转换。

---

## 9. 已移除的遗留组件

以下组件已从源码和 jar 中彻底移除，避免 SSRF、反序列化、模板注入等攻击面进入生产依赖：

| 原组件 | 移除原因 | 替代方案 |
|---|---|---|
| `web.httpinclude.HttpInclude` | 服务端请求包含，存在 SSRF 面 | 业务侧受控 HTTP 客户端 |
| `web.session.*`、`JdbcSessionStore` | 会话持久化，存在反序列化风险 | Spring Session + Redis |
| `web.scope.Flash*`、`web.filter.*` | 强制创建 Session，与无状态服务冲突 | Spring Security / Filter |
| `pipeline.*`（含 Velocity） | 遗留模板管道 | 直接使用 Spring MVC / Thymeleaf |
| `cache.*`、`cache.aop.*` | 缺少缓存击穿保护 | Spring Cache + Redis |
| `freemarker.*`、`DataSourceTemplateLoader` | 数据库模板与标识符拼接，模板注入面 | FreeMarker 原生加载器 |
| `mybatis.plugin.OffsetLimitInterceptor` | `Class.forName` 加载方言，与 Spring Boot 4 冲突 | MyBatis-Plus / 分页插件 |
| `mail.*`、`io.Async*`、`beanvalidation.*`、`util.HibernateBeanSerializer*` | 遗留异步 IO / 校验 / 序列化组件 | Jakarta Mail、Spring Async、Hibernate 原生序列化 |

---

## 10. 系统属性

| 属性 | 默认值 | 说明 |
|---|---|---|
| `rapid.lob.maxBlobBytes` | 16777216（16 MiB） | BLOB 写入上限，超出抛 `LobException` |
| `rapid.lob.maxClobChars` | 2000000 | CLOB 字符上限 |
| `rapid.lob.maxJsonChars` | 1000000 | JSON 文本字符上限 |
| `rapid.lob.parseJsonColumns` | true | `SqlRows.normalize` 是否解析 JSON 列 |
| `rapid.xsql.maxInItems` | 10000 | IN/NOTIN 项上限；0 或负数表示不限制 |

---

`BaseDao`、`XsqlListDao`、`SqlGenerator` 等由各业务系统自行维护，不在本库范围内。
