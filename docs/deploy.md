# ShellForge 一键部署（Docker Compose）

本项目提供多阶段 `Dockerfile` 与 `compose.yaml`，可一键构建前后端并启动：

```bash
# 可选：通过环境变量覆盖数据库密码 / JWT 密钥
# export SHELLFORGE_DB_PASSWORD=yourStrongPassword
# export SHELLFORGE_SA_JWT_SECRET=yourJwtSecretAtLeast32Chars

docker compose up --build
```

启动完成后访问 <http://localhost:8080>，使用内置管理员账号登录：

- 用户名：`admin`
- 密码：`admin123`

## 架构说明

- **mysql**：`mysql:8`，自动挂载 `SQL/1create_table.sql` 到 `/docker-entrypoint-initdb.d`
  初始化 `shellforge` 库与全部表（含 `organization`、`user.org_id`）。
- **app**：基于 `Dockerfile` 多阶段构建——
  1. `node:22` 构建前端 `web-antd` 产物到 `frontend/apps/web-antd/dist`；
  2. `eclipse-temurin` 将 dist 拷入 `src/main/resources/static` 后 `./mvnw package` 打进 jar；
  3. `eclipse-temurin-jre` 运行 `java -jar`。
- 应用启动后由 `DataInitializer` 幂等注入种子（角色 `super-admin`、权限码含 `organization:*`、
  `menu:system:organization` 菜单、管理员账号），仅在用户表为空时执行。
- 前端使用 history 路由，未命中路由由后端 `UiForwardController` 回退到 `index.html`。

## 说明

- `SQL/2insert.sql` 仅作离线备份 / 手工迁移脚本（幂等 `INSERT IGNORE`），Docker 启动路径不自动执行。
- 切换 Java 大版本：构建/运行镜像必须同版本，修改 `Dockerfile` 顶部 `ARG JAVA_VERSION`（26 不可用时用 25）。
- 关闭种子初始化：设置环境变量 `SHELLFORGE_DATA_INIT=false`。
