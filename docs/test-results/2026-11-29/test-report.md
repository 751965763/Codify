# Codify 测试结果报告

- 测试日期：2026-11-29
- 项目目录：`F:\BaiduSyncdisk\workplace\IdeaProjects\Codify`
- 131 环境：`http://192.168.189.131:8090/`
- 本地前端：`http://localhost:5888/`
- 验证方式：Maven Surefire、前端生产构建与类型检查、Xterminal 容器检查、Qoder 内置浏览器 AX 结构快照及网络与控制台检查。
- 2026-11-29 晚间修订复验见第九节，Gitea 学生分支与代码查看复验见第十节，两节结果优先于前文对应项。

## 一、结论

| 项目 | 结果 | 说明 |
| --- | --- | --- |
| 后端完整回归 | 通过 | 98 个测试类，551 项，0 failures，0 errors，1 skipped |
| 后端定向回归 | 通过 | 本轮定向批次 88 项，0 failures，0 errors；完整回归结果已覆盖该批次 |
| JaCoCo 门禁 | 通过 | 本轮定向测试构建未触发覆盖率门禁失败 |
| 前端生产构建 | 通过 | Vite 8.1.5，转换 8882 个模块，生成 `frontend/apps/web-naive/dist.zip` |
| 前端全量类型检查 | 未通过 | 仍有既有类型错误，详见“已知限制”；本轮练习记录与工作台新增类型错误已消除 |
| 131 服务健康 | 通过 | `codify-app`、`codify-mysql`、`codify-nginx`、`codify-sandbox-manager` 均为 Up，站点 HTTP 200 |
| 131 页面结构 | 部分通过 | 20 个当前镜像已注册菜单页标题与主体结构可读取，AX 快照已保存 |
| 131 登录态接口验证 | 未完成 | 浏览器刷新令牌返回 401，多个页面提示“未登录或登录已过期”，不能据此确认业务数据或写操作 |
| 新增前端交互实测 | 未完成 | 内置浏览器不可见，无法进行可靠的指针操作；本地新增代码尚未部署到 131 |
| PNG 页面截图 | 未生成 | Qoder 浏览器视图不可见，截图被宿主校验拦截；未伪造或拼接截图 |

总体判断：后端自动化回归与前端生产构建通过；131 当前部署版本可访问，页面外壳结构可核对。由于浏览器登录态失效、截图视图不可见以及新增代码尚未部署，不能将本次结果表述为“131 全部新增业务功能端到端通过”。

## 二、后端测试

### 完整回归

从 `target/surefire-reports/TEST-*.xml` 汇总：

```text
测试类数量：98
Tests run: 551
Failures: 0
Errors: 0
Skipped: 1
```

定向批次此前结果为 88 项全部通过，随后完整回归仍为 0 failures、0 errors。测试覆盖包括：

- 练习记录学生、教师、超管的数据范围与授权边界。
- 学生不能调用教师搜索接口，无组织非超管按拒绝访问处理。
- 练习评分前的教师权限校验。
- 快照、归档、分享与求助工单的事务边界。
- 工作区 Git 同步和手动快照推送的提交后事件。
- 公共 Service 签名、Controller 权限契约、DTO 分层和事务边界架构规则。
- 请求参数校验、分页上限、Mapper XML 参数绑定和 SQL 聚合查询。

### 构建门禁

- Java 26、Spring Boot 4.1.0。
- Maven Wrapper 测试与 JaCoCo 检查执行成功。
- 未通过关闭测试、降低覆盖率门禁、修改白名单或跳过架构规则来获得通过结果。

## 三、前端检查

### 生产构建

执行包：`@vben/web-naive`。

```text
Vite v8.1.5
转换模块：8882
结果：成功
产物：frontend/apps/web-naive/dist.zip
```

为恢复本地构建，仅对工作区内的 `@vben/vite-config` 与 `@vben/node-utils` 执行了包入口 stub；未修改依赖版本，也未调整生产门禁。

### 类型检查

`pnpm --filter @vben/web-naive typecheck` 仍未全量通过。主要既有问题包括：

