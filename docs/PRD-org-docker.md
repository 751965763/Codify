# PRD：ShellForge 组织管理 + 首页改造 + SQL 迁移与种子数据 + Docker 容器化

> 文档类型：**简单 PRD**（默认规格，不含竞品分析）
> 编写人：许清楚（Product Manager）
> 语言：简体中文
> 适用范围：ShellForge SSH 实训平台

---

## 1. 项目信息

- **Language**：简体中文
- **Programming Language**：
  - 后端：Spring Boot 4.1.0 / Java 26（Maven，包名 `io.github.kevin.shellforge`）
  - 前端：Vite + vue-vben-admin 5.7 monorepo（激活 app `apps/web-antd`，UI = ant-design-vue，状态 = Pinia，HTTP = `@vben/request`）
  - > 说明：本项目已有固定技术栈，**不套用** 通用默认（Vite+React+MUI+Tailwind）。沿用现有技术栈。
- **Project Name**：`shellforge`
- **原始需求复述**：共 4 项——① 组织管理（后端 CRUD + 前端页 + SQL）；② 首页改造（真实数据看板 + 去广告/开源推广）；③ SQL 文件迁移与种子数据（`1create_table.sql` 加 COMMENT + 新增 `2insert.sql`，与 `DataInitializer` 协调）；④ Docker 容器化（MySQL + 项目一体，多阶段构建 + compose）。

### 1.1 代码核对结论（已读取真实代码，给架构师的关键事实）

| 维度 | 核对结果 |
|---|---|
| 后端表 | `schema.sql` 共 **11 张表**，**无 `organization` 表**；`user` 表 **无 `org_id` 列**。 |
| User 实体 | `entity/User.java` 字段：id/username/nickname/passwordEnc/status/email/phone/lastLoginTime/loginFailCount/createdAt/updatedAt/createdBy——**无 orgId**。 |
| 控制器 | 9 个：`AuthController / MenuController / HostController / UserController / RoleController / PermissionController / RankController / LearningCardController / KnowledgePointController`。**无任何 dashboard/stats/overview 聚合接口**（已 grep 确认）。 |
| 现有聚合能力 | `HostController.list()`→`List<HostDTO>`（需 count）；`RankController.rank()`→`List<RankVO>`（取 Top N）；`LearningCardController.list()`→列表（需 count）；练习会话（`practice_session`）**无 count 接口**。 |
| DataInitializer | `startup/DataInitializer.java`：幂等 `ApplicationRunner`，仅当 `user` 表为空时执行。注入 `admin/admin123`、`super-admin` 角色、28 个按钮权限码、6 个 MENU 权限（host / system / system:user / system:role / system:permission / rank / cards）。**不含组织菜单/权限**。类注释明确："生产环境可通过初始化脚本替代，删除本类不影响业务"。 |
| application.yml | `server.port=8080`；datasource 用环境变量 `SHELLFORGE_DB_*`；mybatis-plus 开启 `map-underscore-to-camel-case`；Sa-Token JWT（`token-prefix: Bearer`）。 |
| 前端构建 | 包管理器 **pnpm**（`preinstall` 强制 only-allow pnpm）；构建命令 `pnpm build:antd`（`--filter=@vben/web-antd`），产物 `frontend/apps/web-antd/dist`。 |
| 现有 Docker | `frontend/scripts/deploy/` 下仅有 **playground** 前端镜像（nginx，`try_files $uri $uri/ /index.html` 做 SPA 回退），**与本项目 web-antd 无关**；后端**尚无 Dockerfile**。 |
| 路由机制 | 路由经 `router/index.ts` 的 `import.meta.glob` 自动注册；系统菜单定义在 `router/routes/modules/system.ts`；侧边栏菜单**动态来自** `GET /api/menu`（MenuController 返回 MENU 类型权限树）。 |
| SPA 回退缺口 | nginx 用 `try_files` 做历史路由回退；但由 **Spring Boot 直接托管 `src/main/resources/static`** 时默认无回退 → 刷新子路由（如 `/system/user`）会 404，**需新增回退 Controller**（见需求④ P0）。 |
| 前端别名 | `#/` → `src/`；故新增 API 放 `src/api/system/organization.ts`、`src/api/dashboard.ts`。 |

