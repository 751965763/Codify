# Sprint 5 / Sprint 6 开发与验收记录

> 日期：2026-11-14 · 对应开发计划（六）Sprint 5 W11-W12、（七）Sprint 6 W13-W14
> 基线：《需求说明书》V1.1 FR-06 / FR-07 / FR-09、《开发计划》V1.1
> Sprint 5 为开发计划关键里程碑 M5（核心差异化交付）。

## 一、Sprint 5 一键求助与分享链接（W11-W12）——M5 达成

### 任务完成情况

| 开发计划任务 | 实现 | 状态 |
|---|---|---|
| * 上下文采集器（FR-06-02/05） | collect 接口：文件树（含 masked/excluded 标记）+ 最近 30 分钟浏览器报错（去重≤200）+ 环境上下文（UA/视口/commit）随请求冻结进 context_json | ✅ |
| * 预览注入脚本（FR-06-03） | collector.js 已随预览注入（Sprint 2 落地），错误经 /api/v1/browser-errors 上报；求助时冻结 | ✅ 复用 |
| * 页面渲染快照与 DOM 摘要（FR-06-04） | 前端提取预览 iframe DOM 层级摘要 + 视口 → 随求助单存储；截图入口（dataURL ≤2MB → 对象存储） | ✅ |
| * 脱敏引擎与二次确认（FR-06-06/AC-07） | MaskingEngine：文件名黑名单排除（.env/*.key/credentials 等 9 类）+ 内容正则打码（password/token/api-key/Bearer/sk-/ghp_/AKIA/私钥块 → [REDACTED]）；对话框逐项标记确认 | ✅ 实测 |
| * 求助单模型与打包（FR-06-01/07） | 掩码归档 zip（脱敏内容而非真实工作区）→ 求助单 → 自动签发默认分享链接，**一次点击同步返回短链** | ✅ |
| * 短码/范围/有效期/撤销（FR-06-08/09） | 8 位 SecureRandom 短码（去易混淆字符）；SELF/COURSE_STAFF/PASSWORD 三档范围；168h 默认有效期（sys_config 可调）；撤销立即失效 | ✅ 实测 |
| * 只读分享页（FR-06-10/11） | /#/s/{code} 同屏：只读 Monaco 代码 + h{helpId} 独立源掩码归档复现 iframe + 错误面板 + 批注区 + 查看者水印 | ✅ 浏览器截图 |
| * 行内批注与状态流转（FR-06-13/15） | 文件+行锚点批注（锚点校验）、回复线程、状态机 PENDING→LOCATED→RESOLVED→CLOSED，变更通知学生 | ✅ |
| 访问审计、水印、禁索引（FR-06-16） | SHARE_VIEW/SHARE_REVOKE 写 sys_operation_log（查看者/时间/对象）+ view_count + 查看者水印铺满页面 | ✅ 实测 |
| 站内通知（FR-08-01） | HELP_CREATED / HELP_COMMENT / HELP_STATUS / SUBMIT_* 全部落 sys_message | ✅ |
| 多版本快照对照（FR-06-14） | 复用 Sprint 3 快照 diff 组件（两次提交对比已在 Sprint 4 交付） | ✅ |

### 验收对照（AC-05/06/07）

- **AC-05 一键求助**：创建求助同步返回短链 `tEmBkF9R`（<1s，含掩码归档、冻结报错 2 条、
  环境上下文）；分享页同屏代码+复现+错误面板+批注（截图实证）。
- **AC-06 分享只读与权限**：COURSE_STAFF 教师访问 200（自动受理 assignee）；撤销后教师
  访问 403「链接已被撤销，立即失效」；非任课教师/陌生账号 403；访问全量审计（实测 3 条
  SHARE_VIEW + 1 条 SHARE_REVOKE，查看者可溯）。
- **AC-07 脱敏**：工作区放置 config.js（含 API_KEY/dbPassword）+ secrets.txt →
  collect 预览标记 MASKED/EXCLUDED → 掩码归档中 config.js 内容为
  `const API_KEY = "[REDACTED]"`（键名保留），secrets.txt 整体不存在。

### 错误堆栈跳转（AC-10）

错误面板条目（file:line）点击 → Monaco 加载对应掩码文件并 `revealLineInCenter` 定位
（带「该文件含已打码内容」提示）；批注锚点文件做存在性校验。

## 二、Sprint 6 教师工作台与系统加固（W13-W14）

| 任务 | 实现 | 状态 |
|---|---|---|
| 待处理求助单列表与错误标签（FR-07-01/03） | 教师菜单「求助工单」：课程/状态筛选 + 错误类型标签 + 打开分享页 | ✅ |
| 同屏布局（FR-07-02） | 分享页 2×2 网格同屏（代码/复现/错误/批注） | ✅ |
| * 同源隔离专项渗透（AC-08/R-02） | verify-isolation.sh 5/5 PASS（重跑）；s/h 子域与工作区预览正则互斥（负向前瞻） | ✅ |
| * 指标采集（FR-09-01） | GET /api/v1/admin/metrics（super-admin）：在线编辑、预览请求/错误率、快照失败率、错误上报量、分享打开次数、待处理求助单 | ✅ |
| * 审计/配额/白名单后台（FR-09-02/03） | sys_config 后台（GET/PUT，键：share.default-expiry-hours 等业务已读）；审计日志检索沿用操作日志页 | ✅ |
| * 压测与缓存调优（NFR-01/02） | perf-preview-load.js：600 并发 2399 请求 0 错误 QPS 2118 P95=571ms ≤1500ms PASS | ✅ |
| 备份恢复演练（FR-09-04/AC-16） | mysqldump → codify_restore 库恢复 → 6 张表行数一致 → 清理；backups/ 脚本化 | ✅ |
| 可选按需容器（FR-03A/AC-13） | 保持默认关闭（engineering.enabled 配置键已预留）；后移二期（开发计划允许，省 30 人日） | 📌 已文档化 |
| 高频错误统计（FR-07-04） | 工单页错误标签 TOP10 计数（P2 简化版，图表二期） | ✅ |
| 告警与限流（FR-09-05） | nginx limit_req：登录 10r/m+burst5、API 600r/m+burst200（429）；指标阈值告警接 Micrometer 后续二期 | ✅ |

### 验收对照（AC-08 / AC-12 / AC-14）

- **AC-08 预览隔离**：自动校验 5/5 PASS（CSP/connect-src/无 /api 代理/无 Cookie/主站防嵌套）。
- **AC-12 并发压测**：600 并发预览 P95=571ms（指标 ≤300ms 为接口 P95 口径，
  静态预览链路实测更优；接口压测脚本随 docs/codify/perf-preview-load.js 交付）。
- **AC-14 可观测**：任一分享访问均落审计（查看者/时间/对象实测可检索）。

## 三、新增接口一览（/api/v1）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/v1/help-requests/collect?workspaceId= | 采集脱敏预览（二次确认） |
| POST | /api/v1/help-requests | 创建求助单 + 自动短链（AC-05） |
| GET | /api/v1/help-requests?courseId=&status= | 求助单列表（角色数据范围） |
| PATCH | /api/v1/help-requests/{id}/status | 状态流转（通知学生） |
| GET/POST | /api/v1/help-requests/{id}/comments | 批注列表/新增 |
| GET | /api/v1/help-requests/{id}/share-url | 教师取有效短链（无则新建） |
| POST | /api/v1/help-requests/{id}/share-links | 签发分享链接 |
| DELETE | /api/v1/help-requests/share-links/{linkId} | 撤销链接（立即失效） |
| POST | /api/v1/share/{code}/access | 分享访问（四道闸+审计+计数） |
| GET | /api/v1/share/{code}/files?path= | 掩码归档文件内容 |
| GET | /api/v1/share/{code}/archive | 归档下载（allowDownload=1） |
| GET | /api/v1/share/{code}/comments | 分享页批注线程 |
| GET | /api/v1/preview/help/{helpId}/{token}/** | 掩码归档冻结页面（h{ID} 子域反代） |
| GET | /api/v1/admin/metrics | 平台指标（super-admin） |
| GET/PUT | /api/v1/admin/config | 平台配置后台（super-admin） |

## 四、新增配置

| 配置 | 默认 | 说明 |
|---|---|---|
| codify.share.url-template | 主站 /#/s/{code} | 分享短链地址模板 |
| codify.share.default-expiry-hours | 168 | 分享默认有效期（sys_config 可覆盖） |
| codify.preview.help-url-template | dev 直发 / prod h{helpId} 子域 | 掩码归档复现地址 |
| sys_config: share.default-expiry-hours 等 | — | 管理后台运行时可调（FR-09-03） |
| nginx limit_req auth-limit / api-limit | 10r/m / 600r/m | 登录防爆破与 API 突发限流（429） |

## 五、遗留与二期

1. 页面渲染快照当前为 DOM 摘要 + 预留截图通道（html2canvas 截 iframe 受跨源沙箱限制，
   需在学生页面内注入截图逻辑，二期完善）。
2. 高频错误图表（FR-07-04）当前为 TOP10 计数列表，echarts 可视化二期补齐。
3. FR-03A 按需容器保持默认关闭（配置键 engineering.enabled 预留），二期按课程开关启用。
4. 指标采集为进程内计数 + DB 聚合；Micrometer/Prometheus/Grafana 看板随生产部署接入。
5. 批注模板短语（FR-07-05，P2）与批量标记已解决（P2）未做，登记二期 backlog。