- `api/codify/help.ts` 的 `RequestClient.patch` 类型能力缺失。
- `api/request.ts` 响应类型可能为 `null` 或字符串。
- `AssignmentManage.vue` 的快照类型缺少 `storageKey`。
- 部分页面存在未使用导入、分页事件隐式 `any`。
- `share/view.vue`、`SnapshotDiffModal.vue` 的 Monaco 命名空间类型问题。
- `workspace/index.vue` 的 `NDropdown trigger="contextmenu"` 与 Naive UI 类型不兼容。
- dashboard、system 等页面存在既有类型错误。

本轮修改涉及的练习记录、工作台和题目接口类型错误已消除，但不能据此声称全量类型检查通过。

## 四、131 环境检查

通过 Xterminal 的 131 会话检查：

| 容器 | 状态 |
| --- | --- |
| `codify-app` | Up |
| `codify-mysql` | Up |
| `codify-nginx` | Up |
| `codify-sandbox-manager` | Up |

站点入口返回 HTTP 200。未执行重新部署、提交、推送、服务器时钟修改或生产数据库修改。

### 页面结构验证

以下 20 个路由来自 131 当前镜像实际注册的菜单。每个页面均保存了 AX 结构快照；该证据可证明路由、标题和主要界面结构存在，但不能替代登录态下的业务接口与交互验证。

| 序号 | 页面 | 路由 | AX 快照 |
| --- | --- | --- | --- |
| 01 | 我的课程 | `/courses` | [01-courses.txt](ax-snapshots/01-courses.txt) |
| 02 | 课程管理 | `/courses/manage` | [02-courses-manage.txt](ax-snapshots/02-courses-manage.txt) |
| 03 | 章节管理 | `/chapters` | [03-chapters.txt](ax-snapshots/03-chapters.txt) |
| 04 | 上机练习 | `/my-exam` | [04-my-exam.txt](ax-snapshots/04-my-exam.txt) |
| 05 | 数据分析 | `/dashboard/analytics` | [05-dashboard-analytics.txt](ax-snapshots/05-dashboard-analytics.txt) |
| 06 | 工作台 | `/dashboard/workspace` | [06-dashboard-workspace.txt](ax-snapshots/06-dashboard-workspace.txt) |
| 07 | 求助工单 | `/help-requests` | [07-help-requests.txt](ax-snapshots/07-help-requests.txt) |
| 08 | 上机题目管理 | `/exam/questions` | [08-exam-questions.txt](ax-snapshots/08-exam-questions.txt) |
| 09 | 上机考试 | `/exam/list` | [09-exam-list.txt](ax-snapshots/09-exam-list.txt) |
| 10 | 练习记录 | `/exam/records` | [10-exam-records.txt](ax-snapshots/10-exam-records.txt) |
| 11 | 上机任务统计 | `/exam/statistics` | [11-exam-statistics.txt](ax-snapshots/11-exam-statistics.txt) |
| 12 | 用户管理 | `/system/user` | [12-system-user.txt](ax-snapshots/12-system-user.txt) |
| 13 | 角色管理 | `/system/role` | [13-system-role.txt](ax-snapshots/13-system-role.txt) |
| 14 | 权限管理 | `/system/permission` | [14-system-permission.txt](ax-snapshots/14-system-permission.txt) |
| 15 | 组织管理 | `/system/organization` | [15-system-organization.txt](ax-snapshots/15-system-organization.txt) |
| 16 | 水印管理 | `/system/watermark` | [16-system-watermark.txt](ax-snapshots/16-system-watermark.txt) |
| 17 | 代码生成 | `/system/code-gen` | [17-system-code-gen.txt](ax-snapshots/17-system-code-gen.txt) |
| 18 | 菜单管理 | `/system/menu` | [18-system-menu.txt](ax-snapshots/18-system-menu.txt) |
| 19 | 操作日志 | `/system/operation-log` | [19-system-operation-log.txt](ax-snapshots/19-system-operation-log.txt) |
| 20 | 平台监控 | `/admin/metrics` | [20-admin-metrics.txt](ax-snapshots/20-admin-metrics.txt) |