---

## 2. 产品定义

### 2.1 Product Goals（3 个清晰、正交的目标）

1. **引入"组织"领域模型**：支持用户按组织归属与统计，补全 RBAC 的"组织"维度，支撑多团队/班级实训场景。
2. **首页升级为真实数据看板**：用平台真实运营数据（主机数、练习会话、排名 Top、卡片数、组织数）替代框架演示数据，并清除所有开源/推广/友链类信息卡片。
3. **可一键复现的容器化部署**：提供 MySQL + 后端 + 前端的统一部署（多阶段 Dockerfile + compose），并规范化"表结构 + 种子数据"的单一可信来源。

### 2.2 User Stories

- **作为平台管理员**，我希望在"系统管理"下看到"组织管理"菜单，能新建/编辑/删除组织并查看每个组织下的用户，以便按团队管理实训成员。
- **作为平台管理员**，我希望创建/编辑用户时能为其指定所属组织，以便统计各组织的练习情况。
- **作为登录用户**，我希望打开首页就能看到本平台真实的关键数据（而非无关的演示图表），以便快速了解平台运行状态。
- **作为运维/部署人员**，我希望一条 `docker compose up --build` 就能拉起包含数据库与前后端的完整 ShellForge，以便快速交付演示或测试环境。
- **作为开发者**，我希望表结构带中文 COMMENT、种子数据有统一来源，以便维护与排查。

---

## 3. 需求池（P0 必须 / P1 应该 / P2 可选）

### 需求①：组织管理功能

| 优先级 | 条目 | 落地说明（文件 / 接口 / 表） |
|---|---|---|
| **P0** | 后端 Organization 领域与 CRUD | 新增 `entity/Organization.java`；`mapper/OrganizationMapper.java`；`service/OrganizationService.java` + `service/impl/OrganizationServiceImpl.java`；`web/controller/OrganizationController.java`，路由 `GET/POST/PUT/DELETE /api/organizations`，写操作加 `@SaCheckPermission("organization:*")`。 |
| **P0** | DTO | 新增 `web/dto/OrganizationDTO.java` / `OrganizationCreateRequest.java` / `OrganizationUpdateRequest.java`（字段：id/name/code/description/status/createdAt/updatedAt；统一 `R<T>` 响应）。 |
| **P0** | User 关联组织 | `user` 表加 `org_id` 列；`entity/User.java` 加 `orgId` 字段（`@TableField("org_id")`）；`web/dto/UserDTO`、`UserCreateRequest`、`UserUpdateRequest` 加 `orgId`；`UserService(impl)` 透传并在分页/列表回显 `orgId`、可选 `orgName`。 |
| **P0** | 前端组织管理页 | 新增 `views/system/organization/index.vue`（**仿 `views/system/user/index.vue`**：搜索框 + 新增按钮 + a-table 列表 + 新增/编辑 a-modal + 删除确认）。新增 `api/system/organization.ts`（page/list/create/update/delete，风格同 `api/system/user.ts`）。 |
| **P0** | 路由 + 菜单 | `router/routes/modules/system.ts` 在 `System` 下加子路由 `organization`（`authority:['super-admin']`, `icon:'lucide:building'`, `title:'组织管理'`, `component: ()=>import('#/views/system/organization/index.vue')`）；种子新增 MENU 权限 `menu:system:organization`（`/system/organization`，父 `menu:system`）。 |
| **P1** | 用户表单选组织 | `system/user` 新增/编辑弹窗增加"所属组织"下拉（数据来自 `listOrganizations`），创建/更新时提交 `orgId`。 |
| **P1** | 删除保护 | 删除组织前校验是否存在归属用户，存在则拒绝并返回明确错误（如 `组织下仍有 N 名用户，无法删除`）。 |
| **P2** | 组织层级 | 本期仅**单级扁平组织**，不做父子层级树。 |

