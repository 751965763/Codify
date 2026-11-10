# 简单 PRD：ShellForge「代码生成」功能

> 文档类型：简单 PRD（默认规格）
> 作者：许清楚（产品经理）
> 语言：简体中文

---

## 1. 项目信息

- **Language**：简体中文
- **Programming Language / 技术栈**：
  - 后端：Java 26 + Spring Boot 4.1.0，包名 `io.github.kevin.shellforge`；持久化 MyBatis-Plus + MySQL 8；模板引擎 `spring-boot-starter-thymeleaf` + `spring-boot-starter-freemarker`。
  - 前端：Vue 3 + naive-ui 2.44.1，位于 `frontend/apps/web-naive`（`web-naive` 子应用，Vite8/Rolldown）；菜单由**后端** `transformMenuNodes` 数据驱动（`accessMode: 'backend'`）。
- **Project Name**：`shellforge_codegen`
- **原始需求复述**：在 ShellForge 既有 Spring Boot + vue-vben-admin(web-naive) + RBAC 架构下，新增「代码生成」功能：后端从应用自身 DataSource 读 `information_schema` 元数据（表清单/字段清单），基于选定表通过模板引擎渲染并**写盘**生成风格一致的后端 Java（Thymeleaf 模板）、前端 Vue（Freemarker 模板）与权限 SQL（Freemarker 模板）；前端新增一个「代码生成」页面，提供表浏览、字段查看、生成范围选择、触发生成与结果文件清单展示。

---

## 2. 产品目标（Product Goals）

1. **一键生成对齐风格的 CRUD 脚手架**：让开发者基于现有数据库表，一键生成可直接融入现有架构的前后端代码与权限 SQL，消除重复样板代码的手动拼装。
2. **严格对齐既有代码资产与 RBAC 模型**：生成物必须对齐「用户管理（后端）/ 角色管理（前端）」的代码风格，以及 `sys_menu` + `permission` 的权限模型，做到生成即可编译、接入即用、无需手工改写。
3. **提供安全、可审计的生成入口**：元数据读取与代码生成均走后端受权限保护（建议 `codegen:*` 权限码）并记操作日志，避免开发者直连数据库或用本地工具拼装脚手架带来的不一致与安全风险。

---

## 3. 用户故事（User Stories）

1. **作为后端开发者**，我希望选择一张业务表并勾选「后端」生成范围，以便我在 `generated/` 目录得到可编译的 Entity / Mapper / Service / ServiceImpl / Controller / DTO / ConvertMapper，风格与用户管理完全一致。
2. **作为前端开发者**，我希望选择表并勾选「前端」生成范围，以便我得到对齐角色管理页的 CRUD 列表页 + API 定义 + 类型定义，并能在菜单中访问。
3. **作为运维 / 管理员**，我希望勾选「SQL」生成范围，以便得到插入「顶层模块菜单 + 该表 CRUD 权限码」的 INSERT 脚本，便于初始化 RBAC 权限与菜单。
4. **作为团队成员**，我希望在代码生成页看到全部表与字段中文注释，以便在生成前确认表结构与字段标签无误。
5. **作为安全负责人**，我希望代码生成入口受 `codegen:*` 权限保护且记录操作日志，以便只有授权人员能写盘、所有生成操作可追溯。

---

## 4. 需求池（Requirements Pool）

> 优先级：P0 = Must have（首版必须），P1 = Should have（重要但可后续），P2 = Nice to have（锦上添花）。

### P0 — 必须具备

