# Codify 代码生成架构与治理

> 版本：V3（2026-11-28）
> 适用范围：`io.github.kevin.codify.codegen`、`src/main/resources/templates/codegen`、生成产物与权限 SQL 迁移流程。
> 关联文档：[backend-development-rules.md](./backend-development-rules.md)、[backend-optimization-plan.md](./backend-optimization-plan.md)。

## 1. 当前实现事实

1. 代码生成使用 Spring Boot 4.1.0 与 Java 26，元数据读取使用 `JdbcTemplate` 查询 `information_schema`。
2. 全部 13 个模板由 FreeMarker 2.3.33 纯文本渲染；不存在 Thymeleaf 引擎或 `.html` 生成模板。
3. `CodegenTemplateConfig.codegenFreemarkerConfig()` 使用 classpath `/templates/codegen`、UTF-8 与异常重抛策略，不注册 MVC 视图解析器。
4. `MetadataService` 负责数据库元数据；`CodeGenerator` 只接收内存 `TableMeta`、`GenerateOptions` 与输出根目录，不访问数据库。
5. 根包固定为 `io.github.kevin.codify`。9 个 Java 产物直接写入分层包，不存在 `io.github.kevin.codify.generated`。
6. 权限 SQL 只写入 `src/main/resources/db/generated`，不是 Flyway 迁移，不会自动执行。

## 2. 组件职责

| 组件 | 职责 |
| --- | --- |
| `CodeGenController` | 表列表、字段元数据、生成三个端点；`codegen:list` 与 `codegen:generate` 权限 |
| `MetadataService` | 查询 `information_schema`，排除系统表与关联表，拒绝无主键表 |
| `CodeGenerator` | 输入治理、命名推导、模板上下文、渲染、分层路径与写盘 |
| `GenerateOptions` | 模块、菜单、权限前缀、排序、生成范围和覆盖策略；包含 Bean Validation |
| `GenerateRequest` | 表名与嵌套 options；options 同时使用 `@NotNull` 与 `@Valid` |
| `CodegenTemplateConfig` | 唯一 FreeMarker 配置 |
| `TypeMapping` | MySQL 类型到 Java 类型的集中映射 |
| `TemplateEscapers` | Java、JavaScript、HTML、SQL 与行注释转义 |
| `GeneratedFile` | 相对路径、文件类型、内容与写入结果 |

## 3. 模板与产物

| 类型 | 模板 | 产物 |
| --- | --- | --- |
| Java | `entity.java.ftl` | `entity/{Pascal}.java` |
| Java | `mapper.java.ftl` | `mapper/{Pascal}Mapper.java` |
| Java | `service.java.ftl` | `service/{Pascal}Service.java` |
| Java | `serviceImpl.java.ftl` | `service/impl/{Pascal}ServiceImpl.java` |
| Java | `controller.java.ftl` | `web/controller/{Pascal}Controller.java` |
| Java | `dto.java.ftl` | `web/dto/resp/{Pascal}DTO.java` |
| Java | `createRequest.java.ftl` | `web/dto/req/{Pascal}CreateRequest.java` |
| Java | `updateRequest.java.ftl` | `web/dto/req/{Pascal}UpdateRequest.java` |
| Java | `convertMapper.java.ftl` | `converter/{Pascal}ConvertMapper.java` |
| Vue | `index.vue.ftl` | `frontend/apps/web-naive/src/views/system/{kebab}/index.vue` |
| Vue | `formModal.vue.ftl` | 同目录 `{Pascal}FormModal.vue` |
| TypeScript | `api.ts.ftl` | `frontend/apps/web-naive/src/api/system/{kebab}.ts` |
| SQL | `menu_permission.sql.ftl` | `src/main/resources/db/generated/{kebab}_menu_permission.sql` |

`overwrite=false` 时已有文件跳过并在结果清单标记；禁止用批量覆盖冲掉手工修改。

## 4. 调用流程

1. 前端调用 `GET /api/codegen/tables` 获取可生成表。
2. 选中表后调用 `GET /api/codegen/tables/{tableName}/columns` 获取字段元数据。
3. 提交 `POST /api/codegen/generate`，包含 `tableName` 与 `options`。
4. Controller 校验请求并读取元数据，`CodeGenerator` 再次校验渲染输入，避免内部调用绕过边界。
5. 推导 `names`，向上下文注入 `meta`、`opts`、`names`、`cols`、`pk`、`esc`。
6. 按生成范围渲染并写盘，返回 `GeneratedFile` 清单。
7. 开发者审查生成物、补业务测试，并单独处理权限 SQL 迁移。

## 5. 命名规则

以 `t_order_info` 为例：

