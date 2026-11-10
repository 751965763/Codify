# ShellForge PRD V3 前端增强 · 完成概览

## 完成了什么
- 基于用户反馈与 `ShellForge 完整PRD V2.md`，产出 `ShellForge 完整PRD V3.md` 与配套架构设计。
- 补齐了主机管理、用户管理、角色管理、权限管理、组织管理、排名、学习卡片、知识点共 8 个前端列表页的核心能力：
  - 表格客户端/服务端分页、排序、关键字搜索
  - 新增、编辑、删除、启用/禁用、分配角色/权限等操作按钮
  - 统一「导出 CSV」按钮（纯前端，无第三方依赖）
  - 排名页练习明细抽屉、学习卡片详情弹窗
- 新增 `frontend/apps/web-antd/src/utils/export.ts` 通用 CSV 导出工具。
- 扩展后端权限种子（`DataInitializer.java` + `SQL/2insert.sql`），为 super-admin 追加 11 个前端专用权限码（导出、启用/禁用、刷新）。

## 关键决策
- 导出走前端 CSV，不引入 `xlsx` 依赖，避免用户环境安装问题。
- 权限码以**后端实际注解**为权威，不重命名现有 `organization:*` / `user:assign` / `role:assign`。
- 唯一后端改动 = 种子扩展；不新增 Controller/Service/导出端点。

## 验证结果
- 工程师自审：IS_PASS = YES
- QA 独立复核：路由 = NoOne（全部通过）
- `vite build --mode production` 编译通过（7445 modules，无 mock 地址泄漏）

## 用户下一步
1. 如果 MySQL 容器里已有旧数据，需手动执行 `SQL/2insert.sql` 中 V3 增量部分（权限码 41-51 及 role_permission），或清空 `shellforge_mysql-data` 卷后重建，否则新按钮会因无权限而隐藏。
2. 在项目根目录执行 `.​build.ps1` 重新生成 `target/ShellForge-0.0.1-SNAPSHOT.jar`。
3. 执行 `docker compose up --build` 重新构建镜像并启动。
4. 用 `admin / admin123` 登录，各列表页应显示数据表格与导出/操作按钮。
