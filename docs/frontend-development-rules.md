# Codify 前端开发规则与持续治理

> 版本：V1（2026-12-15）
> 适用范围：`frontend/apps/web-naive/src` 业务代码、`src/main/resources/templates/codegen/*.vue.ftl` / `*.ts.ftl` 前端代码生成模板、前端测试与 CI。
> 事实基线：Vue 3.5.40、TypeScript 6.0.3（strict）、Vite 8.1.5、vue-vben-admin 5.7.0（`@vben/web-naive`）、Naive UI 2.44.1、Pinia 4.0.2、vue-router 5.2.0、pnpm 11、Node 24.16.0、Vitest 4.1.10（happy-dom）。
> 强制机制目标：oxlint、oxfmt、eslint、stylelint、`vue-tsc --noEmit`、`vite build`、Vitest 单测与 GitHub Actions 共同执行（当前 CI 仅执行 typecheck 与 build，差距见附录 A）。

## 1. 总原则

1. 依赖方向为 `views（页面/业务组件） → api（接口模块） → api/request.ts（统一请求客户端）`；`store` 只存跨页面/跨组件共享状态；`utils` 只放无副作用或纯工具函数；`codify/` 放编辑器等重型能力引导。
2. 前端权限只是交互体验层，**不作为安全边界**；后端返回 401/403 时前端必须按登录态过期或无权处理，不得自行放行或吞掉。
3. 默认安全拒绝：不可信内容（Markdown、附件、用户输入、URL 参数）一律按不可信处理；凭据不落前端持久化存储、不进 URL、不进日志。
4. 中文单语界面：业务页面文案直接使用中文，不新增多语资源；框架外壳文案沿用 `$t`。
5. P0 红线必须由可执行检查守护（lint、类型检查、CI、单测），不能只依赖文档和评审自觉。
6. 代码生成器只产出初稿；生成物必须人工审查、补齐类型与交互细节后才能交付。

| 级别 | 含义 | 违反后果 |
| --- | --- | --- |
| P0 | 安全与架构红线 | CI 失败，禁止合并 |
| P1 | 工程质量强制要求 | 合并前修复 |
| P2 | 推荐实践 | 偏离时在变更说明中记录理由 |

## 2. 当前架构事实

