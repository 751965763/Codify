# Codify 容器部署

根目录 [compose.yaml](../compose.yaml) 用于本地构建完整技术栈，[deploy/docker-compose.yml](../deploy/docker-compose.yml) 用于服务器发布镜像。两套编排都会默认启动 Codify 托管的 Gitea，但后端集成默认关闭，完成首次安装并注入管理员令牌后再启用。

## 一、准备部署环境

在目标服务器安装 Docker Engine 与 Docker Compose v2。部署目录中的 `.env` 仅用于本机注入敏感配置，不得提交到代码仓库。

服务器发布栈至少需要配置：

```dotenv
CODIFY_DB_PASSWORD=<数据库强密码>
CODIFY_SA_JWT_SECRET=<至少三十二字符的 JWT 密钥>
CODIFY_SECURITY_AES_KEY=<Base64 编码的三十二字节 AES 密钥>
CODIFY_INITIAL_ADMIN_PASSWORD=<Codify 管理员初始密码>
CODIFY_SITE_HOST=<服务器对外 IP 或域名>
CODIFY_GITEA_ENABLED=false
CODIFY_GITEA_ADMIN_TOKEN=
```

本地构建栈还需要配置 `CODIFY_SANDBOX_TOKEN` 与 `CODIFY_IDE_AUTH_SECRET`。管理员密码只在用户表为空时用于创建 `admin` 账号；未提供时不会创建账号，也不会使用内置默认密码。演示账号默认关闭。

## 二、启动服务

服务器发布栈：

```bash
cd deploy
docker compose config --quiet
docker compose up -d
docker compose ps
```

本地构建栈：

```bash
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

默认服务清单：

- `mysql`：Codify 元数据库。
- `app`：Spring Boot 业务服务。
- `nginx`：主站、后端 API、预览子域与 Gitea 浏览器入口。
- `gitea`：Codify 托管的版本管理服务，使用独立 SQLite 数据卷。
- 本地构建栈另含 `sandbox-manager`；MinIO 仍为可选 profile。

主站入口为 `http://<服务器IP>:8090/`。Gitea 浏览器入口为 `http://<服务器IP>:8090/gitea/`，不直接暴露 3000 或 SSH 端口。

## 三、首次安装 Gitea

1. 启动容器后访问 `http://<服务器IP>:8090/gitea/`。
2. 使用页面预配置的 SQLite 数据库完成安装，并创建 Gitea 管理员。
3. Gitea 与 Codify 使用独立账号体系。私有课程仓库的访问授权也在 Gitea 内管理。
4. 在 Gitea 管理员的应用设置中生成访问令牌，授予组织、仓库及用户管理所需权限。
5. 将令牌仅写入服务器的 `CODIFY_GITEA_ADMIN_TOKEN`，不要写入前端代码或提交到仓库。
6. 设置 `CODIFY_GITEA_ENABLED=true`，重新创建应用容器使环境变量生效：

```bash
docker compose up -d app
```

Codify 后端内部 API 固定使用 `http://gitea:3000/api/v1`，其中 `gitea` 是 Compose 服务名，不会访问宿主机上的其他 Gitea 实例。浏览器地址使用 `http://<服务器IP>:8090/gitea`，Nginx 会去掉 `/gitea/` 前缀后转发到 Gitea 根路径。

## 四、验证与维护

```bash
# 不输出令牌，仅确认内部 API 地址
docker compose exec app printenv CODIFY_GITEA_API_URL

# 查看容器状态与启动日志
docker compose ps
docker compose logs --tail=100 app gitea nginx
```

预期内部 API 地址为 `http://gitea:3000/api/v1`。启用集成后，可在 Codify 作业页面查看学生提交分支、文件树与文件内容。

Gitea 的数据库、配置与仓库保存在命名卷 `codify-gitea-data`。重建容器不会删除该卷；升级镜像或迁移数据前先停止 Gitea 并备份该卷。不要执行 `docker compose down -v`，除非明确要删除全部持久化数据。

预览子域仍需配置 `*.preview.<域名>` 泛解析。生产环境还应配置 HTTPS 与对应证书，相关约束见 [nginx.conf](../deploy/nginx/nginx.conf) 头注释。