| # | 功能点 | 优先级 | 说明 |
|---|--------|--------|------|
| P0-1 | 元数据读取：表清单接口 | P0 | 后端接口按应用自身 DataSource 查 `information_schema.tables`，返回「表名 + 表注释」列表；排除系统/框架表（如 `sys_menu`、`permission`、`flyway_schema_history`、关联表等，可按规则过滤）。 |
| P0-2 | 元数据读取：字段清单接口 | P0 | 选定表后查 `information_schema.columns`，返回字段名、类型、是否主键、是否可空、注释、默认值。 |
| P0-3 | 后端 Java 代码生成（Thymeleaf） | P0 | 渲染并写盘：Entity（`@TableName`/`@TableId`/`@TableField`，实现 `HasAudit`）、XxxMapper（`extends BaseMapper` + `@Mapper`）、XxxService 接口、XxxServiceImpl（`extends AbstractCrudService<E,D,C,U>` 并实现抽象方法 + 钩子）、REST Controller（`@RestController`/`@RequestMapping("/api")`、`R<T>`、`@SaCheckPermission`、`@OperationLog`）、DTO（列表 VO / 创建 / 更新 + 校验注解）、XxxConvertMapper（MapStruct `#1` `toDTO`/`toEntity`/`applyUpdate`）。 |
| P0-4 | 前端 Vue 代码生成（Freemarker） | P0 | 渲染并写盘：CRUD 列表页（`index.vue`，对齐角色管理：`NDataTable` + 搜索行 + `v-access` + 新增/编辑抽屉或对话框 + 删除确认）、API 定义（`#/api/...`）、TS 类型定义（`RoleDTO` 风格）。 |
| P0-5 | SQL 代码生成（Freemarker） | P0 | 渲染并写盘 INSERT 脚本：1 条「顶层模块菜单」+ 4 条 CRUD 权限码（`list/add/update/delete`），格式对齐现有种子脚本（见 §7 方案假设）。 |
| P0-6 | 生成物写盘到源码树 | P0 | 后端 Java → `src/main/java/io/github/kevin/shellforge/generated/...`（按模块分包）；前端 Vue → `frontend/apps/web-naive/src/views/generated/...`；SQL → `src/main/resources/db/generated/` 或 `SQL/generated/`（架构师定，见 §8）。 |
| P0-7 | 模板引擎集成 | P0 | 后端同时集成 `spring-boot-starter-thymeleaf` 与 `spring-boot-starter-freemarker`；Thymeleaf 仅做纯文本渲染（不渲染 UI 页面）。 |
| P0-8 | 前端「代码生成」页面 | P0 | 路径 `frontend/apps/web-naive/src/views/system/code-gen/index.vue`；展示所有表 → 选中表展示字段与注释 → 勾选生成范围（后端/前端/SQL）→ 触发生成 → 展示生成结果文件清单。 |
| P0-9 | 菜单注册 | P0 | 「代码生成」作为菜单注册（后端 `sys_menu` 数据驱动，经 `transformMenuNodes` 生成路由；需对应 `MENU` 权限码，如 `codegen:list`）。 |
| P0-10 | 权限保护 + 操作日志 | P0 | 生成接口受 `codegen:generate` 等权限码保护；生成动作记 `@OperationLog`，便于审计。 |
| P0-11 | 风格一致性校验 | P0 | 生成物须可编译 / 可直接 `import` 现有基类与工具（AbstractCrudService、R、BusinessException、HasAudit、MapStruct 等），不引入新范式。 |

### P1 — 应当具备

| # | 功能点 | 优先级 | 说明 |
|---|--------|--------|------|
| P1-1 | 生成范围任意组合 | P1 | 后端/前端/SQL 可单独或组合勾选，未勾选部分不生成。 |
| P1-2 | 类型映射默认规则 | P1 | 提供 DB 类型 → Java 类型默认映射表（varchar→String、bigint→Long、int/tinyint→Integer、datetime→LocalDateTime、decimal→BigDecimal、bit/tinyint(1)→Boolean、text/json→String 等）。 |
| P1-3 | 命名推导规则 | P1 | 基于表名推导模块名/菜单名/路由 path/前端 component 路径/权限码前缀（下划线转驼峰或连字符、可去前缀如 `t_`；规则需文档化并可在页面预填）。 |
| P1-4 | 生成结果预览 / 下载 | P1 | 结果文件清单支持查看（预览源码）与下载。 |
| P1-5 | 覆盖保护 | P1 | 重复生成同表时策略明确：默认跳过已存在文件并提示，或提供「覆盖」开关（避免误删手改代码）。 |
| P1-6 | 字段中文注释复用 | P1 | 字段注释作为前端列标题 / 表单 label；表注释作为菜单名默认候选。 |
| P1-7 | 生成校验 | P1 | 生成前校验：表名是否为 MySQL 保留字（如 `user` 需反引号）、主键是否存在、生成目录是否可写。 |

### P2 — 可选具备

