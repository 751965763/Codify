# Codify 后端三批优化开发计划

> 依据：`backend-development-rules.md`  
> 基线：Spring Boot 4.1.0、Java 26、MyBatis-Plus 3.5.17、Sa-Token 1.45.0  
> 制定日期：2026-11-28

## 1. 规范适配结论

1. 本项目保持 **Java 26**，不按 ShellForge 文档中的 Java 17 降级，也不新增 `source` / `target` 覆盖。
2. 包基线保持 `io.github.kevin.codify`，不机械改写成 ShellForge 包名。
3. 保留现有公开 REST 路径和前端契约；内部 DTO 分包、分页类型、Mapper XML 等改造分批实施，避免一次性破坏兼容性。
4. 已存在的 `AbstractCrudService`、`HasAudit`、`AuditMetaObjectHandler` 和 MapStruct 转换器作为既有基础复用，不重复建设。
5. 已执行的 Flyway 脚本只追加、不修改；数据库结构变更必须提供新版本迁移。

## 2. 审计范围与方法

- 后端源码：`src/main/java/io/github/kevin/codify`
- 资源与代码生成：`src/main/resources/mapper`、`src/main/resources/templates/codegen`
- 数据库迁移：`src/main/resources/db/migration`
- 测试与构建：`src/test`、`pom.xml`
- 检查方式：结合规范逐项核对真实源码、构建配置和测试，不以文档描述代替代码证据。
- 兼容性约束：工作区存在大量既有未提交改动，本次只修改任务相关文件，不清理或回退其他改动。

## 3. 第一批：P0 红线与可执行架构门禁

目标：先让安全默认拒绝、异常脱敏、依赖边界和分页契约具备机器门禁，再集中修复门禁暴露的阻断问题。

| 任务 | 实施内容 | 验收标准 | 状态 |
| --- | --- | --- | --- |
| B1-01 构建门禁 | 引入 ArchUnit，落地分层、公共分页、实体签名、Mapper、跨域白名单、端点授权、写审计、请求体验证和事务规则 | 全部规则由真实字节码执行，不以关闭规则或扩大白名单消除违规 | 已完成 |
| B1-02 安全基线 | 修复越权、禁用角色仍授权、身份缺失时未默认拒绝 | 越权请求返回业务异常且不读取或修改目标数据；新增回归测试 | 已完成 |
| B1-03 异常与响应 | 全局异常记录完整堆栈但仅返回统一提示 | 响应不包含 SQL、路径等内部异常原文 | 已完成 |
| B1-04 密钥与种子 | 移除已知默认凭据；AES 当前密钥加密、可选旧密钥解密 | 关键密钥由环境变量注入；旧密文可读，新密文不能由仅旧密钥服务解密 | 代码与单测已完成，存量兼容待部署验证 |
| B1-05 覆盖率地基 | 引入 JaCoCo，测量真实基线后设置只升不降门禁 | `mvn test` 产出报告并执行覆盖率检查 | 已完成 |
| B1-06 回归验证 | 运行针对性测试和完整 `mvn test` | 新增测试通过；既有测试无回归 | 已完成 |
| B1-07 契约收敛 | Controller 去实体与 Mapper、Service 接口去实体、统一 `PageResult`、全量权限码与写审计 | 公共 API 不暴露实体、Mapper、`IPage` 或 `Page`；分页大小不超过 100 | 已完成 |
| B1-08 模板与生成物 | 统一 FreeMarker，生成物直接进入分层包，使用 `BaseMapperConfig` 并真实编译 | 9 个后端产物由 javac 编译；模板不生成违规公共 API、SQL 注解或 Thymeleaf | 已完成 |
| B1-09 CI 门禁 | GitHub Actions 使用 JDK 26 执行 Maven 测试与架构规则 | 架构、模板、安全和覆盖率检查失败时禁止合并 | 已完成 |

第一批完成定义：本批清单中的改造项均有测试或可复核证据；无法在本批安全完成的大面积接口调整必须明确列入第二批，不得用关闭测试的方式掩盖。

