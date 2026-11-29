# ==============================================================================
# Codify 沙箱管理服务镜像（code-server 容器池编排）
# ------------------------------------------------------------------------------
# 零 npm 依赖：直接通过 /var/run/docker.sock 调用 Docker Engine API，
# 避免课堂环境拉取 npm 依赖失败。
# ==============================================================================
FROM node:22-alpine

WORKDIR /app
COPY server.js ./
# 教学用 code-server 镜像的 Dockerfile：容器池首次启动时由管理服务经 Docker API 构建
COPY Dockerfile.code-server ./
# 预装扩展 vsix（简体中文语言包 + Vue Official + Vue Vine）：作为构建上下文的一部分，
# 离线内网也能构建镜像、所有学生共享同一份只读扩展
COPY vscode-language-pack-zh-hans-1.101.0.vsix ./
COPY vue-volar-3.3.14.vsix ./
COPY vue-vine-1.7.28.vsix ./

ENV PORT=8091
EXPOSE 8091

CMD ["node", "server.js"]