| # | 功能点 | 优先级 | 说明 |
|---|--------|--------|------|
| P2-1 | 批量生成多表 | P2 | 勾选多张表一次生成。 |
| P2-2 | 自定义模板 | P2 | 允许上传/覆盖 Thymeleaf/Freemarker 模板。 |
| P2-3 | 元信息可配置 | P2 | 作者、包名后缀、模块图标等可配置项。 |
| P2-4 | 生成物纳入编译 | P2 | 将 `generated/` 目录接入 Maven/Gradle 构建（或在文档中说明手动搬移方式）。 |
| P2-5 | 运行时写菜单+权限 | P2 | 除生成 SQL 外，支持后端直接写入 `sys_menu`+`permission` 并热刷新前端路由。 |
| P2-6 | 生成历史 | P2 | 记录每次生成的表、范围、时间、操作人。 |

---

## 5. UI 设计稿（代码生成页面）

参考「角色管理」页（`SystemRole`）：顶部搜索行 + `NDataTable` + `v-access` 权限按钮 + 子组件弹窗（`<script setup lang="ts">`，API 来自 `#/api/...`）。代码生成页在此基础上改为「左表右字段 + 生成选项 + 结果区」。

### 5.1 页面布局（ASCII）

```
┌──────────────────────────────────────────────────────────────────┐
│ 代码生成                                            [codegen:list] │
├───────────────────────────────┬──────────────────────────────────┤
│ ① 表清单（左）                  │ ② 字段与生成选项（右）             │
│ ┌───────────────────────────┐ │ ┌──────────────────────────────┐ │
│ │ 搜索框 [按表名/注释搜索]   │ │ │ 已选表：sys_order              │ │
│ │ [搜索] [刷新]              │ │ │ ┌────────────────────────────┐│ │
│ ├───────────────────────────┤ │ │ │ 字段表(NDataTable)          ││ │
│ │ NDataTable：               │ │ │ │ 字段名|类型|主键|可空|注释  ││ │
│ │  表名 | 注释 | 操作(选择)  │ │ │ └────────────────────────────┘│ │
│ │  sys_order │ 订单 │ [选择] │ │ │ 生成范围(多选):              ││ │
│ │  sys_item │ 订单项│[选择]  │ │ │  ☑ 后端Java ☑ 前端Vue ☑ SQL ││ │
│ │  ...                       │ │ │ 模块名[订单管理] 菜单名[订单] ││ │
│ └───────────────────────────┘ │ │ 权限码前缀[order] 图标[...]    │ │
│                                │ │ [生成(codegen:generate)]       │ │
│                                │ └──────────────────────────────┘ │
├───────────────────────────────┴──────────────────────────────────┤
│ ③ 生成结果文件清单（底部）                                        │
│ ┌──────────────────────────────────────────────────────────────┐ │
│ │ 文件                                   │ 类型   │ 操作          │ │
│ │ generated/order/Order.java             │ Java   │ [预览][下载]  │ │
│ │ generated/order/OrderMapper.java       │ Java   │ [预览][下载]  │ │
│ │ generated/order/OrderController.java    │ Java   │ [预览][下载]  │ │
│ │ views/generated/order/index.vue         │ Vue    │ [预览][下载]  │ │
│ │ db/generated/Vx__order_crud.sql         │ SQL    │ [预览][下载]  │ │
│ └──────────────────────────────────────────────────────────────┘ │
└──────────────────────────────────────────────────────────────────┘
```

### 5.2 生成流程（mermaid）

```mermaid
flowchart LR
    A[表清单接口<br/>information_schema] --> B[选择表]
    B --> C[字段清单接口]
    C --> D[勾选生成范围]
    D --> E[生成接口<br/>codegen:generate]
    E --> F1[Thymeleaf 渲染<br/>后端Java]
    E --> F2[Freemarker 渲染<br/>前端Vue]
    E --> F3[Freemarker 渲染<br/>权限SQL]
    F1 --> G[写盘 generated/]
    F2 --> G
    F3 --> G
    G --> H[返回文件清单<br/>可预览/下载]
```

### 5.3 关键交互约定（对齐角色管理页）

- 顶部/按钮使用 `v-access="'codegen:list'"` / `'codegen:generate'` 控制显隐。
- 列表用 `NDataTable`，字段表同理；删除/危险操作沿用 `useDialog().warning` 确认。
- 子组件（如预览弹窗）采用 `v-model:open` + `@saved` 通信约定。
- 错误提示统一由 request 拦截器处理，页面 `try/catch` 仅控制 loading。

---

## 6. 方案假设（已与用户锁定，必须遵循）