| 事项 | 当前位置 | 约束 |
| --- | --- | --- |
| 工程形态 | `frontend/` 为 pnpm + turbo monorepo；唯一业务应用为 `frontend/apps/web-naive` | 业务改动只落到 `apps/web-naive`；`packages/`、`internal/` 为 Vben 框架与 lint 配置，非必要不修改 |
| 路径别名 | `#/*` → `apps/web-naive/src/*` | 跨目录引用统一使用 `#/`，同目录相对引用只限 `./components/*` 与 `./index` |
| UI 库 | Naive UI 2.44.1；`src/preload-naive.ts` 全局注册常用组件与样式预加载 | 业务页面直接使用 `<n-button>` 等全局组件；反馈统一用 `useMessage()` / `useDialog()` |
| 请求客户端 | `src/api/request.ts` 导出 `requestClient` 与 `baseRequestClient` | `baseURL = VITE_GLOB_API_URL`（默认 `/api`）；成功码 `code === 0`；`responseReturn: 'data'` 直接返回业务数据 |
| 认证模型 | Sa-Token JWT：30 分钟访问令牌仅存 Pinia 内存（`useAccessStore().accessToken`）；刷新令牌为 HttpOnly Cookie | 禁止把 `accessToken` 写入 localStorage/sessionStorage/URL 查询串；页面刷新由 `router/guard.ts` 静默刷新续期 |
| 请求拦截链 | Bearer 注入、`Accept-Language`、成功码解包、401 自动刷新、统一错误提示 | 业务代码不重复写 token 头与错误弹窗；二进制/流式响应单独封装并复用刷新逻辑 |
| 路由与菜单 | `preferences.app.accessMode = 'backend'`；`src/router/access.ts` 将 `/api/menu` 菜单转换为路由，`import.meta.glob('../views/**/*.vue')` 解析组件 | 业务菜单不在前端硬编码；`src/router/routes/modules/codify.ts` 只保留后端菜单不存在的详情页/隐藏页（工作台、考试作答、终端、分享、消息中心、练习） |
| 权限控制 | 菜单可见性由后端 `sys_menu` 与权限码控制；按钮使用 `v-access="'资源:动作'"` 指令（渲染函数用 `resolveDirective('access')`） | 权限码必须与后端 `@SaCheckPermission` 一致；不按角色名写死按钮逻辑 |
| 状态管理 | Pinia setup store，位于 `src/store/`；`store/index.ts` 统一导出 | 跨页面状态（当前课程、消息、终端设置等）入 store；页面私有状态留在组件内 |
| 国际化 | `src/locales` 仅保留框架外壳中英文资源；`main.ts` 强制回落到 `zh-CN` 并关闭语言切换 | 新增业务页面不引入新语言包；业务文案直接用中文 |
| 样式 | Tailwind 原子类（Vben 内置） + `src/styles/codify.css`；主题色 CSS 变量 `--codify-primary-color`；Naive UI 主题由 preferences 驱动 | 组件优先使用原子类与 `scoped` 样式；禁止覆盖全局组件样式造成串页 |
| 全屏工作台 | `views/codify/workspace/index.vue` 以 `?fullscreen=1` 开启，根节点 `position:fixed; inset:0; z-index:900` | 该层级必须高于 Vben 布局外壳（约 200~210）且低于 Naive UI 弹层（默认约 2000），不得随意调整 |
| 编辑器 | `src/codify/editor/monaco.ts` 通过 Vite `?worker` 本地打包 Monaco worker 与 Emmet，不依赖 CDN | Monaco 实例、模型、worker 与预览 iframe 离开页面时必须释放 |
| 终端 | `src/api/codify/ws.ts` 封装 SSH WebSocket；路径 `/ws/ssh/{hostId}` 与 `/ws/ssh/adhoc` | 只通过封装创建连接；组件卸载/切换主机时必须 `close()` 并清理定时器 |
| API 模块 | 业务接口 `src/api/codify/*.ts`，系统管理接口 `src/api/system/*.ts`，框架核心 `src/api/core/*.ts` | 路径相对于 `/api`，与后端 Controller 前缀一致（含 `/v1` 时保留）；DTO 类型与接口函数同文件导出 |
| 分页契约 | 后端 `PageResult<T>`：`records/total/current/size/pages`；当前前端类型定义在 `src/api/system/user.ts` | 分页 `size` 不超过 100；新代码逐步改为引用统一分页类型（见附录 A-10） |
| 表格/表单组件 | Naive UI `n-data-table`、`n-form`、`n-modal`/`n-drawer`；列表页拆分 `index.vue` + `<Pascal>FormModal.vue` / 抽屉组件 | 列表页只负责查询、分页、删除；表单校验与提交放弹窗/抽屉子组件，通过 `v-model:open` 与 `@saved` 通信 |
| 文件命名 | 页面入口 `views/<domain>/<page>/index.vue`；组件 PascalCase（如 `MarkdownView.vue`） | 新增文件统一 PascalCase 组件 + 小写目录；历史 `host/list.vue`、`host/form-modal.vue` 等 kebab 命名不再扩散 |
| 构建与检查 | `pnpm --filter @vben/web-naive typecheck`、`build`；根目录 `oxlint` / `oxfmt` / `eslint` / `stylelint`；`lefthook.yml` 在 pre-commit 执行 lint 与 `pnpm check:type` | 提交前必须通过 hooks；CI 目前只跑 typecheck + build，单测与 lint 门禁待补齐 |
| 前端单测 | `frontend/vitest.config.ts`（happy-dom）；已有 `src/api/**/__tests__/*.spec.ts` 与 `workspace/components/__tests__/SnapshotPanel.spec.ts` | 新 API 封装、WebSocket 逻辑、store、关键工具函数必须补 Vitest 单测 |
| 代码生成 | 后端 `CodeGenerator` 输出 `views/system/{kebab}/index.vue`、`{Pascal}FormModal.vue`、`src/api/system/{kebab}.ts` | 模板必须遵守本规则；`overwrite=false`，禁止批量覆盖手写代码 |
| 环境变量 | `.env`（标题/命名空间/存储密钥）、`.env.development`（端口 5888、`VITE_GLOB_API_URL=/api`、mock 开关）、`.env.production`（hash 路由、归档开关） | 只放非敏感前端配置；任何密钥/口令/统计 ID 不得硬编码进源码或提交到仓库 |