本地登录页结构快照：[00-local-login.txt](ax-snapshots/00-local-login.txt)。快照显示登录标题、说明、账号密码输入、滑块提示、记住账号、登录按钮和安全提示；登录动作本身未完成。

### 网络与控制台结果

- 20 个 131 页面均观察到 `POST /api/v1/auth/refresh` 返回 401。
- 控制台出现 `Failed to load resource: the server responded with a status of 401`。
- 数据分析和工作台等页面出现 `Error: 未登录或登录已过期`。
- `arms-rum-browser.js` 出现文本为 `Object` 的错误；现有证据不足以将其归因于本次代码修改。
- SPA 单页导航的控制台历史存在累积，因此后续页面快照可能同时包含之前页面的错误。401 和登录过期提示是本次明确观察到的阻断项。
- 练习记录等页面显示“无数据”时伴随登录过期提示，不能将其解释为真实业务数据为空。

页面结果结构化摘要见 [page-validation.json](page-validation.json)。

### 当前镜像未注册的路由

以下本地新增路由直接访问返回 404：

```text
/cards
/cards/study
/cards/knowledge-points
/dashboard/teacher-stats
/system/ai-config
/rank
/exam/manage
/exam/files
/hosts
/hosts/quick-command
/terminal-manage
```

这是本地新增菜单尚未部署到 131 的结果，不属于已部署页面功能失败。未为了测试而重新部署。

## 五、新增功能验证矩阵

| 功能 | 后端自动化 | 本地前端构建 | 131 端到端实测 | 说明 |
| --- | --- | --- | --- | --- |
| 登录与登录后选课 | 既有登录测试通过 | 通过 | 未完成 | 本地仅保存登录页结构快照 |
| 上机题目管理 | 权限与查询测试通过 | 通过 | 仅结构验证 | 登录态失效，未验证增删改 |
| 按章节及进度解锁 | 查询与访问范围测试通过 | 通过 | 未完成 | 需登录学生账号并准备章节数据 |
| 练习进入在线编辑器 | 快照与记录契约测试通过 | 通过 | 未完成 | 新增代码尚未部署 |
| 题目内容抽屉 | 无独立自动化断言 | 通过 | 未完成 | 需浏览器指针交互验证 |
| 提交并关闭 | 提交与授权测试通过 | 通过 | 未完成 | 需登录态及实际工作区 |
| 查看已提交代码和文件 | 快照读取与范围测试通过 | 通过 | 未完成 | 回看模式已改为不请求本人工作区信息 |
| 学生撤回与再次修改 | 撤回与归属测试通过 | 通过 | 未完成 | 需登录学生账号 |
| 学生删除记录 | 删除与归属测试通过 | 通过 | 未完成 | 属写操作，未在 131 执行 |
| 教师评分 | 评分权限测试通过 | 通过 | 未完成 | 需登录教师账号 |
| 按组织、章节统计 | 聚合与权限测试通过 | 通过 | 仅结构验证 | 未核对登录态真实统计值 |
| Gitea 版本管理 | Git 与同步边界测试通过 | 通过 | 未完成 | 未在 131 触发推送或修改远端仓库 |

## 六、已修复的代码问题

本轮实现和修复主要包括：

- 练习课程下拉在首屏加载。
- 练习记录分页参数由 `page` 修正为 `current`，题目筛选上限修正为 100。
- 学生记录页仅在拥有教师调整权限时加载教师筛选选项。
- 工作台识别 `recordId`、`questionId`、`review`、`fullscreen` 路由参数。
- 练习模式增加提交并关闭、题目内容抽屉；回看模式使用冻结快照并只读。
- 回看模式直接读取提交快照文件和内容，避免被学生工作区归属校验拒绝。
- 回看模式禁止保存和离线队列重放。
- Monaco 初始化绑定已打开文件模型，修复首次打开工作区编辑器空白。
- 提交前清理待执行自动保存并等待进行中的保存，避免快照遗漏未保存内容。
- 后端授权、事务边界、Service 公共签名、分页上限和复杂 SQL 聚合按 `docs/backend-development-rules.md` 治理。

