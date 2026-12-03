# Codify

> 在线 VS Code 编程教学平台：面向高校程序设计、数据科学与大数据课程的一体化实训与考核系统。

Codify 把「代码编辑 → 浏览器预览 → 版本快照 → 作业提交 → 求助答疑 → 上机考试 → 学习进度与统计分析」串成完整闭环。教师管理课程、班级、题库与试卷；学生在浏览器中完成日常练习和正式考试。平台只负责文件与元数据管理，**不在服务器上执行学生代码**，学生脚本始终运行在自己的浏览器里。

## 核心能力

### 教学与实训

- **在线工作区**：Monaco 多文件编辑器，按 `c{courseId}-u{userId}` 命名空间隔离目录，文件 API 做路径规范化与越界校验。
- **独立预览域**：`{namespace}.preview.{domain}` + iframe sandbox（不授予 `allow-same-origin`） + 严格 CSP，令牌仅存内存，预览页无法读取主站凭据。
- **课程组织**：课程、班级、选课、章节、学习卡片、知识点；前序章节全部完成后解锁下一章，学习时长累计达标才标记完成。
- **作业与版本**：JGit 推送课程私有仓库、提交单、教师批改、冻结版本页复现、快照时间轴/diff/回滚、导入导出。
- **求助与分享**：一键求助工单、脱敏快照打包、四道闸校验的分享短链、只读分享页与行内批注。
- **主机与终端**：SSH 主机组、Quick Command、按需容器 IDE（可选模块）。

### 上机考试与练习

- 题库（单选 / 多选 / 判断 / 上机题）、章节分类、组卷、发布与撤回。
- 正式考试：时间窗与倒计时、考试会话、考生主机绑定、断线重连、自动/手动交卷。
- 练习会话与命令流水记录，教师可查看终端 transcript 并批阅、调整成绩或重评。
- 排行榜按考试记录聚合 (`COALESCE(manual_score, score)`)，提供练习明细抽屉与教师统计看板。

### 平台管理

- Sa-Token JWT 认证：30 分钟访问令牌 + HttpOnly 刷新 Cookie。
- RBAC 权限体系：用户、角色、权限码、菜单、组织管理，支持按钮级权限码。
- 消息中心、操作日志、系统配置、水印配置、AI 配置、平台指标（Prometheus）、按 IP 限流、健康检查。

## 技术栈

| 层 | 技术 |
| --- | --- |
| 后端 | Java 26、Spring Boot 4.1、MyBatis-Plus 3.5、MySQL 8、Sa-Token 1.45、Flyway、WebSocket、JGit、JSCH、MinIO（可选）、Actuator + Prometheus |
| 前端 | Vue 3.5 + TypeScript、Vite 8、vue-vben-admin 5.7（`apps/web-naive`）、naive-ui、Monaco Editor、Pinia、pnpm |
| 接入层 | Nginx（SPA 静态托管 + `/api`、`/ws`、`/uploads` 反代 + 预览隔离 + Gitea 入口） |
| 编排 | Docker Engine + Docker Compose v2；MySQL、Gitea、sandbox-manager，可选 MinIO / Prometheus / Alertmanager |

后端为前后端分离架构：jar **不内嵌前端静态资源**，前端产物由 nginx 容器提供。

## 系统架构

```mermaid
flowchart TB
    U[教师 / 学生浏览器] --> N[Nginx :8090]
    N -->|/api /ws /uploads 反代| A[Spring Boot 业务中台 :8080]
    N -->|静态 SPA| F[web-naive dist]
    N -->|独立预览域 + CSP + sandbox| P[学生浏览器内运行的前端代码]
    A --> M[(MySQL 8 元数据)]
    A --> W[(工作区文件卷)]
    A --> G[Gitea 课程仓库]
    A -.可选.-> S[MinIO 快照归档]
```

详细设计见 [`docs/codify/01-架构说明.md`](docs/codify/01-架构说明.md)。

## 目录结构

```text
.
├── src/main/java/io/github/kevin/codify   # 后端源码（controller/service/mapper/entity/...）
├── src/main/resources/mapper              # MyBatis XML
├── SQL/                                   # 建表、种子数据与版本迁移脚本
├── frontend/apps/web-naive                # 实际运行的前端应用
├── docs/                                  # 需求说明书、架构设计、验收记录、部署文档
├── deploy/                                # 服务器发布用 compose / nginx 配置
├── compose.yaml                           # 本地完整技术栈编排
├── build.ps1 / build.sh                   # 前后端一键构建
└── dev.ps1                                # 本地开发启动
```

## 快速开始

### 环境要求

- JDK 26（与 `Dockerfile` 中的 `JAVA_VERSION` 保持一致）
- Node.js 22 + corepack / pnpm
- Docker Engine 与 Docker Compose v2（部署时）

### 本地开发

```bash
# 构建后端 jar
.\mvnw.cmd -B clean package

# 启动前端（VITE_PORT=5888，VITE_GLOB_API_URL=/api）
cd frontend
pnpm install
cd apps/web-naive
pnpm dev
```

### Docker 部署

```bash
# 1. 本地构建前端 dist 与后端 jar
.\build.ps1          # Windows PowerShell
# 或 ./build.sh      # Linux / macOS / Git Bash

# 2. 配置环境变量（.env 不要提交到仓库）
#    必填：CODIFY_DB_PASSWORD、CODIFY_SA_JWT_SECRET、
#          CODIFY_SECURITY_AES_KEY、CODIFY_INITIAL_ADMIN_PASSWORD、
#          CODIFY_SITE_HOST（详见 docs/deploy.md）

# 3. 启动
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

主站入口：`http://<服务器IP>:8090/`
Gitea 入口：`http://<服务器IP>:8090/gitea/`（首次安装步骤见 `docs/deploy.md`）

首次启动时，若 `user` 表为空，会按 `CODIFY_INITIAL_ADMIN_PASSWORD` 创建管理员账号；未配置则不会创建默认账号。

## 常用命令

```bash
# 后端全量单测（不依赖容器）
.\mvnw.cmd -o -B package

# 重新构建并重启容器（改过 application.yml 或源码后必须执行）
docker compose up -d --build

# 查看日志
docker compose logs --tail=100 app nginx
```

## 文档索引

- [部署说明](docs/deploy.md)
- [架构说明](docs/codify/01-架构说明.md)
- [需求说明书 V1.1](docs/codify/需求说明书-V1.1-基线.md)
- [上机考试与练习记录 PRD](docs/PRD-上机考试与练习记录-2026-09-16.md)
- [学习卡片系统设计](docs/system_design.md)

## 许可证

仓库当前未包含 LICENSE 文件，请按实际授权情况补充。
