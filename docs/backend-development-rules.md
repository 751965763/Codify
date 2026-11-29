# Codify 后端开发规则与持续治理

> 版本：V4（2026-11-28）
> 适用范围：Codify 后端 Java 代码、代码生成器及模板、Flyway 迁移、后端测试与 CI。
> 事实基线：Spring Boot 4.1.0、Java 26、MyBatis-Plus 3.5.17、Sa-Token 1.45.0、FreeMarker 2.3.33、JaCoCo 0.8.16。
> 强制机制：`arch/` 下 ArchUnit 测试、`ArchitectureRegressionTest`、真实 `javac` 编译测试、JaCoCo 与 GitHub Actions 共同执行。

## 1. 总原则

1. 依赖方向为 Controller → Service → Mapper → Entity；Converter 只由 Service 调用。
2. P0 红线必须由可执行测试守护，不能只依赖文档和评审自觉。
3. 安全默认拒绝：鉴权、数据范围、身份解析失败不得静默放行。
4. 代码生成器只产出初稿；生成物必须人工审查、补测试后才能交付。
5. 不回改已执行 Flyway 迁移，不修改生产数据库，不提交或部署未经批准的环境。

| 级别 | 含义 | 违反后果 |
| --- | --- | --- |
| P0 | 架构与安全红线 | CI 失败，禁止合并 |
| P1 | 工程质量强制要求 | 合并前修复 |
| P2 | 推荐实践 | 偏离时在变更说明中记录理由 |

## 2. 当前架构事实

| 事项 | 当前位置 | 约束 |
| --- | --- | --- |
| 根包 | `io.github.kevin.codify` | 禁止出现 ShellForge 包名或专属事实 |
| 公共响应 | `common/R<T>`、`ApiCode`、`BusinessException` | 成功码为 0，异常由全局处理器统一转换 |
| 分页 | `common/PageResult<T>` | 字段为 `records/total/current/size/pages`，公共 API 禁止 `IPage` |
| DTO | `web.dto.req`、`web.dto.resp`、`web.dto.query` | 根包不得保留 DTO 类 |
| CRUD | `service/base/AbstractCrudService` | 构造注入 Mapper，提供批量 DTO 转换钩子 |
| Mapper SQL | `src/main/resources/mapper/*.xml` | 自定义 SQL 使用 `#{}`，禁止字符串拼接 |
| 转换 | `converter/*ConvertMapper.java` | MapStruct 严格映射，更新使用 IGNORE 策略 |
| 迁移 | `src/main/resources/db/migration/V*__*.sql` | Flyway，版本只增不复用 |
| 架构门禁 | `arch/LayeringArchTest`、`DtoLayeringArchTest`、`EndpointSecurityArchTest`、`ConverterMappingArchTest`、`TransactionalBoundaryArchTest` | 与 `ArchitectureRegressionTest` 一起在 Maven test 阶段执行 |
| 代码生成 | `codegen/`、`resources/templates/codegen/*.ftl` | 13 个模板，单 FreeMarker，分层落盘 |

## 3. P0 分层红线

1. Mapper 不得导入 `web.dto` 或 `web.vo`，不得使用 SQL 注解。复杂结果使用 `mapper/projection` 内部投影，并在 Service 组装。
2. Controller 不得导入 Entity、Mapper 或 Converter，只接收请求模型并返回 DTO、VO、PageResult 与 `R<T>`。
3. Controller 与 Service 公共签名不得暴露 Entity、`IPage`、`Page` 或 MyBatis Wrapper。
4. 跨领域调用优先注入对方 Service；关联表 Mapper 的使用范围必须在类注释中说明。
5. Controller 只做收参、调用 Service、包装响应；数据范围、状态流转和字段兜底属于 Service。
6. 单实体 CRUD 继承 `AbstractCrudService`，实现 `toDTO`、`toCreateEntity`、`applyUpdate`、`resourceName`，差异逻辑使用钩子；所有权校验等安全差异可以在 Service 显式实现，但必须保留审计与事务语义。

## 4. 模型与转换