## 3. P0 红线

1. **XSS 防护**：任何渲染 Markdown/富文本到 HTML 的场景，必须经过 `src/utils/markdown.ts` 的 `sanitizeHtml`/`renderMarkdown` 白名单净化后再绑定 `v-html`；禁止把 `marked.parse` 结果直接写入 `v-html` 或 `innerHTML`。业务代码禁止新增 `v-html`，确需使用时必须在组件内注释说明净化来源并通过 lint 审查。
2. **禁止绕过统一请求客户端**：业务请求必须通过 `requestClient` / `baseRequestClient` 或 `src/api` 模块发起；禁止在 `views` 或组件中直接 `fetch`/`XMLHttpRequest`/`axios`。文件下载、流式导出、`keepalive` 释放请求等特殊场景必须抽象为 `src/api` 下的统一 helper，复用 Bearer 注入、401 刷新与错误处理。
3. **凭据不外泄**：禁止把访问令牌写入 localStorage/sessionStorage、URL 查询串（WebSocket 握手沿用后端现有 query 约定除外，且不得记录日志）、页面文案或控制台；禁止在源码、`.env` 或测试中硬编码生产密钥/口令/第三方统计 ID。
4. **严格类型**：新增/修改代码禁止 `as any`、`: any`、`@ts-ignore`、`@ts-nocheck`、`@ts-expect-error` 规避类型检查；后端返回结构必须在 `src/api` 中声明接口/类型；类型错误不得用 `null as any` 等手段绕过。
5. **权限不越权**：受权限控制的按钮/入口必须声明 `v-access` 或等价权限判断，权限码必须与后端一致；不得仅靠隐藏按钮代替后端鉴权，也不得在无权时调用受保护写接口。
6. **不可信内容隔离**：用户代码/页面预览必须放在独立源或 `sandbox` 且**不含 `allow-same-origin`** 的 iframe 中运行；`window.open` 必须带 `noopener`（第三方或用户内容场景加 `noreferrer`）；禁止用 `document.write`/`eval`/`new Function` 执行用户内容。
7. **路由唯一注册**：后端菜单已生成的业务路由禁止在 `router/routes/modules/codify.ts` 再注册静态副本；静态路由只登记后端菜单不存在的详情/隐藏页，避免同一 path 双注册与 KeepAlive 串页。
8. **资源释放**：组件/页面卸载时必须清理定时器、事件监听、WebSocket、Monaco 模型与 object URL；全屏工作台 `keepAlive` 必须为 `false`。
9. **第三方脚本零默认引入**：禁止在 `index.html` 或源码中默认加载外部统计/广告/字体脚本；如需接入必须经安全评审并更新 CSP。

## 4. 目录与模块边界

```
apps/web-naive/src/
├── adapter/        # Naive UI / 表单 / 表格适配，框架级改动需评审
├── api/
│   ├── core/       # 登录、刷新、用户信息、权限码、菜单等核心接口
│   ├── codify/     # 教学业务接口（主机、课程、考试、工作区、求助等）
│   ├── system/     # 系统管理接口（用户、角色、权限、组织、卡片等）
│   ├── request.ts  # 统一请求客户端与拦截器
│   └── index.ts    # 仅统一导出 core
├── codify/         # 业务域能力引导（editor/monaco.ts 等）
├── components/     # 跨页面复用的业务通用组件（GlobalCourseSelect、MessageBell）
├── layouts/        # 布局壳（basic、auth、terminal-blank 等）
├── router/         # 路由表、菜单转换、路由守卫
├── store/          # Pinia setup stores（auth、course、message 等）
├── styles/         # 全局业务样式（codify.css）
├── utils/          # Markdown、导出、水印、图片上传、Office 预览等纯工具
└── views/
    ├── _core/      # 框架登录/异常/个人页
    ├── codify/     # 教学业务页面与业务组件
    ├── system/     # 系统管理与课程基础数据页面
    └── dashboard/  # 工作台看板
```

