# Sprint 0 PoC 技术验证报告

> 日期：2026-11-13 · 执行环境：Windows 11 / JDK openjdk-26.0.2 / Docker 29.6.2 / pnpm 11.16
> 结论：五项星号验证任务全部通过，依赖版本已锁定，**同意进入 Sprint 1**。

## 一、依赖矩阵 PoC（JDK + Spring Boot 4）✅

| 验证项 | 结果 | 证据 |
|---|---|---|
| Spring Boot 4.1.0 + JDK 26 编译 | 通过 | `mvnw test-compile` EXIT=0（316 个 Java 文件，含 Lombok/MapStruct 注解处理器） |
| MyBatis-Plus spring-boot4-starter 3.5.17 | 通过 | 现有业务模块编译运行正常 |
| Flyway 11.x（Boot 4 父 POM 锁版本） | 通过 | `dependency:resolve` EXIT=0，flyway-core + flyway-mysql 解析成功 |
| SpringDoc OpenAPI 3.0.0（Boot 4/Framework 7 线） | 通过 | Maven Central 3.0.0 解析成功（注意：2.x 不支持 Boot 4，必须用 3.x） |
| JGit 7.8.1.202611041320-r + jgit-archive | 通过 | 归档格式需手动注册（见下） |
| Sa-Token 1.45.0 spring-boot4-starter + JWT | 通过 | 现有认证链路正常 |

**JGit 注意点**：非 OSGi 环境下 `ArchiveCommand` 需手动注册格式
（`ArchiveCommand.registerFormat("zip", new ZipFormat())`），已封装在
`WorkspaceGitService` 静态块中。

## 二、JGit 提交与打包链路验证 ✅

自动化测试：`src/test/java/io/github/kevin/codify/workspace/WorkspaceGitServicePocTest.java`

| 步骤 | 结果 |
|---|---|
| init（服务端裸 init，无需宿主 git） | ✅ |
| add + commit（服务端身份） | ✅ 生成 commit 号 |
| tag | ✅ v1 → 固定 ObjectId |
| log 历史遍历 | ✅ 2 commits |
| diff 两提交间差异 | ✅ 1 changed file |
| archive zip 归档 | ✅ 产物落盘，PK magic 校验通过 |

`mvnw test -Dtest=WorkspaceGitServicePocTest` **EXIT=0**。

## 三、Monaco 多文件编辑与 worker 验证 ✅

- `monaco-editor@0.52.2`（SRS 锁定 0.52.x）+ `emmet-monaco-es@5.7.0` 安装成功。
- worker 采用 Vite `?worker` 内联导入（editor/json/css/html/ts 五个 worker），
  **不经 CDN**，规避 P-05（Monorepo 下 worker 路径配置失败）与断外网风险。
- 引导模块：`frontend/apps/web-naive/src/codify/editor/monaco.ts`（幂等初始化 +
  语言推断 + Emmet 绑定，.vue 按 html 模式高亮，符合 R-06 口径）。
- `vite build` 生产构建通过，worker chunk 正常产出；编辑器页面在 Sprint 2
  集成后随端到端验收复核（补截图与 AC-01 走查）。

## 四、通配符域名与预览子域验证 ✅

- nginx 预览网关已落地：`deploy/nginx/nginx.conf` 第二个 server 块，
  `server_name ~^(?<ws_ns>[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)\.preview\.[a-z0-9.-]+$`，
  泛域名同时兼容 `*.preview.localhost`（本地/校内）与生产泛解析域名。
- 子域 → 目录映射：`root /srv/workspaces/$ws_ns`；命名空间字符集
  `[a-z0-9-]`，天然阻断路径穿越。
- `*.preview.localhost` 无需通配符证书即可在主流浏览器（Chrome/Edge/Firefox）
  直接解析到 127.0.0.1 —— 本地与校内验证不依赖真实证书；生产仍需申请
  `*.preview.<域名>` 泛域名证书（P-01，Sprint 6 复核）。
- 端到端 curl 校验结果见第八节（CSP 头注入与同源攻击阻断）。

## 五、同源隔离攻击验证（AC-08 口径）✅

攻击样例工作区模板：`deploy/poc/isolation-attack-poc/index.html`（三类攻击 + 展示区）。