## 七、截图状态

截图目录：[screenshots/](screenshots/)。

本次未生成 PNG 文件。两次截图尝试均返回：

```text
NATIVE_BROWSER_VIEWPORT_UNAVAILABLE
The selected Browser tab did not become visible.
Open this conversation's Browser and retry activation.
```

结构快照可以在浏览器面板不可见时读取，因此已保存 21 个 AX 文本证据；它们不是图片，也不应被称为截图。详细说明见 [screenshots/README.txt](screenshots/README.txt)。

## 八、后续验证条件

要在获得明确部署授权后完成端到端验收，至少需要：

1. 将本地构建部署到 131，并确认新增菜单已注册。
2. 在内置浏览器中保持面板可见，重新完成管理员、教师、学生登录。
3. 使用测试课程、章节、题目和工作区数据验证章节解锁、练习、提交、回看、撤回、再次修改、删除及评分。
4. 核对按组织、章节统计值与数据库聚合口径。
5. 在授权范围内验证 Gitea 仓库同步和版本回看。
6. 重新生成 PNG 截图，并复核控制台和接口错误。

在完成上述条件前，本报告保持“自动化通过、页面结构可验证、端到端未完成”的结论。

## 九、新增题目失败修复与作业管理拆分复验

复验日期：2026-11-29 晚间。

### 9.1 新增题目失败根因

131 应用日志确认失败原因为：

```text
java.sql.SQLSyntaxErrorException: Unknown column 'name' in 'field list'
```

实体、创建请求、DTO 与 Mapper 投影均引用 `exam_question.name`，但 V1 建表和 V11 增量迁移均未补齐该列。新增 `V12__exam_question_name.sql`，在 `title` 后增加可空的 `VARCHAR(256)` 名称列；历史数据允许为空，新题目名称由创建请求校验。创建请求同时补齐题目要求、名称、难度、分值、建议时长和可见范围校验。

### 9.2 作业管理拆分

- 课程管理页面已移除新增作业与作业展示区域，保留课程、班级和选课名单功能。
- 新增独立作业管理页面，按课程切换并重新挂载原作业组件。
- 原作业新增、修改、删除、提交列表、成绩评语、归档下载和多次提交版本对比功能均保留。
- `DataInitializer` 与 `V13__assignment_manage_menu.sql` 幂等注册 `/assignments/manage` 菜单、菜单权限和角色授权。
- 作业新增、修改、删除和成绩登记的审计菜单名称调整为“作业管理”。

### 9.3 自动化结果

| 检查 | 结果 | 证据 |
| --- | --- | --- |
| 后端完整回归 | 通过 | 98 个测试类，547 项，0 failures，0 errors，1 skipped |
| JaCoCo 门禁 | 通过 | `mvn verify` 完成 report 与 check，All coverage checks have been met |
| 题目创建与迁移契约 | 通过 | 名称持久化、组织关联、请求校验、V12 与 V13 契约测试通过 |
| 章节解锁 SQL | 通过 | 补回空章节过滤，避免空章节阻断后续章节解锁 |
| 前端生产构建 | 通过 | Vite 8.1.5，8884 个模块，生成 `frontend/apps/web-naive/dist.zip` |
| 前端全量类型检查 | 未通过 | 仍有 39 项既有错误；作业组件、新作业管理页和课程管理页无新增错误 |
| 差异空白检查 | 通过 | `git diff --check` 未发现本次修订空白错误 |

前端构建产物 ZIP 为 5528513 字节。未关闭测试、降低覆盖率门禁、修改白名单或跳过架构规则。

### 9.4 环境验证边界

- V12 与 V13 尚未在真实 MySQL 上执行。
- 本轮代码尚未部署到 131，新增题目修复与 `/assignments/manage` 菜单在 131 端到端仍未生效。
- 未执行提交、推送、重新部署、服务器时钟修改或生产数据库修改。
- 未生成新的 PNG 截图，未将 AX 文本结构快照称为截图。

