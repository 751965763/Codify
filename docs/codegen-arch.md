# ShellForge「代码生成」功能 — 架构设计 + 任务分解

> 文档类型：架构设计（Architecture Design）
> 作者：高见远（软件架构师）
> 语言：简体中文
> 关联文档：`docs/codegen-prd.md`（PRD）、`src/main/java/io/github/kevin/shellforge/startup/DataInitializer.java`（权限/菜单权威来源）

---

## 一、实现方案 + 框架选型

### 1.1 核心难点

1. **风格零偏差对齐**：生成物必须可直接编译并复用现有基类 `AbstractCrudService<E,D,C,U>`、`R<T>`、`BusinessException`、`HasAudit`、MapStruct、Sa-Token（`@SaCheckPermission`）、`@OperationLog`，不引入任何新范式。
2. **双模板引擎共存且互不干扰**：后端 Java 用 **Thymeleaf**，前端 Vue/SQL 用 **Freemarker**，二者都要以「纯文本」方式渲染**源码**而非 UI 页面；同时必须关掉 Spring MVC 的视图解析器，避免与应用现有 `templates/` 目录或其它视图冲突。
3. **沙箱可测（解耦）**：验收环境无 MySQL，不能跑集成测试；渲染核心必须只依赖内存 `TableMeta`/`ColumnMeta`，QA/单测可构造对象直接验证渲染输出。
4. **命名推导自洽**：表名 → 实体/变量/权限码/菜单/路由/前端组件 的推导规则需拍板并完全一致。

### 1.2 框架与库选型（均沿用既定栈）

| 关注点 | 选型 | 理由 |
|---|---|---|
| 后端骨架 | Spring Boot 4.1.0 + Java 26（既定） | 沿用项目栈 |
| 后端 Java 模板 | `spring-boot-starter-thymeleaf` + `SpringTemplateEngine`（**TemplateMode.TEXT**） | 纯文本渲染 Java 源码；TEXT 模式关闭 HTML 转义，避免 `<`/`>`/`&` 被转义破坏代码 |
| 前端 Vue / SQL 模板 | `spring-boot-starter-freemarker` + `freemarker.template.Configuration` | Freemarker 对 `.vue`/`.sql` 文本渲染成熟，语法对前端友好 |
| 元数据读取 | `JdbcTemplate` 直查 `information_schema` | 不引入 MP AutoGenerator，自管查询，排除系统/关联表 |
| 持久化 / 分页 | MyBatis-Plus 3.5.17 + `Page`/`IPage`（既定） | 对齐生成物风格 |
| DTO 映射 | MapStruct 1.5.5.Final + lombok-mapstruct-binding 0.2.0（既定） | 与 `UserConvertMapper` 完全一致 |
| 鉴权 / 日志 | Sa-Token `@SaCheckPermission` + 自定义 `@OperationLog`（既定） | 对齐 `UserController` |

### 1.3 架构模式

采用**分层 + 模板方法 + 关注点分离**：

- `MetadataService`（依赖 DB）只负责把 `information_schema` 行转成内存 `TableMeta`；
- `CodeGenerator`（**不依赖 DB**）只负责模板渲染 + 写盘；
- `CodeGenController` 编排两者，提供 3 个 REST 端点。
- 两个模板引擎 Bean 由 `CodegenTemplateConfig` 自管，**禁用** Spring Boot 自动视图解析器（`spring.thymeleaf.enabled=false` / `spring.freemarker.enabled=false`），杜绝与 Web 视图冲突。

### 1.4 Thymeleaf TEXT 模式关键说明

后端 Java 模板后缀用 `.html`，但引擎以 `TemplateMode.TEXT` 处理。**必须**：

- `SpringTemplateEngine` 注入自定义 `ClassLoaderTemplateResolver`，`setTemplateMode(TemplateMode.TEXT)`、`setPrefix("templates/codegen/")`、`setSuffix(".html")`、`setCharacterEncoding("UTF-8")`。
- TEXT 模式下 Thymeleaf **不会对 `<`、`>`、`&`、`"` 做 HTML 实体转义**，因此生成的 Java 泛型（`List<String>`）、比较、注解字面量均原样输出——这是选用 TEXT 而非 HTML 模式的根本原因。
- 不使用 `th:fragment`/`th:replace` 等 UI 语义，仅用 `th:each`、`th:if`、`[[${...}]]` 行内表达式做循环/条件/取值。

---

## 二、文件清单（按后端 / 前端 / 模板 / 配置分组）

### 后端（新增包 `io.github.kevin.shellforge.codegen`）