### 需求②：首页改造

| 优先级 | 条目 | 落地说明 |
|---|---|---|
| **P0** | 后端聚合统计接口 | 新增 `web/controller/DashboardController.java`（`/api/dashboard`），`GET /stats` 返回 `DashboardStatsVO`：`{ hostTotal, practiceSessionTotal, rankTop: RankVO[top5], learningCardTotal, organizationTotal }`。实现：聚合 `HostMapper` count、`PracticeSessionMapper` count（**需新增练习会话总数统计**）、`practiceService.rankList().subList(0,5)`、`LearningCardMapper` count、`OrganizationMapper` count。 |
| **P0** | 前端接入真实数据 | 新增 `api/dashboard.ts`（`getDashboardStats()`）；改造 `views/dashboard/analytics/index.vue` 与/或 `views/dashboard/workspace/index.vue`，用统计卡片 + 排名 Top 列表展示真实数据。 |
| **P0** | 清除推广/开源信息 | 删除 `workspace/index.vue` 中 `projectItems`（GitHub/Vue/React/Angular/Html5 外链卡片）、`trendItems` 中的开源动态、`quickNavItems` 中指向 `demos/*` 的示例项；删除 `analytics/index.vue` 中伪造的"用户量/访问量/下载量/使用量"概览及演示图表（改为真实统计或精简移除）。保留 `WorkbenchHeader`、待办等中性组件（可精简）。 |
| **P1** | 默认首页 | 确认 analytics 还是 workspace 作为默认落地页（见 Open Questions）。 |
| **P2** | 真实图表 | 基于真实 `practice` 数据的练习趋势等图表。 |

### 需求③：SQL 文件迁移与种子数据

| 优先级 | 条目 | 落地说明 |
|---|---|---|
| **P0** | 表结构迁移 + COMMENT | 将 `src/main/resources/schema.sql` 移动为 **`SQL/1create_table.sql`**；为**每张表与每个字段**补充 MySQL `COMMENT`；新增 `organization` 建表语句；`user` 表在 CREATE 中直接加入 `org_id BIGINT DEFAULT NULL COMMENT '所属组织ID'`（外键语义，软关联 `organization.id`）。 |
| **P0** | 种子数据 `2insert.sql` | 新增 **`SQL/2insert.sql`**（**幂等**：`INSERT IGNORE` / `ON DUPLICATE KEY UPDATE`），包含：管理员账号、角色、全部权限码（按钮 + 菜单，**含新增 `menu:system:organization` 与 `organization:list/add/update/delete` 按钮码**）、菜单记录（含组织管理）。 |
| **P0** | 与 DataInitializer 协调 | 见 §5 决策建议（推荐：保留 DataInitializer 做最小化扩展，作为种子单一来源；`2insert.sql` 为可读迁移/备份脚本）。 |
| **P1** | 清理 | 移动后删除根目录遗留 `schema.sql`；更新 `1create_table.sql` 头注释（建库名 `shellforge`，字符集 `utf8mb4`）。 |
| **P1** | 配置兼容 | 保留 `application.yml` 的 `SHELLFORGE_DB_*` 变量；新增开关 `shellforge.data-init.enabled`（默认 `true`）以允许切换为纯 SQL 初始化。 |

### 需求④：Docker 容器化部署