1. `views` 不得直接 `import` 其他页面内部组件；跨页面复用组件上移 `components/`，业务域内复用放 `views/<domain>/components/`。
2. `api` 模块不得导入 `views`、`store`、Vue 组件；仅依赖 `requestClient`、类型定义与纯工具。
3. `utils` 不得依赖 Pinia、路由或 Naive UI 全局状态；需要状态的能力放 `store` 或 `views`。
4. 重型依赖（`monaco-editor`、`@xterm/xterm`、`xlsx`、`docx-preview`、`marked` 等）按需加载或按页面懒加载，禁止提升到应用入口同步加载。

## 5. API 与类型

1. 每个业务域一个接口文件，文件名为 kebab-case（如 `course-template.ts`、`exam-record.ts`），与后端资源路径语义一致。
2. 文件内同时导出 DTO 类型与调用方法；推荐统一使用 `export namespace XxxApi { ... }` + `export const xxxApi = { ... }`（存量 `constObj` / 独立函数写法逐步收敛，不在同一文件混用多种风格）。
3. 路径写相对于 `/api` 的完整路径：
   - 后端为 `/api/v1/**` 时必须写 `/v1/**`；
   - 后端为 `/api/**` 时写 `/**`；
   - 路径参数使用模板字符串，查询参数统一 `{ params }`，请求体作为第二参数。
4. 返回类型必须显式声明泛型（`requestClient.get<FooDTO[]>(...)`），禁止无类型默认 `any`；分页接口返回 `PageResult<T>`。
5. 上传使用 `FormData`；二进制下载/流式导出封装为返回 `Blob` 的 API 方法，由调用方统一触发浏览器下载与 object URL 回收。
6. 禁止在 API 模块内做业务状态更新、弹窗提示或路由跳转；错误统一交给请求拦截器，调用方仅在需要回滚/恢复 UI 状态时 `catch`。
7. `PageResult<T>` 等跨模块公共类型应位于统一类型模块；新代码不得新增对 `src/api/system/user.ts` 的隐式依赖。
8. DTO 字段命名与后端 JSON 保持一致（camelCase）；可选字段显式标记 `?`，不要把“未传”与“空串/0”混为一谈。

## 6. 请求、认证与安全

1. 认证态：
   - 访问令牌只保存在 Pinia 内存态；登录成功、刷新成功由 `useAuthStore` / `request.ts` 统一写入；
   - 刷新令牌走 HttpOnly Cookie，由 `baseRequestClient` 发起 `/v1/auth/refresh`，**不要**把 `{ withCredentials: true }` 当作请求体传入，应作为第三个 `config` 参数或依赖同源凭据；
   - 刷新/登出接口不要经过自动重试拦截链，避免递归刷新。
2. 401/403 处理：401 由统一拦截器尝试一次静默刷新，失败后清理登录态并跳转登录页；403 只提示无权限，不得重试或静默降级为公开数据。
3. 请求头由拦截器统一注入 `Authorization: Bearer <token>` 与 `Accept-Language`；业务代码不得手写 token。
4. 超时：普通请求使用默认超时；容器申请/大批量导入等长耗时接口必须显式设置合理超时并给出加载态。
5. 错误提示：
   - 拦截器已提示的错误，调用方 `catch` 中不要重复 `message.error`；
   - 仅做本地 UI 恢复（关闭 loading、回滚表单值）；
   - 用户可读错误使用中文，不展示后端堆栈或内部异常类名。
6. 文件预览/渲染：
   - Markdown 统一 `renderMarkdown`；
   - 附件预览的 HTML/Markdown 必须放入 `sandbox`（无脚本权限）iframe 或经白名单净化；
   - Office/表格渲染结果插入 `v-html` 前必须确认库已转义纯文本；
   - 所有 `URL.createObjectURL` 使用后必须 `revokeObjectURL`。
7. 前端不得保存明文密码、SSH 私钥/口令、AI API Key 等敏感信息；临时凭据只在表单组件内存态存在，提交后清空。

## 7. 路由、菜单与权限