- Entity 用于持久化；实现 `HasAudit` 的实体由审计填充器处理审计字段，基类兜底除外。
- 请求模型位于 `web.dto.req`，响应模型位于 `web.dto.resp`，查询模型位于 `web.dto.query`，聚合视图位于 `web.vo`。
- DTO 优先使用包装类型，以区分未传值与零值。
- 凭据明文只允许存在于连接内部 transient 字段；落库经 `CryptoService` 加密，DTO 与 VO 不返回凭据。
- MapStruct 统一 `unmappedTargetPolicy=ERROR`；更新映射使用 `nullValuePropertyMappingStrategy=IGNORE`。
- 主键、审计字段与密文字段必须在转换器中显式忽略并说明原因。

## 5. Controller 与接口安全

1. 业务端点必须声明 `@SaCheckPermission` 或 `@SaCheckRole`；写操作同时声明 `@OperationLog`。
2. 登录、刷新、登出、权限码查询、预览与 IDE 授权等自有鉴权端点，以 `SaTokenConfig` 的精确白名单为准，禁止扩大为 `/api/**`。
3. 请求体使用 `@Valid`；嵌套对象必须同时标注 `@NotNull` 与 `@Valid`；分页上限在请求模型和 Service 双层限制为 100。
4. 路径 ID 使用 `Long`，REST 资源使用复数 kebab，例如 `/api/hosts`。
5. 返回值统一使用 `R.ok` 或 `R.fail`，禁止手工拼接响应对象。
6. WebSocket 不走 MVC 拦截器链，必须在 `HostHandshakeInterceptor` 校验 token、权限、主机归属或显式共享、考试范围与 known_hosts 策略。

## 6. Service、事务与数据范围

1. 写方法使用 `@Transactional`，纯数据库查询使用 `@Transactional(readOnly=true)`，禁止类级一刀切。
2. 方法包含直接持久层调用时必须声明事务；仅委托其他 Service 的方法无需重复声明。
3. 身份获取失败必须拒绝。不得用 null 用户 ID 查询替代未登录校验。
4. 主机查询、更新、删除与解密凭据必须校验机主、超级管理员或考试显式共享授权；拒绝发生在加密、解密与写库之前。停用主机不得握手或加载解密凭据。
5. 事务内禁止远程调用和 WebSocket 推送；不可回滚动作使用提交后事件。
6. 权限管理防提权：普通角色管理员不得创建、修改、删除或分配 `super-admin`，不得授予超出自身权限集合的权限；通配符 `*` 只由 `super-admin` 角色派生。修改、删除、重置密码或分配角色前还必须校验目标用户已有角色，防止间接操作受保护账号。
7. 刷新令牌只存 SHA-256 摘要；消费与替代令牌签发必须在同一非只读事务内完成，消费使用带状态与过期条件的原子 UPDATE；改密与管理员重置密码必须撤销全部刷新令牌；禁用用户不得刷新登录态。
8. 考试访问控制必须读取用户全部进行中会话，任一非空受限主机范围不包含目标主机时拒绝；空范围表示自选，查询异常必须 fail-close。任一进行中考试存在时禁止 ad-hoc SSH，并在握手和实际建连前分别复核。
9. 学生读取考试主机列表必须同时具备考试管理权限或本人该场考试的已进入有效会话；查询异常返回空列表。

## 7. 持久层与数据库迁移

1. 单表条件可使用 `LambdaQueryWrapper`；多表 join、聚合和语义排序写入 Mapper XML。
2. XML 参数统一使用 `#{}`，禁止 `${}` 拼接外部输入。确需 Wrapper 片段时，只能使用框架受控的 `customSqlSegment`，排序方向必须先归一化。
3. 计数与分组在 SQL 完成，禁止无条件全表查询后内存聚合。
4. Flyway 是唯一迁移工具。已执行脚本禁止修改或删除，结构变更追加下一版本。
5. DDL 必须包含表注释、字段注释、主键和审计列；系统表与关联表不得进入代码生成扫描范围。
6. 生成的权限 SQL 仅保存在 `src/main/resources/db/generated`，不会由 Flyway 自动执行；人工复核后复制到下一版本迁移，禁止回填旧迁移。