```
src/main/java/io/github/kevin/shellforge/codegen/
├── controller/CodeGenController.java          # REST: /api/codegen/tables, /tables/{t}/columns, /generate
├── service/MetadataService.java               # 读 information_schema → TableMeta
├── service/CodeGenerator.java                 # 渲染核心(纯内存输入) + 写盘
├── model/TableMeta.java                       # 内存表元数据
├── model/ColumnMeta.java                      # 内存字段元数据
├── model/GenerateOptions.java                 # 生成选项(模块名/菜单名/范围/覆盖...)
├── model/GeneratedFile.java                   # 单文件产物(相对路径+类型+内容)
├── config/CodegenTemplateConfig.java          # Thymeleaf(TEXT)+Freemarker 引擎 Bean
├── dictionary/TypeMapping.java                # DB类型→Java类型映射 + 可配置项
└── exception/CodegenException.java            # 生成期异常(复合主键/无主键/写盘失败)
```

### 生成物落盘位置（由 CodeGenerator 按 module 写）

```
src/main/java/io/github/kevin/shellforge/generated/{pkgSegment}/   # 后端 Java(按模块分包)
frontend/apps/web-naive/src/views/generated/{kebabName}/           # 前端 Vue
src/main/resources/db/generated/                                   # 权限 SQL(避开 Flyway V* 命名)
```

### 前端（手写「代码生成」页，非模板生成）

```
frontend/apps/web-naive/src/views/system/code-gen/index.vue        # 代码生成页(左表/右字段+选项/底部结果)
```

### 模板文件（`src/main/resources/templates/codegen/`）

```
templates/codegen/
├── entity.java.html          # Thymeleaf(TEXT) — Entity
├── mapper.java.html          # Thymeleaf — Mapper
├── service.java.html         # Thymeleaf — Service 接口
├── serviceImpl.java.html     # Thymeleaf — ServiceImpl(extends AbstractCrudService)
├── controller.java.html      # Thymeleaf — REST Controller
├── dto.java.html             # Thymeleaf — 列表 DTO
├── createRequest.java.html   # Thymeleaf — 创建请求(校验注解)
├── updateRequest.java.html   # Thymeleaf — 更新请求(全可选)
├── convertMapper.java.html   # Thymeleaf — MapStruct 接口
├── index.vue.ftl             # Freemarker — CRUD 列表页(对齐 role/index.vue)
├── formModal.vue.ftl         # Freemarker — 新增/编辑弹窗(对齐 RoleFormModal.vue)
├── api.ts.ftl                # Freemarker — API + TS 类型定义
└── menu_permission.sql.ftl   # Freemarker — 模块菜单 + 4 条 CRUD 权限 INSERT
```

（后端 9 个 Thymeleaf + 前端 3 个 Freemarker + SQL 1 个 Freemarker，共 13 个模板文件）

### 配置 / 其它改动

```
pom.xml                                         # 新增 thymeleaf / freemarker starter
src/main/resources/application.yml              # spring.thymeleaf.enabled=false; spring.freemarker.enabled=false; shellforge.codegen.output.base-dir
src/main/java/io/github/kevin/shellforge/startup/DataInitializer.java  # 注册「代码生成」菜单节点 + codegen:* 权限码(本功能自身,非生成物)
src/test/java/io/github/kevin/shellforge/codegen/CodeGeneratorTest.java # 纯单测(注入 TableMeta 验证渲染)
```

---

## 三、数据结构

### 3.1 TableMeta / ColumnMeta / 选项 字段表

**TableMeta（内存表元数据）**

| 字段 | 类型 | 说明 |
|---|---|---|
| `tableName` | String | 原始表名（如 `t_order_info`） |
| `tableComment` | String | 表注释（候选菜单名） |
| `columns` | `List<ColumnMeta>` | 字段清单（按序） |
| `primaryKey` | `ColumnMeta` | 主键（复合主键场景抛出异常，见 §十一） |
| `hasAudit` | boolean | 是否同时含 `created_at`+`updated_at`（决定是否 `implements HasAudit`） |
| `packageBase` | String | 固定 `io.github.kevin.shellforge.generated` |
| `pkgSegment` | String | 推导出的模块包段（如 `orderinfo`） |

**ColumnMeta（内存字段元数据）**