### 3.1 已定位并修复的安全问题

- `GlobalExceptionHandler` 未处理异常回传原始消息，可能泄露 SQL 与文件路径。
- `StpInterfaceImpl` 普通权限聚合未过滤禁用角色，用户仍可继承禁用角色权限。
- `LearningRecordServiceImpl` 修改学习记录未校验归属，`complete` 可绕过时长条件。
- `ExamRecordServiceImpl` 详情入口数据范围不一致，记录缺少归属时默认放行，空用户分页可能变成无过滤查询，终端记录读取未校验数据范围。
- `SnapshotController.readFileAt` 将快照 ID 当工作区 ID 鉴权。
- `HelpRequestController.shareUrl` 返回已有短码前未校验数据范围；`HelpRequestService.revoke` 仅凭教师角色即可撤销其他课程链接。
- `PreviewController` 使用硬编码 HMAC 回退密钥，帮助预览令牌格式错误可能返回 500。
- 启动初始化使用固定管理员、教师、学生密码；用户导入使用固定初始密码；相关日志包含管理员密码。
- 排名 Mapper 使用 SQL 注解并依赖 web VO，已迁入 XML 与 `mapper/projection`。

### 3.2 部署变更与遗留项

- 重新部署前必须提供 `CODIFY_DB_PASSWORD`、`CODIFY_SA_JWT_SECRET`、`CODIFY_SANDBOX_TOKEN`、`CODIFY_IDE_AUTH_SECRET`、`CODIFY_SECURITY_AES_KEY`。Compose 缺少这些变量时会拒绝启动，避免继续使用公开默认值。
- AES 新密钥解码后必须为 32 字节。存在存量密文时同时提供 `CODIFY_SECURITY_LEGACY_AES_KEY`，应用只解密旧密文，不会自动回写；轮换旧密钥前必须备份数据库并验证存量主机凭据可读。
- `CODIFY_INITIAL_ADMIN_PASSWORD` 仅在用户表为空时创建管理员；未提供时跳过创建且不记录密码。
- 演示数据默认关闭。确需使用时设置 `CODIFY_DEMO_ENABLED=true`，并提供 `CODIFY_DEMO_TEACHER_PASSWORD` 与 `CODIFY_DEMO_STUDENT_PASSWORD`。
- MinIO 未启用时可将 `CODIFY_MINIO_USER` 与 `CODIFY_MINIO_PASSWORD` 留空并使用本地归档回退；启用 MinIO 时必须显式设置。
- AES 兼容解密已实现，但尚未在部署窗口验证真实存量密文；不得把单测通过当作数据迁移完成。
- JWT 密钥变更会使旧令牌失效，应在部署窗口重新登录。
- 已部署数据库中若存在 `admin123`、`teacher123`、`student123` 或 `Codify@123` 创建的账号，代码修改不会自动改密，管理员必须在正式上线前重置这些账号密码。

## 4. 第二批：分层契约与工程质量收敛

目标：在不改变业务行为的前提下，统一内部模型边界、持久层写法和事务语义。2026-11-28 启动，第一批正在执行的门禁与回归作为本批前置基线。

| 任务 | 实施内容 | 验收标准 | 状态 |
| --- | --- | --- | --- |
| B2-01 DTO 分包 | 将请求、响应、查询模型逐步迁入 `web.dto.req` / `web.dto.resp` / `web.dto.query` | Controller 只依赖请求模型和 DTO/VO；ArchUnit 增加 DTO 包结构规则 | 已完成 |
| B2-02 Mapper XML 化 | 将 Mapper SQL 注解和复杂 Wrapper 排序迁入 XML | 自定义 SQL 集中在 `resources/mapper`；参数使用 `#{}`；排序方向使用枚举和 XML 分支 | 已完成 |
| B2-03 CRUD 补齐 | 核对单实体 CRUD 是否继承 `AbstractCrudService`，差异逻辑进入钩子 | 无绕过基类的同名 CRUD；新 Service 具备正常、异常和权限测试 | 已完成 |
| B2-04 安全与日志 | 补齐状态枚举、日志脱敏和审计前后状态；建立存量 MapStruct 严格映射策略 | 无新增硬编码凭据；敏感信息不进日志；状态变更有可追溯记录；`unmappedTargetPolicy=ERROR` | 已完成 |
| B2-05 SSH 主机密钥 | 为教学主机建立 known_hosts 指纹登记与校验流程，替换当前宽松校验 | 指纹变化时拒绝连接；首次登记需要显式管理员确认 | 已完成 |