1. **前端载体**：在 `web-naive` 新增「代码生成」Vue 页面（路径 `frontend/apps/web-naive/src/views/system/code-gen/index.vue`），并作为菜单注册；Thymeleaf **仅**作为后端代码生成用的模板引擎（纯文本渲染，不渲染 UI 页面）。
2. **模板引擎分工**：后端 Java 代码模板用 **Thymeleaf**；前端 Vue 代码模板与「插入菜单/权限的 SQL」模板用 **Freemarker**；后端需同时集成 `spring-boot-starter-thymeleaf` 与 `spring-boot-starter-freemarker`。
3. **输出位置（写入源码树）**：
   - 后端 Java → `src/main/java/io/github/kevin/shellforge/generated/...`（按模块分包）
   - 前端 Vue → `frontend/apps/web-naive/src/views/generated/...`
   - SQL 文件 → `src/main/resources/db/generated/`（或 `SQL/generated/`，架构师定）
4. **代码风格参照**：
   - 后端生成物对齐现有「用户管理」代码风格：`AbstractCrudService<E,D,C,U>` 基类 + `XxxConvertMapper` MapStruct 转换器 + 分层 controller/service/mapper/dto。
   - 前端生成物对齐现有「角色管理」页面代码风格：列表表格 + 搜索 + 新增/编辑抽屉或对话框 + 删除确认。
   - SQL 对齐现有 `V1.4__rbac_operation_permissions.sql` / `SQL/2insert.sql` 插入格式：顶层模块菜单 + 增删改查权限码。

---

## 7. 待确认问题（Open Questions，需架构师/用户拍板）

1. **权限表列名错位（重要）**：`SQL/2insert.sql` 中 `permission` 的 INSERT 列为 `(id, code, name, type, resource, parent_id, sort, icon, status, created_at, updated_at)`，但当前 `Permission` 实体字段为 `code, name, type, menuId(menu_id), sort, status, created_at, updated_at`——`resource`/`parent_id`/`icon` 在实体中不存在；且 `SysMenu` 实体（`sys_menu` 表）独立承载模块→菜单树，`permission.menu_id` FK→`sys_menu.id`。**生成的「顶层模块菜单」究竟写 `sys_menu` 还是 `permission` 的 MODULE 行？INSERT 列名以哪个 schema 为准？** 需架构师确认目标表结构，否则 SQL 模板无法定稿。

2. **生成物是否纳入编译/打包**：`generated/` 的 Java 是否参与主应用编译（Maven 自动扫描），还是仅落盘作脚手架、由开发者手动搬移？影响是否要把目录接入构建配置（关联 P2-4）。

3. **命名推导规则**：表名 → 模块名 / 菜单名 / 路由 path / 前端 component 路径 / 权限码前缀 的推导规则（是否去 `t_` 前缀、`snake_case`→`camelCase` 还是 `kebab-case`、菜单 path 是否挂到某个父模块下）。需给出默认规则并在页面预填。

4. **字段类型 → Java 类型映射规则**：DB 类型（含 `datetime`/`decimal`/`tinyint(1)`/`text`/`json`/`enum` 等）→ Java 类型的默认映射表由谁维护、是否可配置（关联 P1-2）。

5. **重复生成覆盖策略**：同表重复生成时默认跳过已存在文件、还是覆盖、还是报错？是否提供「覆盖」开关（关联 P1-5）。

6. **主键与复合主键处理**：生成 Entity 的 `@TableId` 类型默认 `Long(AUTO)` 还是跟随表主键实际类型？复合主键表是否支持（首版是否明确不支持并提示）？

7. **前端子组件组织方式**：生成的列表页是否拆出 `XxxFormModal.vue`（对齐角色管理），还是内联表单？影响前端模板数量。

8. **菜单初始化方式**：生成的 SQL 是 `INSERT IGNORE` 种子脚本（需手工/迁移执行），还是生成后由后端直接写入 `sys_menu`+`permission` 并热刷新前端路由（运行时，关联 P2-5）？

9. **是否复用 MyBatis-Plus AutoGenerator**：后端 Java 用 Thymeleaf 渲染（不走 MP 引擎），但 Entity/Mapper 的注解是否仍借助 MP；是否需要引入 `mybatis-plus-generator` 仅取元数据，还是完全自研模板（元数据已确认走 `information_schema` 直查）。

10. **SQL 输出目录**：最终用 `src/main/resources/db/generated/` 还是 `SQL/generated/`？需与 Flyway 迁移目录约定一致（避免与 `db/migration/V*` 冲突的文件命名）。