| 字段 | 类型 | 说明 |
|---|---|---|
| `columnName` | String | 原始列名（如 `order_no`） |
| `javaName` | String | 推导 Java 字段名（camelCase，如 `orderNo`） |
| `dataType` | String | `information_schema.columns.DATA_TYPE`（如 `varchar`） |
| `columnType` | String | `COLUMN_TYPE`（含长度/精度，如 `varchar(64)`、`tinyint(1)`） |
| `javaType` | String | 由 `TypeMapping` 推导（如 `String`/`Long`/`LocalDateTime`/`Boolean`） |
| `primaryKey` | boolean | 是否主键 |
| `nullable` | boolean | 是否可空（NOT NULL=false） |
| `autoIncrement` | boolean | 是否自增（主键场景） |
| `comment` | String | 字段注释（前端列标题/表单 label） |
| `columnDefault` | String | 默认值（用于生成 `= 1` 等默认值） |
| `auditField` | boolean | 是否为审计字段（`created_at`/`updated_at`） |

**GenerateOptions（生成选项，由前端 POST /generate 传入）**

| 字段 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `moduleName` | String | 见 §五 | 顶层模块名（如「订单管理」） |
| `moduleIcon` | String | `lucide:app-window` | 模块图标 |
| `menuName` | String | 见 §五 | 菜单名（如「订单」） |
| `permissionPrefix` | String | kebabName | 权限码前缀（如 `order-info`） |
| `moduleSort` | int | 50 | 模块排序 |
| `menuSort` | int | 10 | 菜单排序 |
| `genBackend` | boolean | true | 生成后端 Java |
| `genFrontend` | boolean | true | 生成前端 Vue |
| `genSql` | boolean | true | 生成权限 SQL |
| `overwrite` | boolean | false | 覆盖已存在文件（默认跳过并提示，见 §十一 P1-5） |

**GeneratedFile（单文件产物）**

| 字段 | 类型 | 说明 |
|---|---|---|
| `relativePath` | String | 相对项目根的路径（如 `src/main/java/.../OrderInfo.java`） |
| `type` | String | `JAVA` / `VUE` / `TS` / `SQL` |
| `content` | String | 渲染后的完整源码文本 |

### 3.2 生成物类图（mermaid）

```mermaid
classDiagram
    class TableMeta {
        +String tableName
        +String tableComment
        +List~ColumnMeta~ columns
        +ColumnMeta primaryKey
        +boolean hasAudit
        +String pkgSegment
    }
    class ColumnMeta {
        +String columnName
        +String javaName
        +String dataType
        +String columnType
        +String javaType
        +boolean primaryKey
        +boolean nullable
        +boolean autoIncrement
        +String comment
        +boolean auditField
    }
    class GenerateOptions {
        +String moduleName
        +String moduleIcon
        +String menuName
        +String permissionPrefix
        +boolean genBackend
        +boolean genFrontend
        +boolean genSql
        +boolean overwrite
    }
    class GeneratedFile {
        +String relativePath
        +String type
        +String content
    }
    class MetadataService {
        +List~TableMeta~ listTables()
        +TableMeta getTableMeta(String table)
    }
    class CodeGenerator {
        +List~GeneratedFile~ generate(TableMeta, GenerateOptions, Path baseDir)
    }
    class CodeGenController {
        +R~List~TableMeta~~ tables()
        +R~TableMeta~ columns(String table)
        +R~List~GeneratedFile~~ generate(GenerateRequest)
    }
    class CodegenTemplateConfig {
        +SpringTemplateEngine codegenThymeleafEngine()
        +Configuration codegenFreemarkerConfig()
    }
    class TypeMapping {
        +String toJavaType(String dataType, String columnType)
    }
    TableMeta "1" *-- "0..*" ColumnMeta : columns
    MetadataService ..> TableMeta : produces
    CodeGenerator ..> TableMeta : consumes
    CodeGenerator ..> GenerateOptions : consumes
    CodeGenerator ..> GeneratedFile : produces
    CodeGenerator ..> CodegenTemplateConfig : uses engines
    CodeGenController ..> MetadataService
    CodeGenController ..> CodeGenerator
    TypeMapping .. TableMeta : used by
```

---

## 四、程序调用流程（mermaid 时序图）

