Codify 部署说明（deploy/ 目录）

================================================================
一、全新服务器部署
================================================================
1. 安装 Docker Engine 与 Docker Compose v2，并配置
   *.preview.<域名> 泛解析到本机。
2. 将整个 deploy/ 目录复制到目标服务器，在本目录的 .env 中配置：
     CODIFY_DB_PASSWORD=<数据库强密码>
     CODIFY_SA_JWT_SECRET=<至少三十二字符的 JWT 密钥>
     CODIFY_SECURITY_AES_KEY=<Base64 编码的三十二字节 AES 密钥>
     CODIFY_INITIAL_ADMIN_PASSWORD=<Codify 管理员初始密码>
     CODIFY_SITE_HOST=<服务器对外 IP 或域名>
     CODIFY_GITEA_ENABLED=false
     CODIFY_GITEA_ADMIN_TOKEN=
   .env 只保存在服务器，不得提交到代码仓库。
3. 启动与检查：
     docker compose config --quiet
     docker compose up -d
     docker compose ps
4. 默认启动四个 Codify 容器：
     codify-mysql  Codify 元数据库
     codify-app    Spring Boot 业务服务，Flyway 自动迁移
     codify-nginx  主站、API、预览子域与 Gitea 入口
     codify-gitea  Codify 托管的版本管理服务
5. 访问主站：
     http://<服务器IP>:8090/
   Codify 初始管理员用户名为 admin，密码来自
   CODIFY_INITIAL_ADMIN_PASSWORD。用户表非空时不会重建管理员，
   未配置密码时不会创建账号，不使用内置默认密码。

================================================================
二、Gitea 首次安装与启用
================================================================
1. Gitea 随主栈默认启动，浏览器入口为：
     http://<服务器IP>:8090/gitea/
2. 首次打开页面，使用预配置的 SQLite 数据库完成安装并创建
   Gitea 管理员。Gitea 与 Codify 是独立账号体系。
3. 在 Gitea 管理员的应用设置中生成访问令牌，授予组织、仓库
   及用户管理所需权限。
4. 将令牌写入服务器 .env 的 CODIFY_GITEA_ADMIN_TOKEN，设置
   CODIFY_GITEA_ENABLED=true，然后执行：
     docker compose up -d app
5. Codify 内部 API 地址固定为：
     http://gitea:3000/api/v1
   可通过不输出令牌的命令确认：
     docker compose exec app printenv CODIFY_GITEA_API_URL
6. Gitea 不直接暴露宿主机 3000 或 SSH 端口。浏览器统一经 nginx
   的 /gitea/ 子路径访问，nginx 去掉该前缀后转发到 Gitea 根路径。

================================================================
三、端口与持久卷
================================================================
  主站与 Gitea  http://<服务器IP>:8090/
  Gitea 子路径   http://<服务器IP>:8090/gitea/
  数据库         deploy 栈仅在容器网络内提供 3306
                 根目录本地栈可映射到 127.0.0.1:3309
  工作区文件     命名卷 codify-workspaces
  Gitea 数据     命名卷 codify-gitea-data，包含 SQLite、配置和仓库

重建容器不会删除命名卷。升级或迁移前先停止 Gitea 并备份
codify-gitea-data；不要执行 docker compose down -v，除非明确
需要删除全部持久化数据。

================================================================
四、验证与生产上线
================================================================
查看日志：
  docker compose logs --tail=100 app gitea nginx

启用 Gitea 后，可在 Codify 作业页面查看学生提交分支、文件树和
文件内容。生产环境还应配置 HTTPS 证书，并保持数据库密码、JWT
密钥、AES 密钥和管理员令牌均由部署环境注入。