1. 业务菜单与权限由后端 `/api/menu`（`SysMenu`）驱动；前端 `transformMenuNodes` 只做结构与组件路径转换，不硬编码业务菜单。
2. 新增后端菜单时必须在 `DataInitializer` / 新 Flyway 迁移中维护 `component` 路径，且前端存在对应 `views/<component>.vue`。
3. `router/routes/modules/codify.ts` 只允许登记：
   - 后端菜单不存在的详情页/隐藏页（如 `/workspace/:workspaceId`、`/exam-taking/:examId`、`/terminal/:hostId`、`/s/:code`）；
   - 对应组件必须声明与路由 `name` 一致的 `defineOptions({ name })`（KeepAlive 缓存键）。
4. 权限指令：
   - 模板使用 `v-access="'资源:动作'"`；
   - 渲染函数中通过 `resolveDirective('access')` + `withDirectives` 使用同一权限码；
   - 权限码与后端 `@SaCheckPermission` 保持完全一致。
5. 菜单重名/路径冲突优先排查后端 `sys_menu` 种子与 `transformMenuNodes` 映射，不在前端做兜底特判（终端、全屏工作台等历史特判除外）。
6. 进入实验/编程工作台必须在新标签页全屏打开（路由携带 `?fullscreen=1`），不得在原框架内嵌套打开。
7. 登录守卫：
   - 未登录访问非白名单页面时先尝试一次静默刷新，失败再带 `redirect` 跳登录；
   - `redirect` 参数必须 `encodeURIComponent` 传递、解码后跳转，禁止开放重定向到站外地址；
   - 守卫内禁止写死业务页面路径。

## 8. 页面与组件规范

1. 页面入口使用 `<script setup lang="ts">`，第一行（或脚本顶部）通过 `defineOptions({ name: 'PascalCase' })` 声明组件名；路由页面名称与路由 `name` 一致。
2. 页面头部统一使用 `views/codify/components/PageHeader.vue`（标题 18px + 说明 + 右侧操作插槽），不在页面内自定义标题字号；工具型页面（统计、文件、题目）优先使用“头部 + 筛选条 + 内容卡片”的结构。
3. 列表页职责：查询条件、分页、加载态、空态、删除确认、导出；表单新增/编辑拆到独立弹窗/抽屉组件。
4. 弹窗/抽屉通信约定：
   - `props.open` 控制显隐，`emit('update:open', false)` 关闭；
   - 编辑对象通过 props 传入（`null` 表示新增）；
   - 保存成功 `emit('saved')` 由父组件刷新列表；
   - 关闭后重置校验与表单状态，提交过程中禁用按钮防止重复提交。
5. 表单：
   - 使用 `n-form` + `n-form-item` + 规则校验；
   - 字符串提交前 `trim`，必填项给出中文提示；
   - 下拉选项优先从接口或常量获取，不在模板中散落魔法值；
   - 弹窗宽度、按钮文案、确认交互保持 Naive UI 风格统一。
6. Provide/Inject、事件总线：
   - 跨层级传值优先 props/emit 或 Pinia；
   - 全局事件（如 `window` 自定义事件）必须命名 `codify:*` 前缀，并在 `onBeforeUnmount` 移除监听。
7. 样式：
   - 组件样式加 `scoped`；
   - 原子类用于布局与间距（`p-4`、`flex`、`gap-3`、`mb-4`）；
   - 主题色使用 CSS 变量 `var(--codify-primary-color)`；
   - 工作台全屏容器层级固定 900，Naive UI 弹层使用默认层级，不得用极高 `z-index` 覆盖弹窗。
8. 文本与日期：
   - 业务文案中文；状态展示使用常量映射（如启用/禁用、考试状态）；
   - 日期统一用 `dayjs` 格式化，接口原样保存 ISO 字符串。
9. 大文件控制：单文件超过约 500 行应拆分业务组件/组合式函数；超过 800 行视为需要登记的维护债（当前 5 个页面超过 1000 行，见附录 A-14）。

## 9. 状态管理与数据流

1. Store 使用 Pinia setup 风格（`defineStore('name', () => {...})`），导出必要的 state/computed/action。
2. 只把真正跨页面共享的数据放入 store（登录态、当前课程、消息未读数、终端设置等）；接口数据默认放页面内。
3. 组件内通过 store 修改状态必须调用 action，禁止直接改其他 store 的 state。
4. 登出/切换用户时必须调用 `resetAllStores()` 并清理本应用自定义 store 的定时器与订阅。
5. 持久化偏好使用 `@vben/preferences` 或异步存储，不得把敏感数据写入持久化存储。