```mermaid
sequenceDiagram
    actor User
    participant Page as 代码生成页(index.vue)
    participant Ctrl as CodeGenController
    participant Meta as MetadataService
    participant JDBC as information_schema
    participant Gen as CodeGenerator
    participant Th as ThymeleafEngine(TEXT)
    participant Fm as FreemarkerConfig
    participant FS as 源码树(写盘)

    User->>Page: 打开页面
    Page->>Ctrl: GET /api/codegen/tables
    Ctrl->>Meta: listTables()
    Meta->>JDBC: SELECT table_name,table_comment FROM information_schema.tables
    JDBC-->>Meta: 表清单(已排除系统/关联表)
    Meta-->>Ctrl: List<TableMeta>
    Ctrl-->>Page: 表名+注释

    User->>Page: 选中某表
    Page->>Ctrl: GET /api/codegen/tables/{table}/columns
    Ctrl->>Meta: getTableMeta(table)
    Meta->>JDBC: SELECT ... FROM information_schema.columns
    JDBC-->>Meta: 字段清单
    Meta-->>Ctrl: TableMeta(含 columns)
    Ctrl-->>Page: 字段表(名/类型/主键/可空/注释)

    User->>Page: 勾选范围 + 填选项 + 生成
    Page->>Ctrl: POST /api/codegen/generate {table, options}
    Ctrl->>Meta: getTableMeta(table)
    Meta-->>Ctrl: TableMeta
    Ctrl->>Gen: generate(meta, options, baseDir)
    opt genBackend
        Gen->>Th: process(entity/mapper/service/... .html, ctx)
        Th-->>Gen: Java 文本
        Gen->>FS: 写 generated/{pkgSegment}/Xxx*.java
    end
    opt genFrontend
        Gen->>Fm: process(index.vue.ftl / formModal.vue.ftl / api.ts.ftl)
        Fm-->>Gen: Vue/TS 文本
        Gen->>FS: 写 views/generated/{kebabName}/...
    end
    opt genSql
        Gen->>Fm: process(menu_permission.sql.ftl)
        Fm-->>Gen: SQL 文本
        Gen->>FS: 写 db/generated/{kebabName}_menu_permission.sql
    end
    Gen-->>Ctrl: List<GeneratedFile>(清单)
    Ctrl-->>Page: 文件清单(路径+类型)
    Page->>User: 展示结果区(可预览/下载)
```

---

## 五、命名 / 推导规则（架构师定稿，self-consistent）

以表 `t_order_info` 为例，推导链路如下（**所有规则以 kebab/camel 统一，不引入复数化特例**）：

| 概念 | 规则 | 示例（表=`t_order_info`） |
|---|---|---|
| 去前缀 | 去掉配置前缀集（默认 `t_`、`tbl_`） | `order_info` |
| `kebabName` | snake→kebab-case | `order-info` |
| `pluralKebab` | kebab + `s`（REST 资源路径用） | `order-infos` |
| `pascalName` | kebab→PascalCase，**并做轻量单数化**（`ies`→`y`；`ses/xes/zes/ches/shes`→去`es`；词尾`s`(非`ss`)→去`s`） | `OrderInfo` |
| `camelName` | pascal→camelCase | `orderInfo` |
| `pkgSegment` | camelName 全小写（Java 包段） | `orderinfo` |
| `permissionPrefix` | = `kebabName`（与 `command:group`/`host-group` 一致） | `order-info` |
| 后端包 | `io.github.kevin.shellforge.generated.{pkgSegment}` | `...generated.orderinfo` |
| 实体类 | `{pascalName}` | `OrderInfo` |
| Mapper | `{pascalName}Mapper` | `OrderInfoMapper` |
| Service 接口 | `{pascalName}Service` | `OrderInfoService` |
| ServiceImpl | `{pascalName}ServiceImpl` | `OrderInfoServiceImpl` |
| Controller | `{pascalName}Controller` | `OrderInfoController` |
| DTO | `{pascalName}DTO` | `OrderInfoDTO` |
| Create/Update 请求 | `{pascalName}CreateRequest` / `{pascalName}UpdateRequest` | `OrderInfoCreateRequest` |
| ConvertMapper | `{pascalName}ConvertMapper` | `OrderInfoConvertMapper` |
| REST 基础路径 | `/api/{pluralKebab}` | `/api/order-infos` |
| 列表/全部 | `GET /api/{pluralKebab}`、`GET /api/{pluralKebab}/all` | `/api/order-infos` |
| 增/改/删 | `POST /api/{pluralKebab}`、`PUT /api/{pluralKebab}/{id}`、`DELETE /api/{pluralKebab}/{id}` | — |
| 权限码 | `{permissionPrefix}:list|add|update|delete` | `order-info:list` 等 |
| 菜单路由 path | `/system/{kebabName}`（挂在「系统管理」模块下） | `/system/order-info` |
| 前端 component | `generated/{kebabName}/index`（对齐 `views/` 相对路径） | `generated/order-info/index` |
| `defineOptions` name | `System{pascalName}` | `SystemOrderInfo` |
| 前端文件 | `views/generated/{kebabName}/index.vue`、`{pascalName}FormModal.vue`、`api/{kebabName}.ts` | `generated/order-info/index.vue` |
| API 函数名 | `page{pascalName}s` / `list{pascalName}s` / `create{pascalName}` / `update{pascalName}` / `delete{pascalName}` | `pageOrderInfos`/`createOrderInfo` |
| TS 类型名 | `{pascalName}DTO` / `{pascalName}CreateRequest` / `{pascalName}UpdateRequest` | `OrderInfoDTO` |
| SQL 文件 | `db/generated/{kebabName}_menu_permission.sql`（**避开 Flyway `V*__` 命名**） | `order-info_menu_permission.sql` |
| 模块名默认 | `{menuName}管理`（可改） | 「订单管理」 |
| 菜单名默认 | 表注释；无则 `{pascalName}` | 「订单」 |