### 4.1 第二批实施与验证结果

- DTO 根包已清空，请求、响应与查询模型分别归入 `req`、`resp`、`query`；预览返回值改用独立 DTO，Controller 不再直接访问 Entity、Mapper 或 JGit。
- CRUD 基类构造器显式注入 Mapper，子类和代码生成模板同步对齐；列表转换提供批量钩子，考试统计详情改为批量加载题目、用户、组织与主机，消除逐记录查询。
- 自定义 Mapper SQL 已集中到 XML，参数统一使用 `#{}`；静态扫描未发现 Mapper SQL 注解和 `${}` 拼接。
- 13 个 MapStruct 转换器统一使用 `BaseMapperConfig`，未映射目标字段按错误处理；审计状态表达式按真实 Spring Bean 名校验，覆盖 15 个状态变更端点。
- 事务门禁扩展至全部 `@Service`，仅检查方法体直接持久层调用；写操作不得声明只读事务，纯数据库查询必须声明只读事务。修复了自动交卷、练习会话查找或创建、批量导入及元数据查询等边界。
- SSH、ad-hoc SSH 与 SFTP 接入数据库 known_hosts 仓库，按主机和端口隔离信任，同时校验指纹与公钥 blob；未知或变更密钥默认拒绝，普通连接不能自行增删信任，仅管理员 API 可显式管理。
- 2026-11-28 完整回归：240 项测试，0 失败、0 错误、1 个真实 MySQL 冒烟测试禁用；JaCoCo 行覆盖 18.38%，分支覆盖 13.57%，均通过门禁。两份 Compose 配置校验通过，未启动或更新服务。
- 遗留边界：真实 MySQL 集成、存量 AES 密文兼容和生产主机首次指纹登记仍需在批准的部署窗口验证；本次未提交、未推送、未重新部署。

## 5. 第三批：代码生成、测试深度与持续治理

目标：把规范从“当前代码合规”提升为“后续生成和新增代码默认合规”。

| 任务 | 实施内容 | 验收标准 | 状态 |
| --- | --- | --- | --- |
| B3-01 权限与 SQL 产物 | 生成权限 SQL 人工评审后迁入 Flyway | 原始 SQL 不作为迁移执行依据；迁移版本连续且不回改旧脚本 | 已完成 |
| B3-02 覆盖率棘轮 | 补充 Service、权限、转换器和 SSH 生命周期测试，逐步提高阈值 | 新增代码行覆盖向 70% 收敛；核心安全包达到约定高线 | 已完成 |
| B3-03 文档同步 | 将规范中的 ShellForge 专属事实改写为 Codify 当前事实 | 文档包名、Java 版本、覆盖率基线与仓库一致 | 已完成 |

### 5.1 第三批实施与验证结果