## 10. 性能与资源清理

1. 路由组件懒加载（`() => import('#/views/...')`）；重依赖按需 `import()`。
2. 长列表使用分页/远程分页，`size` 不超过 100；避免在模板中做重计算，使用 `computed`。
3. 定时器、事件监听、WebSocket、Monaco、object URL、iframe 必须在 `onBeforeUnmount` / `onBeforeRouteLeave` 中释放；工作区路由切换需清空旧工作区状态与模型。
4. 搜索输入防抖；避免 watch 嵌套和无条件全量刷新。
5. 保持 `keepAlive: false` 的页面（工作台、分享页）不参与缓存；需要缓存的列表页在路由 meta 显式声明。

## 11. 测试与 CI 门禁

1. 测试框架：Vitest + happy-dom，配置位于 `frontend/vitest.config.ts`；测试文件与被测模块同目录 `__tests__/*.spec.ts`。
2. 必须覆盖：
   - 新增/修改的 API 封装（请求路径、参数、响应解包、错误路径）；
   - WebSocket 建连与消息协议；
   - store 的登录/刷新/重置逻辑；
   - 关键工具函数（Markdown 净化、导出、路径处理）；
   - 复杂业务组件的核心交互。
3. PR 合并前必须通过：
   - `pnpm --filter @vben/web-naive typecheck`
   - `pnpm --filter @vben/web-naive build`
   - `pnpm exec oxlint` / `pnpm exec eslint` / `pnpm exec stylelint`
   - `pnpm test:unit`（当前 CI 未执行，补齐前需在提交说明中声明；规则生效后作为必过项）
4. 禁止通过删除断言、关闭 lint 规则、`eslint-disable` 批量屏蔽、修改 tsconfig 放宽 strict 来获得绿灯；单点确需屏蔽必须写明原因。
5. 禁止提交构建产物、临时日志、`tsc-*.txt`、`dist.zip`、验证脚本等；本地验证结果只留在 CI/本地产物目录。
6. 新功能/缺陷修复需补充对应单测；缺陷修复先写可复现用例再修实现。
7. 本地开发验证不依赖外网 CDN；离线场景（内网/断网）必须可用。

## 12. 代码生成前端模板

1. 模板位置：`src/main/resources/templates/codegen/index.vue.ftl`、`formModal.vue.ftl`、`api.ts.ftl`；生成路径固定为 `views/system/{kebab}/index.vue`、`{Pascal}FormModal.vue`、`src/api/system/{kebab}.ts`。
2. 生成代码必须满足本规则：
   - `<script setup lang="ts">` + `defineOptions({ name })`；
   - 列表/弹窗职责拆分与 `v-model:open`、`@saved` 通信；
   - 权限码与后端模板一致（`{prefix}:list/add/update/delete`）；
   - 分页参数默认 `size <= 100`，表单校验启用；
   - 用户可控文本在模板渲染前经 `esc.jsString` / `esc.htmlText` / `esc.lineComment` 转义。
3. 修改模板后必须运行后端 `CodeGeneratorTest`、`CodegenGovernanceTest`、`CodegenCompilationTest`，并在 `web-naive` 执行类型检查抽查生成物。
4. `overwrite=false` 为默认；禁止为了覆盖手工修改而批量开启覆盖。
5. 生成物落盘后人工审查：补齐类型、错误与空态、加载态、权限、i18n/文案、样式一致性与测试，再提交。

## 13. 标准作业与完工定义

1. 先对齐后端接口契约（路径、请求/响应 DTO、权限码、分页字段），必要时同步更新 `src/api` 类型。
2. 实现 API 模块与类型；实现页面与弹窗/子组件；接入权限指令与路由（如为详情/隐藏页）。
3. 按规则处理加载态、错误态、空态、超时、重复提交、不可信内容净化与资源释放。
4. 补充 Vitest 单测与必要的类型/接口测试。
5. 本地运行 `oxlint`、`eslint`、`stylelint`、`typecheck`、`build`、`test:unit`；涉及界面改动需在浏览器实测关键路径。
6. 记录未修复的技术债与偏离理由；禁止把“类型检查通过”当作功能验收完成。
7. 仅在批准后提交、推送或部署；不得提交临时文件、密钥或未经审查的第三方脚本。