> 说明：以上默认值均可经 `GenerateOptions` 在页面预填/覆盖（对齐 PRD P1-3/P1-6）。单数化仅做轻量规则，复杂不规则复数由开发者在选项 UI 手动修正。

---

## 六、DB 类型 → Java 类型映射表（TypeMapping）

`toJavaType(dataType, columnType)` 判定逻辑（**先判 COLUMN_TYPE 特例，再按 DATA_TYPE 兜底**）：

| MySQL DATA_TYPE | COLUMN_TYPE 特例 | Java 类型 | 备注 |
|---|---|---|---|
| `varchar` / `char` | — | `String` | — |
| `text` / `tinytext` / `mediumtext` / `longtext` | — | `String` | — |
| `json` | — | `String` | 以 JSON 字符串透传 |
| `enum` / `set` | — | `String` | — |
| `bigint` | — | `Long` | 含 `unsigned` 仍 `Long` |
| `int` / `integer` / `mediumint` | — | `Integer` | — |
| `smallint` | — | `Integer` | 统一用 Integer，避免 Short 装箱摩擦 |
| `tinyint` | `tinyint(1)` / `bit` | `Boolean` | 单字节布尔 |
| `tinyint` | 其它（如 `tinyint`） | `Integer` | — |
| `bit` | — | `Boolean` | — |
| `datetime` / `timestamp` | — | `LocalDateTime` | — |
| `date` | — | `LocalDate` | — |
| `time` | — | `LocalTime` | — |
| `decimal` / `numeric` | — | `BigDecimal` | 金额/精度 |
| `double` / `float` | — | `BigDecimal` | 精度敏感，统一 BigDecimal |
| 其它 / 未知 | — | `String`（兜底）+ 日志告警 | 保证可编译 |

**注解映射规则（供 Entity / Request 模板使用）**：

- 主键列：`@TableId(type = IdType.AUTO)`；Java 字段类型 = 该列的映射类型（默认 `Long`）。
- 普通列：`@TableField("原始列名")`（始终显式写出，对齐 `User`）。
- 审计列：`created_at` → `@TableField(value = "created_at", fill = FieldFill.INSERT)`；`updated_at` → `@TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)`；仅当列存在时生成，且此时实体 `implements HasAudit`。
- 可空性：列 `NOT NULL` 且非自增/非审计 → `CreateRequest` 中该字段加 `@NotBlank`（`String`）或 `@NotNull`（其它）；`UpdateRequest` 全字段可选（无 `@NotNull`）。
- `status` 列若存在且为 `NOT NULL` → `CreateRequest` 给默认值 `= 1`。
- 表名统一反引号包裹：`@TableName("`order_info`")`（彻底规避 `user` 等保留字问题，见 PRD Open#7）。

---

## 七、模板文件清单（输入变量 → 输出）

> 所有模板上下文统一注入：`meta`(TableMeta)、`opts`(GenerateOptions)、`names`(§五 推导结果对象)、`cols`(可编辑列列表)、`pk`(主键列)。

### 后端 Thymeleaf（9 个，TEXT 模式）