| 优先级 | 条目 | 落地说明 |
|---|---|---|
| **P0** | 多阶段 Dockerfile（项目根） | `frontend` 阶段：`node:22` + `corepack` + `pnpm install --frozen-lockfile` + `pnpm build:antd` → 产物 `frontend/apps/web-antd/dist`；`backend` 阶段：复制前端 `dist` 到 `src/main/resources/static`（**必须在 `./mvnw package` 之前**，确保被打进 jar）→ `./mvnw package -DskipTests` 出 jar；`runtime` 阶段：`eclipse-temurin:26-jre`（或等价 JDK26 运行镜像），`EXPOSE 8080`，`java -jar`。 |
| **P0** | compose.yaml | 重写为 `services`：`mysql`（mysql:8，`MYSQL_DATABASE=shellforge`，挂载 SQL 合并脚本到 `/docker-entrypoint-initdb.d`）+ `app`（构建自 Dockerfile，`environment`: `SHELLFORGE_DB_HOST=mysql`、`SHELLFORGE_DB_NAME=shellforge`、`SHELLFORGE_DB_USER/PASSWORD`，`depends_on: mysql: condition: service_healthy`，`ports: 8080:8080`）。 |
| **P0** | SQL 合并脚本 | 新增 `SQL/build_all.sql`（或 `merge-sql.sh`/`merge-sql.ps1`），将 `1create_table.sql` + `2insert.sql` 按序合并为单一文件供 MySQL 初始化目录执行；或直接利用 compose 挂载整个 `SQL/` 目录（MySQL 按文件名顺序执行，命名 `1…`/`2…` 已满足先后）。 |
| **P0** | SPA 回退 | 后端新增 `web/controller/UiForwardController`（兜底 `@RequestMapping`，排除 `/api`、`/ws`、静态资源前缀，`forward:/index.html`），否则刷新子路由 404。 |
| **P1** | .dockerignore | 排除 `node_modules`、`.git`、`target`、`frontend` 中无需部分，加速构建。 |
| **P1** | 启动说明 | 项目 README/ docs 增加 `docker compose up --build` 一键启动说明。 |
| **P2** | 密钥注入 | Sa-Token JWT secret、`shellforge.security.aes-key` 通过 env 注入，生产不写死默认弱密钥。 |

---

## 4. UI 设计稿

### 4.1 首页（Dashboard）改造

**布局（文字 + 结构）**：移除所有演示卡片后，首页由"统计概览卡 + 排名 Top"组成，数据来自 `GET /api/dashboard/stats`。

```
┌─────────────────────────────────────────────────────────────┐
│  WorkbenchHeader: 早安, {昵称}, 开始一天的工作        (保留)  │
├─────────────────────────────────────────────────────────────┤
│  统计概览卡（AnalysisOverview 风格，真实数据）                │
│  [主机总数] [练习会话总数] [学习卡片数] [组织数]              │
├─────────────────────────────────────────────────────────────┤
│  练习排名 Top 5（a-table / 列表）                            │
│  排名 | 用户名 | 总分 | 练习次数                              │
└─────────────────────────────────────────────────────────────┘
```
- 移除项：`projectItems`（GitHub/Vue/React 外链）、`trendItems` 开源动态、`quickNavItems` 的 demos 示例、analytics 的伪造 4 项概览与演示图表。

### 4.2 组织管理页（`system/organization`，仿 `system/user`）

```
┌─────────────────────────────────────────────────────────────┐
│  [搜索框: 按名称/编码]                    [+ 新增组织]        │
├─────────────────────────────────────────────────────────────┤
│  a-table                                                      │
│  ID | 组织名称 | 组织编码 | 状态 | 用户数 | 操作            │
│     |          |          |      |        | [编辑][删除]     │
├─────────────────────────────────────────────────────────────┤
│  a-modal（新增/编辑）                                        │
│  组织名称* | 组织编码* | 状态(启用/禁用) | 描述             │
└─────────────────────────────────────────────────────────────┘
```

### 4.3 数据关系（Mermaid）

