# ==============================================================================
# Codify 后端运行镜像（前后端分离部署：本镜像只含 Spring Boot jar，不含前端）
# ------------------------------------------------------------------------------
# 说明：
#   - 构建采用“方案3：本地预打包”：前端（vue-vben-admin monorepo）与后端（Maven 打包）
#     均在【宿主机本地】完成，由 build.sh（Linux / macOS / Git Bash）或
#     build.ps1（Windows PowerShell）一键构建，产物为 target/Codify-0.0.1-SNAPSHOT.jar。
#     jar 内不再内嵌前端静态资源（前后端分离），前端由 nginx 容器（Dockerfile.nginx）提供。
#   - 本 Dockerfile 仅为“运行”阶段：把宿主机已构建好的 jar COPY 进镜像并启动，
#     容器内不再安装 Node、不再执行 Maven，彻底消除从 Maven 中央仓库 / Docker Hub 下载依赖。
#   - JVM 内存等参数通过 JAVA_OPTS 环境变量注入（compose.yaml 中默认 -Xms512m -Xmx3g）。
#   - 如需切回“容器内构建”的三阶段版本，请恢复历史 Dockerfile
#     （frontend-builder + backend-builder + runtime）。
# ==============================================================================

# 统一切换 Java 大版本（26 不可用时改 25，构建/运行必须同版本，否则 UnsupportedClassVersionError）
ARG JAVA_VERSION=26

FROM eclipse-temurin:${JAVA_VERSION}-jre AS runtime
WORKDIR /app
COPY --chown=10001:0 target/*.jar app.jar
# /srv/attachments 必须在镜像内预建并 chown：命名卷首次挂载到不存在的挂载点时，
# Docker 会以 root:root 创建目录，而应用以 10001 运行，导致作业附件上传不可写。
RUN mkdir -p /srv/workspaces /srv/git /srv/published /srv/archives /srv/attachments /app/target/upload \
    && chown -R 10001:0 /srv /app/target/upload \
    && chmod -R g=u /srv /app/target/upload
USER 10001:0
# JVM 参数通过 JAVA_OPTS 注入，例如：-Xms512m -Xmx3g -XX:+UseG1GC
# 时区钉死 Asia/Shanghai：基础镜像默认 UTC，会导致 LocalDateTime.now() 偏 8 小时
# （考试 deadline 偏移 → 学生进入考试即被倒计时判超时自动交卷）
ENV JAVA_OPTS="" \
    TZ=Asia/Shanghai
EXPOSE 8080 8081
HEALTHCHECK --interval=15s --timeout=5s --start-period=60s --retries=5 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/8081 && printf 'GET /actuator/health HTTP/1.0\r\nHost: localhost\r\n\r\n' >&3 && IFS= read -r status <&3 && [[ $status == *' 200 '* ]]"]
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