## 附录 A：基线审阅发现（2026-12-15，待治理）

> 下表为编写本规则时对当前工作区的审阅结论，用于持续治理跟踪；修复后请同步更新或移除。

| 编号 | 级别 | 位置 | 问题 |
| --- | --- | --- | --- |
| A-1 | P0 | `views/codify/components/QuestionPane.vue:36,89`；`views/system/card/index.vue:96,105,900,1044`；`views/system/card/study.vue:232,554`；`views/system/card/LearningDrawer.vue:70,284`；`views/codify/exam-question/index.vue:343,1017` | `marked.parse` 输出未经 `sanitizeHtml` 直接 `v-html`，存在存储型 XSS 风险 |
| A-2 | P0 | `router/guard.ts:148`；`store/auth.ts:11-13`；`router/access.ts:95,268` 等 | 使用 `null as any`、`window as any`、大量 `any` 绕过 strict 类型检查 |
| A-3 | P1 | `api/core/auth.ts:36-38,53-57` | `refreshTokenApi`/`logoutApi` 把 `{ withCredentials: true }` 作为请求体而非 axios config 传入，跨域部署时 Cookie 不会携带 |
| A-4 | P1 | `views/codify/workspace/index.vue:961-963,1217-1221`；`views/codify/course_template/index.vue:473-480,557-564`；`api/codify/deploy-files.ts:82`；`api/codify/file-manager.ts:141` | 组件/模块内直接 `fetch` 下载或释放请求，绕过统一拦截器、刷新逻辑与 baseURL 配置 |
| A-5 | P1 | `frontend/apps/web-naive/index.html:19-31` | 默认注入百度统计外部脚本（含硬编码 ID），与自托管/隐私/CSP 约束冲突；`description/keywords` 仍为旧文案 |
| A-6 | P1 | `frontend/apps/web-naive/.env:8`；`.env.development:10` | 提交了占位存储加密密钥 `please-replace-me-with-your-own-key` 且开发环境默认 `VITE_NITRO_MOCK=true` |
| A-7 | P1 | `.github/workflows/frontend-gate.yml` | CI 仅执行 typecheck 与 build，未执行 lint 与 Vitest；前端仅 6 个 spec 文件且应用 package 无 test 脚本 |
| A-8 | P1 | `api/codify/ws.ts:61-72`；后端 `HostHandshakeInterceptor` 支持 query token | WebSocket 握手把访问令牌拼进 URL 查询串，存在日志/历史泄露面；需收敛为短期票据或首条消息鉴权并禁止日志打印 |
| A-9 | P2 | `views/system/ai-config/index.vue` | 与 `views/codify/ai-config/index.vue` 重复且菜单实际指向后者，属死代码 |
| A-10 | P2 | `api/system/user.ts:53-60` 及 `api.ts.ftl:2` | 公共 `PageResult<T>` 定义在用户模块内，其他模块与代码生成模板均从 `./user` 引用，耦合不当 |
| A-11 | P2 | `api/codify/*.ts` | 接口模块风格混用：`export namespace`、`export const api`、纯函数三种并存；`/v1/**` 与 `/**` 前缀并存（由后端路径决定，需在文件中保持显式） |
| A-12 | P2 | `views/codify/host/list.vue`、`host/form-modal.vue`、`exam-manage/review-drawer.vue`、`exam-record/review-modal.vue` | 组件文件名 kebab-case 与 PascalCase 混用 |
| A-13 | P2 | `views/codify/workspace/index.vue`(1739 行)、`exam-question/index.vue`(1185 行)、`AssignmentManage.vue`(1132 行)、`system/card/index.vue`(1108 行)、`course_template/index.vue`(1049 行) | 超大单文件组件，应按职责拆分面板/组合式函数 |
| A-14 | P2 | 仓库根与 `frontend/apps/web-naive` | 跟踪了 `tsc-*.txt`、`build-verify.mjs`、`vite.verify.config.ts`、`frontend/_tmp_*` 等临时验证产物；`layouts/basic.vue:124` 残留 `tag-text="Pro"` |