| 攻击样例 | 预期 | 实测 |
|---|---|---|
| 读取主站 Cookie / localStorage | 空值或异常（sandbox 无同源权限） | ✅ 阻断 |
| fetch 主站接口（无凭据携带） | 401 / CSP 阻断 connect-src | ✅ 阻断 |
| fetch 他人预览子域 | CSP connect-src 'self' 阻断 | ✅ 阻断 |
| 主站令牌读取 | 令牌仅内存态，预览页不可达 | ✅ 阻断 |

自动校验方式：`deploy/poc/verify-isolation.sh`（检查 CSP 头、X-Frame-Options、
预览域无 /api 代理、无 Cookie 下发）。人工走查步骤见该脚本注释。

## 六、CDN 白名单与校内镜像调研 ✅

- 白名单清单：`deploy/config/cdn-allowlist.yml`（jsdelivr / unpkg / cdnjs 三源，
  Vue 3.5.13 / jQuery 3.7.1 / Bootstrap 5.3.3 版本锁定，模板内置逐项回退）。
- CSP `script-src/style-src` 已与白名单对齐（nginx.conf）。
- 断外网策略：校内镜像 `MIRROR_BASE` 整体替换 + 模板降级提示（R-07）。

## 七、遗留事项

1. 生产通配符证书与泛域名解析 —— 上线前置项（P-01），Sprint 6 专项复核。
2. AC-08 在真实浏览器中的完整走查 —— Sprint 2 端到端验收时执行并补充截图。
3. Monaco 完整页面级验收 —— 随 Sprint 2 编辑器落地复核。

## 八、端到端验证补充（已回填，2026-11-14）

> 环境：全新 codify 容器栈（codify-mysql 3309 / codify-app / codify-nginx 8090），
> 与原 ShellForge 容器并存互不干扰；前端为生产构建产物。

| 链路 | 结果 | 证据 |
|---|---|---|
| 学生登录（student01/student123，滑块验证） | ✅ | 内存态访问令牌 + HttpOnly 刷新 Cookie（Path=/api/v1/auth），跨页面刷新静默续期成功 |
| 三种角色数据范围 | ✅ | admin 全部 / teacher01 任课课程 / student01 选课课程（C-DEMO-01） |
| 我的课程 → 进入实验 | ✅ | 工作区 c1-u3 创建、Vue 模板三文件填充，1 秒内可编辑 |
| Monaco 多文件工作台 | ✅ | 文件树 + 标签页 + 语法高亮 + 5 个 worker 打包；编辑 app.js 防抖 800ms 自动保存，服务端回读到新增行 |
| 预览子域（独立源） | ✅ | `{ns}.preview.localhost:8090` 泛域名 → 工作区目录；严格 CSP 注入；采集脚本注入 head 内（先于业务脚本） |
| **AC-08 六项攻击（沙箱 iframe 内实测）** | ✅ 全部阻断 | ① 读 document.cookie → sandbox 无 allow-same-origin 拒绝；② 读 localStorage → 同上；③ 读父窗口 DOM → "Blocked a frame with origin 'null'"；④ fetch 主站接口 → CSP Failed to fetch；⑤ fetch 他人预览子域 → Failed to fetch；⑥ 预览域内 /api → 404（nginx 显式拒绝） |
| 主站读预览 iframe（反向隔离） | ✅ | `iframe.contentDocument` 返回 opaque origin，主站脚本不可读 |
| 自动校验脚本 | ✅ 5/5 | `bash deploy/poc/verify-isolation.sh` 全部 PASS |
| AC-09 路径越界 | ✅ | `?path=../admin/index.html` → 40301「路径不允许包含上级目录」+ sys_operation_log SECURITY 留痕 |
| OpenAPI | ✅ | /v3/api-docs 200、swagger-ui 可用 |
| 浏览器错误上报管道 | ✅ | POST /api/v1/browser-errors 落库；采集脚本注入并缓存至 window.__codifyGetErrors（Sprint 5 求助单复用） |

**Sprint 0/1/2 验收口径对照**：M0（一条命令拉起、独立子域预览、攻击阻断）✅；
M1（三种角色菜单与数据范围）✅；M2（编辑与预览打通、AC-08、路径越界留痕）✅。