因此，本轮结论为“两项代码修订完成，本地自动化与前端构建通过；131 部署、迁移和登录态端到端验收未完成”。

## 十、Gitea 学生分支与代码查看复验

复验日期：2026-11-29 晚间。

### 10.1 已实现功能

- 作业管理卡片新增“Gitea 分支”入口，提交记录按学生 ID 聚合，每组可直达对应学生分支。
- 学生 ID 直接作为 Gitea 用户名，作业分支继续使用 `a{assignmentId}-u{studentId}` 命名。
- 分支抽屉展示学生、Gitea 用户名、分支名、最新提交 ID、文件路径和只读代码内容。
- 仅任课教师或超级管理员可访问，且分支必须属于当前作业并对应确有提交记录的学生。
- 文件路径必须存在于当前分支提交树，拒绝路径穿越、非法对象 ID、不完整文件树和跨分支 blob 替换。
- 二进制文件给出提示，超过 2 MB 的文件不直接预览；Gitea 未启用、无分支和空文件树均有明确状态。
- 切换学生分支或文件时清空旧 Monaco 模型，避免显示上一个分支的代码。

新增只读接口：

```text
GET /api/v1/assignments/{assignmentId}/gitea/branches
GET /api/v1/assignments/{assignmentId}/gitea/tree?branch=...
GET /api/v1/assignments/{assignmentId}/gitea/file?branch=...&path=...
```

三个接口均要求 `edu:submission:list` 权限，并在访问 Gitea 前完成数据库授权和数据范围校验。Gitea 管理员令牌只用于服务端请求头，不返回前端。

### 10.2 自动化与构建结果

| 检查 | 结果 | 证据 |
| --- | --- | --- |
| Java 主源码编译 | 通过 | 488 个主源码文件编译成功 |
| Gitea 聚焦回归 | 通过 | 92 项，0 failures，0 errors |
| 除两个既有阻断项外的完整后端回归 | 通过 | 99 个测试类，562 项，0 failures，0 errors，1 skipped |
| JaCoCo 覆盖率门禁 | 通过 | 行覆盖率 34.47%，分支覆盖率 25.89%，均达到项目门禁 |
| 前端生产构建 | 通过 | Vite 8.1.5，8886 个模块，生成 `frontend/apps/web-naive/dist.zip` |
| 前端全量类型检查 | 未通过 | 仍有 40 项既有错误；本次 Gitea 浏览器、作业组件和接口文件无类型错误 |
| 功能文件空白与冲突标记检查 | 通过 | 检查 16 个相关文件，0 个问题 |
| 本地浏览器登录页结构 | 通过 | AX 结构可读取，未观察到控制台错误或失败请求 |
| Gitea 分支抽屉真实端到端 | 未完成 | 本地未登录，且没有可用的本地 Gitea 业务数据 |

### 10.3 既有阻断项

- `CourseServiceImplTest` 仍使用 4 参数构造器，而当前 `CourseServiceImpl` 需要 5 参数，标准 Maven 测试编译因此失败。该问题与本次 Gitea 功能无关，未修改无关课程服务文件。
- `LayeringArchTest.mapperMustNotDependOnWebLayer` 仍报告 `CourseOrgMapper.selectOrgsByCourse` 返回 `CourseOrgDTO` 的分层违规。该问题与本次 Gitea 功能无关，未调整架构规则或白名单。
- 为完成其余回归，仅编译并运行了排除上述两项的测试；没有合并旧 JaCoCo 数据、关闭测试、降低门禁或修改白名单。

### 10.4 环境验证边界

- 本轮代码尚未部署到 131，未执行生产数据库迁移。
- 本地浏览器只验证了登录页结构，未在真实登录态下打开作业管理和 Gitea 分支抽屉，不能将 AX 文本称为截图。
- 未执行提交、推送、重新部署、服务器时钟修改或生产数据库修改。