| 模板 | 关键输入 | 输出文件（相对 `src/main/java/...`） |
|---|---|---|
| `entity.java.html` | meta, pk, hasAudit, cols | `generated/{pkgSegment}/{pascalName}.java` |
| `mapper.java.html` | meta | `generated/{pkgSegment}/{pascalName}Mapper.java` |
| `service.java.html` | names | `generated/{pkgSegment}/{pascalName}Service.java` |
| `serviceImpl.java.html` | meta, names, cols | `generated/{pkgSegment}/{pascalName}ServiceImpl.java` |
| `controller.java.html` | names, opts.permissionPrefix | `generated/{pkgSegment}/{pascalName}Controller.java` |
| `dto.java.html` | cols, pk | `generated/{pkgSegment}/{pascalName}DTO.java` |
| `createRequest.java.html` | cols(可空性/默认值) | `generated/{pkgSegment}/{pascalName}CreateRequest.java` |
| `updateRequest.java.html` | cols | `generated/{pkgSegment}/{pascalName}UpdateRequest.java` |
| `convertMapper.java.html` | meta, cols | `generated/{pkgSegment}/{pascalName}ConvertMapper.java` |

### 前端 Freemarker（3 个）

| 模板 | 关键输入 | 输出文件（相对 `frontend/apps/web-naive/src`） |
|---|---|---|
| `index.vue.ftl` | names, cols, permissionPrefix | `views/generated/{kebabName}/index.vue` |
| `formModal.vue.ftl` | names, cols | `views/generated/{kebabName}/{pascalName}FormModal.vue` |
| `api.ts.ftl` | names, cols, pluralKebab | `api/system/{kebabName}.ts` |

### SQL Freemarker（1 个）

| 模板 | 关键输入 | 输出文件 |
|---|---|---|
| `menu_permission.sql.ftl` | opts(moduleName/icon/menuName/sort), permissionPrefix, kebabName | `src/main/resources/db/generated/{kebabName}_menu_permission.sql` |

---

## 八、任务列表（有序、含依赖、按实现顺序）

> 约束：≤5 个任务；每个任务 ≥3 个文件；T01 为项目基础设施（配置+依赖+模型，集中一处）；T02/T03/T04 仅依赖 T01；T05 编排落地。

### T01 — 项目基础设施（依赖 + 模板引擎配置 + 元数据模型 + 类型映射）
- **Source Files**：`pom.xml`、`src/main/resources/application.yml`、`codegen/config/CodegenTemplateConfig.java`、`codegen/model/TableMeta.java`、`codegen/model/ColumnMeta.java`、`codegen/model/GenerateOptions.java`、`codegen/model/GeneratedFile.java`、`codegen/dictionary/TypeMapping.java`、`codegen/exception/CodegenException.java`
- **Dependencies**：无
- **Priority**：P0
- **内容**：引 thymeleaf/freemarker starter；禁用自动视图解析器；自管 `SpringTemplateEngine(TEXT)` + `freemarker.Configuration` Bean；定义内存模型与类型映射表。

### T02 — 元数据服务 + 渲染核心 + Controller
- **Source Files**：`codegen/service/MetadataService.java`、`codegen/service/CodeGenerator.java`、`codegen/controller/CodeGenController.java`
- **Dependencies**：T01
- **Priority**：P0
- **内容**：`MetadataService` 用 JdbcTemplate 读 `information_schema` 并产出 `TableMeta`；`CodeGenerator` 仅依赖 `TableMeta`+`GenerateOptions`+引擎 Bean 做渲染与写盘（**不碰 DB**），返回 `List<GeneratedFile>`；`CodeGenController` 暴露 3 个端点（`codegen:list` / `codegen:generate` 保护）。

### T03 — 后端 Java 模板（Thymeleaf ×9）
- **Source Files**：`templates/codegen/entity.java.html`、`mapper.java.html`、`service.java.html`、`serviceImpl.java.html`、`controller.java.html`、`dto.java.html`、`createRequest.java.html`、`updateRequest.java.html`、`convertMapper.java.html`
- **Dependencies**：T01
- **Priority**：P0
- **内容**：9 个 TEXT 模板，严格对齐 `User`/`UserController`/`UserServiceImpl`/`UserConvertMapper` 风格（含 `@TableName` 反引号、`@TableId(AUTO)`、`@TableField`+审计 fill、`AbstractCrudService` 4 抽象方法 + `pageXxx`/`list`、`R.ok`/`R<Void>`、`@SaCheckPermission`/`@OperationLog`、MapStruct `toDTO`/`toEntity`/`applyUpdate` + `@MappingTarget` + `IGNORE` 策略）。

### T04 — 前端 Vue 模板 + SQL 模板（Freemarker ×4）
- **Source Files**：`templates/codegen/index.vue.ftl`、`formModal.vue.ftl`、`api.ts.ftl`、`menu_permission.sql.ftl`
- **Dependencies**：T01
- **Priority**：P0
- **内容**：对齐 `role/index.vue` + `RoleFormModal.vue` + `role.ts`；`defineOptions({name:'System{pascalName}'})`、`row-key` 函数绑定、`v-access`、子组件 `v-model:open`+`@saved`、`PageResult` 从 `#/api/system/user` 导入；SQL 模板按 §3 裁定生成「模块节点 + 菜单节点 + 4 条 BUTTON 权限」的 `INSERT ...; SET @x=LAST_INSERT_ID();` 序列。