## 8. 代码生成规则

1. 根包为 `io.github.kevin.codify.codegen`；13 个模板全部使用 FreeMarker，后缀为 `.java.ftl`、`.vue.ftl`、`.ts.ftl` 或 `.sql.ftl`，不存在 Thymeleaf 模板引擎。
2. 生成请求必须校验表名、主键、列名、Java 标识符、权限前缀、名称长度与至少一种输出范围；嵌套 options 必须级联校验。
3. 用户可控文本必须按目标语言转义：Java 字符串、JavaScript 字符串、HTML 文本、SQL 字符串与行注释分别使用 `TemplateEscapers`。
4. 9 个 Java 产物直接落入 `entity`、`mapper`、`service`、`service.impl`、`web.controller`、`web.dto.req`、`web.dto.resp`、`converter`，不存在 `generated` Java 包。
5. Vue 写入 `frontend/apps/web-naive/src/views/system/{kebab}`，TypeScript 写入 `src/api/system/{kebab}.ts`。
6. `overwrite=false` 时跳过已有文件；禁止为了覆盖手工修改而批量开启 overwrite。
7. 修改模板必须运行 `CodeGeneratorTest`、`CodegenGovernanceTest` 与 `CodegenCompilationTest`；后者使用真实 `javac` 编译 9 个生成 Java 文件。
8. 权限 SQL 必须顺序幂等，使用 `WHERE NOT EXISTS` 与显式 ID 回查，禁止依赖 `LAST_INSERT_ID()`。

## 9. 日志、异常与敏感信息

- 使用 Lombok `@Slf4j` 与占位符日志，禁止 `System.out` 和 `printStackTrace`。
- 可预期参数问题使用 debug，越权、重试与降级使用 warn，未处理异常使用 error 并保留堆栈。
- 密码、私钥、令牌、完整连接串与密钥不得进入日志、Git 或前端响应。
- 全局异常兜底不得回传异常原文；业务异常使用中文可读消息。
- 状态、类型与排序方向使用枚举或常量，禁止散落魔法值。

## 10. 测试与 CI 门禁

- 每个新增 Service 覆盖正常路径、业务异常与权限 fail-close；每个新增 Controller 覆盖参数校验和权限契约。
- 修复安全缺陷先补可复现测试，再修实现；不得通过删除断言或关闭门禁获得绿灯。
- 架构规则优先使用 ArchUnit 声明式表达；模板、XML 与资源契约由 `ArchitectureRegressionTest` 守护。
- GitHub Actions 使用 JDK 26 执行 `./mvnw --batch-mode test`。
- JaCoCo 在 test 阶段生成报告并执行 check；BUNDLE 行覆盖最低 21%、分支覆盖最低 17%，security 包行覆盖最低 90%，九个代码生成、转换、刷新令牌、考试访问与 SSH 核心类分别设置 70% 行覆盖门禁。阈值只能上调，下调需说明理由。
- 第二批完整基线为 240 项测试，行覆盖 18.38%，分支覆盖 13.57%；第三批完整基线为 365 项测试，行覆盖 22.86%，分支覆盖 27.19%，security 包行覆盖 90.20%，JaCoCo 全部门禁通过。
- 新增代码行覆盖目标为 70%，security、ssh 与 converter 逐步收敛到 85% 以上；当前未达到的包不得宣称已达标。
- `-Djacoco.skip=true` 仅用于聚焦调试，不能作为完整验收结果。

## 11. 标准作业与完工定义

1. 设计并评审 DDL，追加 Flyway 新迁移。
2. 使用生成 API 生成骨架，保持 `overwrite=false`。
3. 审查分层路径、权限、事务、MapStruct ignore 与输入校验。
4. 复杂 SQL 写入 Mapper XML；权限 SQL 人工评审后迁入新 Flyway 版本。
5. 补 Service、Controller、安全边界、真实编译与架构测试。
6. 执行完整 Maven 回归与 JaCoCo check，记录真实测试数和覆盖率。
7. 仅在批准后提交、推送或部署；不得把单测通过解释为真实 MySQL、生产迁移或 SSH 指纹登记已经完成。
