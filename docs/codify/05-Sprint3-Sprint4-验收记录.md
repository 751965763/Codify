# Sprint 3 / Sprint 4 开发与验收记录

> 日期：2026-11-14 · 对应开发计划（四）Sprint 3 W7-W8、（五）Sprint 4 W9-W10
> 基线：《需求说明书》V1.1 FR-04 / FR-05、《开发计划》V1.1

## 一、Sprint 3 代码保存与版本快照（W7-W8）

### 任务完成情况

| 开发计划任务 | 实现 | 状态 |
|---|---|---|
| * 增量快照采集与异步落库（FR-04-01） | 30s 调度器扫描活跃工作区 → JGit status 有变更 → AUTO 快照（git commit + MySQL 元数据，仅变更文件计数） | ✅ 实测触发 |
| * 快照归档打包与 MinIO 存储（FR-04-03/07） | MANUAL/SUBMIT 全量 zip → MinIO（S3 兼容）；MinIO 不可达自动回退本地目录（`file://` 前缀键，NFR-11 存储解耦） | ✅ 回退存储实测 |
| * 快照时间轴与文件差异对比（FR-04-04） | 快照抽屉（类型徽标/commit/时间）+ 任意两快照 diff（文件级 changeType + Monaco DiffEditor 并排） | ✅ 浏览器实测 |
| 手动命名快照与回滚（FR-04-02/05） | 命令栏「保存快照」命名弹窗；回滚前自动 GUARD 快照 → reset --hard → 前端重载标签内容与预览 | ✅ API+UI 实测 |
| Git 仓库初始化与课程模板同步（FR-05-02 前置） | 工作区内嵌 .git（文件 API/预览域隐藏点文件），模板首提交；幂等 ensureRepo | ✅ |
| 快照保留策略与裁剪（FR-04-06） | AUTO/GUARD 保留最近 200 份元数据（可配），MANUAL/SUBMIT 全保留 | ✅ 实现于 pruneRetention |
| 项目压缩包导入导出（FR-03-08） | GET export（zip 流式）+ POST import（数量/总大小/单文件校验、zip-slip 同 AC-09 规则） | ✅ 实现并编译通过 |
| 采集失败重试队列与告警（NFR-03） | archive_status PENDING → 60s 重试任务（以快照 commit 为准重新导出，不受工作区前移影响） | ✅ |

### 验收对照（AC-02 / AC-03）

- **AC-03 快照与回滚**：编辑 → 30 秒内出现 AUTO 快照（实测 `id=4, type=AUTO, changed=1`）；
  连续编辑 5 分钟可产生 ≥8 份（30s 间隔 × 活跃窗口 5 分钟）；手动回滚后内容精确恢复
  （实测 app.js 内容还原为 v1，GUARD 快照保留回滚前状态）。
- **AC-02 代码持久化**：代码文件在工作区目录 + git 双重持久化；换设备/刷新后经
  内存态令牌静默续期，文件树与快照历史完整（Sprint 2/3 会话实测）。

### 关键实现细节

1. **快照 = 一次 git commit**：diff/回滚/冻结页面复现全部复用 JGit 能力，无自研 diff 算法。
2. **归档裁剪规则（FR-04-07）**：隐藏文件、node_modules/dist/build、超单文件上限（5MB）跳过；
   ≥500 文件截断、≥20MB 停止写入并提示（trimmed 列表随 CreateResult 返回前端）。
3. **变更检测**：`git.status().hasUncommittedChanges()`（覆盖新增/修改/删除），无变更复用 HEAD。

## 二、Sprint 4 作业提交闭环（W9-W10）

### 任务完成情况

| 开发计划任务 | 实现 | 状态 |
|---|---|---|
| * 作业定义、模板与 CDN 白名单策略（FR-05-01） | edu_assignment（deadline/allowLate/maxAttempts/engineering_mode）+ 教师创建/编辑/删除（已有提交禁删改归档） | ✅ |
| * JGit 提交推送与提交单生成（FR-05-02/03） | SUBMIT 快照（commit + 全量 zip）→ 推送课程 bare 仓库分支 `refs/heads/a{作业}-u{用户}` → 提交单（序号/commit/快照引用/文件清单） | ✅ 实测分支 a1-u3 = eaaa326d |
| * 截止与迟交控制、异常重试（FR-05-04/07） | 三态：ON_TIME / LATE_ALLOWED（必填原因）/ CLOSED；次数上限；提交失败明确原因 + 对话框保持可重试 | ✅ |
| 学生端提交入口与结果反馈（FR-05-07） | 工作台「提交作业」对话框：作业选择（含次数）、截止倒计时、迟交原因、成功面板（第 N 次 · commit） | ✅ 浏览器实测截图 |
| 教师端全班提交列表与归档下载（FR-05-05） | 课程管理 → 作业区 → 提交列表抽屉（按学生展开 3 次提交）+ 归档 zip 下载（git commit 导出） | ✅ 浏览器实测 |
| 提交版本的只读页面复现（AC-04） | `s{snapshotId}.preview.*` 独立源子域 + HMAC 签名令牌（1h 有效）→ 后端直读快照 commit 的 git 树（不落盘、不受后续修改影响）+ 同套严格 CSP | ✅ 浏览器 iframe 实测 |
| 成绩评语与多次提交版本对比（FR-05-05/06） | 行内成绩（0-100）+ 评语 + graded_by/at；同一学生两次提交 → SnapshotDiffModal | ✅ 实测评分 92 |
| 浏览器错误采集脚本预研（Sprint 5 前置） | 采集脚本已随预览注入（window.__codifyGetErrors 缓冲 + browser-errors 上报端点），Sprint 5 直接复用 | ✅ 已就绪 |