### T05 — 手写代码生成页 + 菜单/权限注册 + 纯单测
- **Source Files**：`frontend/apps/web-naive/src/views/system/code-gen/index.vue`、`src/main/java/io/github/kevin/shellforge/startup/DataInitializer.java`（追加「代码生成」菜单节点与 `codegen:list`/`codegen:generate` 权限码）、`src/test/java/io/github/kevin/shellforge/codegen/CodeGeneratorTest.java`
- **Dependencies**：T02, T03, T04
- **Priority**：P0
- **内容**：手写左表/右字段+选项/底部结果页，调用本功能 3 个接口；在 `DataInitializer` 注册代码生成自身菜单（菜单 path `/system/code-gen`、component `system/code-gen/index`）与权限码（其 `menu:<id>` 由 `ensureMenuPermissions` 自动注入）；单测构造 `TableMeta` 调 `CodeGenerator.generate` 断言产物含类名/字段名/权限码（**无需 MySQL**）。

### 任务依赖图（mermaid）

```mermaid
graph TD
    T01[T01 基础设施] --> T02[T02 元数据+渲染+Controller]
    T01 --> T03[T03 后端Java模板]
    T01 --> T04[T04 前端Vue+SQL模板]
    T02 --> T05[T05 代码生成页+菜单注册+单测]
    T03 --> T05
    T04 --> T05
```

---

## 九、依赖包列表

```
# 新增（pom.xml）
- org.springframework.boot:spring-boot-starter-thymeleaf        # 后端Java模板引擎(纯文本TEXT模式)
- org.springframework.boot:spring-boot-starter-freemarker       # 前端Vue/SQL模板引擎
# 已存在且复用（无需新增）
- org.mapstruct:mapstruct:1.5.5.Final                           # DTO映射
- org.projectlombok:lombok-mapstruct-binding:0.2.0             # Lombok+MapStruct 协同
- com.baomidou:mybatis-plus-spring-boot4-starter:3.5.17        # 持久化/分页
- cn.dev33:sa-token-spring-boot4-starter:1.45.0                # @SaCheckPermission
- org.springframework.boot:spring-boot-starter-validation       # @NotBlank/@NotNull
- org.springframework.boot:spring-boot-starter-webmvc           # REST
```
> 注意：Thymeleaf/Freemarker 仅作源码渲染，**关闭**其 MVC 视图解析器（`spring.thymeleaf.enabled=false` / `spring.freemarker.enabled=false`），避免与现有 `templates/` 目录冲突。Java 26 + MapStruct 1.5.5.Final + lombok-mapstruct-binding 0.2.0 顺序已在校验（pom 中 annotationProcessorPaths 顺序：Lombok → MapStruct → binding）。

---

## 十、共享知识（跨文件约定，工程师必读）