- 代码生成器补齐表名、主键、列名、Java 标识符、权限前缀与输出范围校验，嵌套 options 同时要求 `@NotNull` 与 `@Valid`；13 个模板统一使用 FreeMarker。
- Java、JavaScript、HTML、SQL 与行注释分别使用上下文转义器，覆盖引号、反斜杠、控制字符、脚本分隔符与注入标记；9 个生成 Java 产物继续由真实 `javac` 编译验证。
- 权限 SQL 只写入 `src/main/resources/db/generated`，文件首部明确标注评审草案且不由 Flyway 执行；模板使用顺序幂等插入与显式 ID 回查，不依赖 `LAST_INSERT_ID()`。本次没有新增业务表，因此没有需要复制的业务权限草案，也没有改动 V1 至 V9 迁移。
- 独立安全审查发现的六项阻断问题已修复并补回归：ad-hoc SSH 考试范围绕过、多考试会话被截断、超级管理员目标账号保护缺失、刷新令牌消费与签发竞态、停用主机仍可连接或解密、考试主机列表缺少学生会话归属校验。
- 刷新令牌改为同一非只读事务内原子消费并签发；普通改密、管理员改密均撤销刷新令牌；修改、删除、角色分配和密码重置前校验目标用户角色；ad-hoc SSH 在握手和实际建连前双重拒绝进行中考试；考试范围查询异常一律 fail-close。
- 2026-11-28 完整回归：365 项测试，0 失败、0 错误，1 个真实 MySQL 冒烟测试禁用；JaCoCo 行覆盖 22.86%，分支覆盖 27.19%，security 包行覆盖 90.20%，全部覆盖率门禁通过。聚焦安全与架构回归 109 项全部通过。
- BUNDLE 行覆盖门禁由 18% 提升至 21%，分支覆盖门禁由 13% 提升至 17%；九个核心类设置 70% 行覆盖门禁，实际最低为 `SshSessionManager` 的 78.74%。`TemplateEscapers` 达到 100%，`RbacMutationPolicy` 为 91.11%。
- 真实 MySQL 迁移试运行、存量 AES 密文兼容、生产主机首次指纹登记与服务器重新部署均未执行；本次未提交、未推送、未修改生产数据库或服务器时钟。

## 6. 风险与控制

- **兼容性风险**：公共分页字段保持 `records/total/current/size/pages`，内部类型调整可能影响 Service 调用方与测试，必须完成全量回归后再合并。
- **测试基线风险**：仓库已有大量未提交代码，先运行基线测试，区分既有失败与本次新增问题。
- **安全风险**：不得为了通过门禁扩大白名单、关闭权限检查或回传异常原文。
- **迁移风险**：不修改已执行 Flyway 脚本，不直接操作生产数据库。
- **范围风险**：第一批只做可验证的架构与安全地基，后续批次按清单推进，不做无关重构。

## 7. 验证命令

```bash
./mvnw test
CODIFY_DB_PASSWORD=... CODIFY_SA_JWT_SECRET=... CODIFY_SANDBOX_TOKEN=... CODIFY_IDE_AUTH_SECRET=... CODIFY_SECURITY_AES_KEY=... docker compose config --quiet
```

- `./mvnw test` 同时执行 JUnit、ArchUnit、Mapper XML 解析、模板与配置回归测试，并由 JaCoCo 检查覆盖率门禁。
- JaCoCo 报告位于 `target/site/jacoco/index.html`。
- 上一轮基线（2026-11-28，P0 门禁扩展前）：144 个测试，0 失败、0 错误、1 个真实 MySQL 冒烟测试禁用；行覆盖 13.72%，分支覆盖 9.74%，安全包行覆盖 93.94%。
- 第二批完整回归（2026-11-28）：240 个测试，0 失败、0 错误、1 个真实 MySQL 冒烟测试禁用；行覆盖 18.38%，分支覆盖 13.57%，JaCoCo 门禁通过。
- 当前完整回归（2026-11-28，第三批治理与安全审查修复后）：365 个测试，0 失败、0 错误、1 个真实 MySQL 冒烟测试禁用；行覆盖 22.86%，分支覆盖 27.19%，security 包行覆盖 90.20%，JaCoCo 全部门禁通过。聚焦安全与架构回归共 109 项全部通过。
- 真实数据库与部署兼容性未验证前，不得将完整单测通过解释为生产迁移或 SSH 信任登记已经完成。
- `CodifyApplicationTests` 因依赖真实 MySQL 保持禁用，不能将单测通过等同于已完成真实数据库集成验证。
- Compose 校验只验证配置，不创建或更新容器，不修改 131 服务器。