| 名称 | 规则 | 示例 |
| --- | --- | --- |
| `kebabName` | 去 `t_`/`tbl_` 前缀，下划线转连字符 | `order-info` |
| `pascalName` | PascalCase 后执行轻量单数化 | `OrderInfo` |
| `camelName` | Pascal 首字母小写 | `orderInfo` |
| `pluralKebab` | kebab 后加 `s` | `order-infos` |
| `permissionPrefix` | 默认 kebab，可由 options 覆盖 | `order-info` |
| `moduleName` | 默认菜单名加“管理” | `订单管理` |
| `menuName` | options 优先，其次表注释，最后 Pascal | `订单` |
| 菜单 path | `/system/{kebab}` | `/system/order-info` |
| component | `system/{kebab}/index` | `system/order-info/index` |
| REST 路径 | `/api/{pluralKebab}` | `/api/order-infos` |
| 权限码 | `{prefix}:list/add/update/delete` | `order-info:add` |
| Vue name | `System{Pascal}` | `SystemOrderInfo` |

不规则复数必须人工修正，不能依赖轻量单数化规则。

## 6. 输入治理

### 6.1 HTTP 边界

- 表名非空、最长 64，并匹配安全 SQL 标识符。
- options 不得为空，且必须级联校验。
- 模块名最长 64，菜单名最长 60，模块图标最长 64。
- 权限前缀为空或匹配小写字母开头、仅含小写字母、数字与连字符，最长 121。
- 模块与菜单排序范围为 0 至 9999。
- 三种输出至少启用一种，由 `@AssertTrue` 校验。

### 6.2 渲染边界

- 表名、列名与主键名必须是 1 至 64 位安全 SQL 标识符。
- 每列 Java 名必须是合法标识符且不是 Java 关键字，字段名不得重复。
- 表必须存在主键，Pascal 类名必须合法。
- 校验失败发生在任何文件写入之前。

## 7. 模板安全

所有用户或数据库可控文本必须按输出位置转义，禁止直接插值。

| 转义器 | 用途 |
| --- | --- |
| `esc.javaString` | Java 字符串字面量与注解值 |
| `esc.jsString` | Vue 脚本中的 JavaScript 字符串；同时处理 `<`、`>`、`&` 与 U+2028/U+2029 |
| `esc.htmlText` | Vue 模板文本与属性 |
| `esc.sqlString` | SQL 字符串；同时处理反斜杠与单引号 |
| `esc.lineComment` | SQL 与源码行注释；移除换行并阻止 `*/` 突破 |

FreeMarker 中输出 Vue 模板字符串 `${...}` 时使用 `${'$'}{...}`。SQL 排序数字来自已验证整数，不经过字符串转义。

## 8. 权限 SQL 评审草案

生成 SQL 包含一个模块菜单、一个子菜单和四个 BUTTON 权限，整体位于事务中。

- 文件头明确标注“评审草案，不会由 Flyway 自动执行”。
- 模块按 `parent_id=0 + module_name` 判重。
- 子菜单按 `parent_id + menu_path` 判重。
- 权限按 `code` 判重，已有权限仅在 `menu_id IS NULL` 时补关联。
- 使用 `WHERE NOT EXISTS` 与按条件回查 ID，不依赖 `LAST_INSERT_ID()`。
- 所有字符串与注释经过转义。
- SQL 不会自动授予角色。人工复核菜单归属、MENU 权限和角色授权后，复制到下一版本 `V*__*.sql`。
- 不回改旧迁移，不把 `db/generated` 文件直接作为执行依据。

当前自动化验证覆盖文本结构、幂等约束与恶意字符串解析；未在真实 MySQL 执行，不能宣称数据库迁移已验证。

## 9. 生成物治理

生成骨架必须继续满足：

- Controller 权限与操作日志、`@Valid` 与嵌套级联校验。
- Service 事务、数据范围与业务校验。
- `PageResult` 公共分页，`IPage` 仅限 Service 内部。
- MapStruct 严格映射、主键与审计字段忽略、更新 IGNORE 策略。
- 凭据加密与 DTO 不返回明文。
- 用户可控文本转义。
- 权限 SQL 评审草案与后续 Flyway 迁移。

## 10. 测试门禁

| 测试 | 验证内容 |
| --- | --- |
| `CodeGeneratorTest` | 命名、范围、分层路径、覆盖策略与基础渲染 |
| `CodegenTemplateConfigTest` | 单 FreeMarker 配置与模板清单 |
| `CodegenGovernanceTest` | 危险输入、嵌套校验、转义、SQL 幂等与路径边界 |
| `CodegenCompilationTest` | 真实 `javac` 编译 9 个 Java 产物，包含恶意表注释 |
| `ArchitectureRegressionTest` | 嵌套 `@Valid`、模板转义、SQL 评审草案与禁止 `LAST_INSERT_ID` |

修改模板后至少运行上述测试；完整验收必须执行 `./mvnw --batch-mode test`，同时通过 ArchUnit 与 JaCoCo。`-Djacoco.skip=true` 仅用于聚焦调试。