1. **命名规则**（§五）全栈统一：`kebabName`/`pascalName`/`permissionPrefix` 等一次性推导，后/前/SQL 三端共用同一套 `names` 对象，杜绝前后端不一致。
2. **类型映射**（§六）集中在 `TypeMapping`，模板不各自硬编码；新增 DB 类型只需改 `TypeMapping`。
3. **实体风格**：`@TableName` 永远反引号包裹；`implements HasAudit` 仅当同时存在 `created_at`+`updated_at`；审计列才有 `fill`；其余列一律 `@TableField("原列名")`。
4. **ServiceImpl** 必须 `extends AbstractCrudService<E,D,C,U>` 并实现 `toDTO/toCreateEntity/applyUpdate/resourceName()`，且额外提供 `pageXxx(current,size)` 与 `list()`；`pageXxx` 用 `convertMapper.toDTO` 逐条转换 + `orderByDesc(Xxx::getId)`。
5. **ConvertMapper** 三个方法缺一不可：`toDTO(Entity)`、`toEntity(CreateRequest)`、`applyUpdate(UpdateRequest, @MappingTarget Entity)`；`@BeanMapping(nullValuePropertyMappingStrategy = IGNORE)`；实体有但请求无的字段一律 `@Mapping(target=..., ignore=true)`（尤其 `id`/`createdAt`/`updatedAt`/`createdBy`）。
6. **Controller**：`@RestController @RequestMapping("/api") @RequiredArgsConstructor`；写操作 `@SaCheckPermission("{prefix}:xxx")` + `@OperationLog(type=OperTypeEnum.XXX, value="新增{pascalName}", menuName="{menuName}")`；返回 `R.ok(data)` / `R.ok()`（void）。
7. **前端 `row-key`**：`:row-key="(row: XxxDTO) => row.id"`（函数绑定，对齐 role 页）。
8. **前端权限控制**：按钮用 `v-access="'{prefix}:list'"` 或 `withDirectives(h(NButton,...), [[accessDirective!, '{prefix}:update']])`。
9. **前端子组件通信**：`v-model:open` + `emit('update:open', false)` + `emit('saved')`（对齐 `RoleFormModal`）。
10. **API 客户端**：`requestClient` 已配 `baseURL=/api`、成功码 0、`responseReturn:'data'`，故 TS 路径相对 `/api`；`PageResult<T>` 从 `#/api/system/user` 导入。
11. **SQL 模板**（已裁定）：列名严格按 `sys_menu(module_name,module_icon,menu_name,menu_path,component,parent_id,sort,status,created_at,updated_at)` 与 `permission(code,name,type,menu_id,sort,status,created_at,updated_at)`；先插模块(`BasicLayout`,parent=NULL) → `SET @module_id=LAST_INSERT_ID()` → 插菜单(parent=@module_id) → `SET @menu_id=LAST_INSERT_ID()` → 插 4 条 `type='BUTTON'` 权限(`menu_id=@menu_id`)；时间用 `NOW()`。
12. **写盘基址**：`CodeGenerator` 接收 `Path baseDir`（默认取 `shellforge.codegen.output.base-dir`，兜底 `System.getProperty("user.dir")`）；单测传临时目录。覆盖策略：`overwrite=false` 时若文件已存在则跳过并计入清单「已跳过」。

---

## 十一、待明确事项（已裁定 / 未决）

### 已裁定（按 team-lead 指示直接采用，不再讨论）
- **SQL 列结构**：采用 §3 `sys_menu`/`permission` 权威列，废弃 `SQL/2insert.sql` 的 `resource/parent_id/icon` 旧格式。`menu_id` FK→`sys_menu.id`，4 条权限 `type='BUTTON'`，`LAST_INSERT_ID` 串联。✅
- **模板引擎分工**：后端 Java=Thymeleaf(TEXT)，前端 Vue/SQL=Freemarker。✅
- **输出位置**：后端 `generated/{pkgSegment}/`、前端 `views/generated/{kebabName}/`、SQL `db/generated/`（避开 Flyway `V*`）。✅
- **SQL 文件名**：`{kebabName}_menu_permission.sql`，不进入 Flyway 迁移目录。✅
- **解耦**：`CodeGenerator` 仅依赖内存 `TableMeta`/`ColumnMeta`，DB 读取全在 `MetadataService`。✅
- **菜单 path / component**：后端 `sys_menu` 数据驱动（`accessMode:'backend'`），component 写 `generated/{kebabName}/index`。✅

### 未决（建议默认，可在实现中拍板）
1. **复合/无主键表**：首版**明确不支持**。若表无主键或复合主键，`MetadataService.getTableMeta` 抛 `CodegenException`（明确提示），不进入渲染。建议：后续 P2 再支持。
2. **覆盖策略默认值**：默认 `overwrite=false`（跳过已存在文件并提示），页面提供「覆盖」开关（PRD P1-5）。已实现于 `GenerateOptions.overwrite`。
3. **列表关键字搜索**：生成的 `list` 支持可选 `keyword` 参数；`Service.pageXxx` 在「搜索列」存在时对其做 `LIKE`。默认搜索列 = 第一个 `String` 型且名含 `name`/`title` 的可编辑列，否则取第一个 `String` 可编辑列；无则忽略 keyword（返回全量分页）。前端搜索框绑定 `keyword`。
4. **生成物是否纳入主编译**：首版落盘即位于 `src/main/java/...generated/`，会被 Maven 自动扫描编译（无需额外配置）。开发者按需保留/迁出手写区。关联 PRD P2-4。
5. **代码生成功能自身菜单**：经 `DataInitializer` 静态播种（非生成物 SQL），见 T05；其 `menu:<id>` 由 `ensureMenuPermissions` 自动注入，`codegen:list`/`codegen:generate` 加入 `ensureAllPermissionCodes` 硬编码清单。
6. **多表批量生成**：首版单表；P2-2 多表为后续（接口已可循环调用）。
```