```mermaid
erDiagram
    ORGANIZATION ||--o{ USER : "包含"
    ORGANIZATION {
        bigint id PK
        varchar name
        varchar code
        varchar description
        tinyint status
    }
    USER {
        bigint id PK
        varchar username
        bigint org_id FK "所属组织"
    }
    HOST ||--o{ PRACTICE_SESSION : "产生"
    USER ||--o{ PRACTICE_SESSION : "练习"
    PRACTICE_SESSION {
        bigint id PK
        bigint user_id FK
        bigint host_id FK
        int score
    }
```

> 首页看板数据来源：`host`(count) → 主机总数；`practice_session`(count) → 练习会话总数；`practice_session` 聚合 score → 排名 Top；`learning_card`(count) → 卡片数；`organization`(count) → 组织数。

---

## 5. 关键决策建议：DataInitializer vs 2insert.sql

**背景**：现有 `DataInitializer`（Java，`ApplicationRunner`，幂等）负责注入管理员/角色/权限/菜单；需求③又要求新增 `2insert.sql` 做种子数据。二者若都生效会重复插入，需明确单一来源。

### 推荐方案 A（建议采用）：保留 DataInitializer，最小化扩展 + 2insert.sql 作可读迁移备份

- **DataInitializer 保留并扩展**：新增组织相关权限码（`organization:list/add/update/delete`）、MENU 权限 `menu:system:organization` 及其菜单记录；它继续作为**运行时种子数据的单一来源**（幂等，已验证）。
- **Docker 中仅挂载 `1create_table.sql`** 到 MySQL 初始化目录（`/docker-entrypoint-initdb.d`），种子数据由应用启动时的 DataInitializer 注入——无需在容器里跑 SQL 种子，规避重复插入与 BCrypt 难题。
- **`2insert.sql` 定位**：作为**可读的迁移/备份脚本**（幂等 `INSERT IGNORE`），供人工初始化、SQL 评审或离线环境使用；不进入 Docker 自动初始化路径（或仅在 `shellforge.data-init.enabled=false` 时挂载）。
- **优点**：沿用已验证的幂等逻辑；Docker 仅管表结构；避免 SQL 无法调用 BCrypt 加密管理员密码的问题。

### 备选方案 B：纯 SQL 初始化（移除 DataInitializer）

- 删除 `DataInitializer`，全部种子逻辑写入 `2insert.sql`（管理员密码需预置 BCrypt 哈希值）；Docker 挂载合并后的 `1create_table.sql` + `2insert.sql`。
- 需为 `2insert.sql` 配置 `shellforge.data-init.enabled=false`，并解决"密码哈希如何生成/同步"的问题。
- 优点：种子完全声明式、可评审；缺点：失去 Java 层幂等与 BCrypt 便利，SQL 需严格幂等。

> **PRD 结论**：默认按方案 A 实施；若团队偏好纯声明式，可在 §6 确认后切到方案 B（通过开关切换，代码改动小）。

---

## 6. 待确认问题清单（Open Questions）

1. **首页统计接口权限**：`GET /api/dashboard/stats` 是"登录即可访问"还是需新增 `dashboard:view` 权限？建议登录即可（管理员场景），需确认。
2. **管理员密码来源**：`2insert.sql` 能否预置 BCrypt 哈希？若采用方案 A，管理员由 DataInitializer 创建（明文→BCrypt），`2insert.sql` 仅做权限/菜单种子；若方案 B 则需预置哈希值。需确认单一来源策略。
3. **org_id 是否允许 NULL**：建议允许 NULL（用户可暂不归属组织）；需确认。
4. **默认首页**：analytics 还是 workspace 作为登录后默认落地页？（影响改造落在哪个文件）
5. **Java 26 运行镜像**：`eclipse-temurin:26-jre` 是否已发布？若未发布，回退为"构建用 JDK26 + 运行用相近 LTS（如 25/21）"或 buildpack，需确认。
6. **组织层级**：本期是否确认为单级扁平（不做父子树）？
7. **SPA 回退实现位置**：回退 Controller 放在 `web/controller` 还是 `startup` 包？建议 `web/controller/UiForwardController`。