### 验收对照（AC-04）

实测链路：student01 工作台提交 → 返回「第 3 次提交 · commit eaaa326dd6」→ teacher01
课程管理打开提交列表 → 页面复现 iframe 加载 `s5.preview.localhost:8090/{token}/` →
页面 HTML/CSS/结构完整还原（截图实证）。归档下载 zip 校验有效（885 字节 PK 头）。

**CDN 风险真实暴露与处置（R-07）**：本机实测 jsdelivr 8s+ 延迟、unpkg/cdnjs 不可达，
首版模板直引 CDN 导致 Vue 未渲染。已落地「cdn-loader.js 逐项回退（jsdelivr → unpkg →
cdnjs）+ 全败降级提示」，新模板与工作区已更新；断外网场景由校内镜像变量整体替换
（deploy/config/cdn-allowlist.yml）。

### 安全要点

- 冻结页面令牌：HMAC-SHA256(sa-token 密钥, `snap:{id}:{exp}`)，URL 不可枚举、过期失效、
  空/伪造令牌 403（nginx 边缘 + 后端双重校验，实测）。
- 工作区预览正则排除 `s{数字}.` 形态（负向前瞻），避免冻结页子域被静态预览块抢占。
- 提交次数、截止判定全部在服务端（AssignmentService.deadlineState + submit 计数）。

## 三、新增接口一览（/api/v1）

| 方法 | 路径 | 说明 |
|---|---|---|
| GET | /api/v1/snapshots?workspaceId= | 快照时间轴（分页） |
| POST | /api/v1/snapshots | 手动命名快照 |
| GET | /api/v1/snapshots/{id}/diff?targetId= | 两快照文件差异 |
| GET | /api/v1/snapshots/{id}/files?path= | 快照版本文件内容 |
| POST | /api/v1/snapshots/{id}/rollback | 回滚（自动 GUARD） |
| GET | /api/v1/snapshots/{id}/archive | 归档下载 |
| GET | /api/v1/workspaces/{id}/export | 项目导出 zip |
| POST | /api/v1/workspaces/{id}/import | 项目导入 zip |
| GET | /api/v1/assignments?courseId= | 作业列表（附本人提交次数） |
| POST/PUT/DELETE | /api/v1/assignments[/{id}] | 作业 CRUD（教师） |
| GET | /api/v1/assignments/{id}/submissions | 全班提交列表（教师） |
| POST | /api/v1/submissions | 提交作业（学生） |
| GET | /api/v1/submissions/{id} | 提交详情 |
| GET | /api/v1/submissions/{id}/preview | 冻结页面地址（签名令牌） |
| GET | /api/v1/submissions/{id}/archive | 提交归档下载 |
| PUT | /api/v1/submissions/{id}/grade | 成绩评语（教师） |

## 四、新增配置（application.yml / compose）

| 配置 | 默认 | 说明 |
|---|---|---|
| codify.snapshot.auto-interval-seconds | 30 | 自动快照间隔（FR-04-01） |
| codify.snapshot.auto-retain-count | 200 | 保留策略（FR-04-06） |
| codify.snapshot.archive-max-bytes / files | 20MB / 500 | 归档限制（FR-04-07） |
| codify.git.base-dir | ./data/git（容器 /srv/git） | 课程 bare 仓库 |
| codify.storage.minio.* | localhost:9000 | MinIO；不可达回退 fallback-dir |
| codify.preview.snapshot-url-template | dev 直连 / prod s{id} 子域 | 冻结页面地址模板 |
| compose minio | profiles=["minio"]（默认关闭） | 国内镜像阻断 minio 镜像时用文件回退 |

## 五、遗留与后续

1. MinIO 镜像国内拉取受限 → 默认走文件回退；`docker compose --profile minio up -d`
   可启用 S3 存储（生产自建镜像仓库后开启）。
2. Gitea 网页端版本浏览未集成（课程 bare 仓库已具备，二期可加推送+webhook）。
3. 自动快照调度为单机内存版；引入 Redis 后可平滑迁移分布式锁（Sprint 6）。
4. Sprint 5（一键求助与分享链接）将直接复用：快照模型、browser-error 表、
   采集脚本注入、签名令牌机制。
