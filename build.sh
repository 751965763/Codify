#!/usr/bin/env bash
#
# ShellForge 本地一键构建脚本（前端 + 后端 jar，前后端分离部署）
# 适用：Git Bash / WSL / macOS / Linux
#
# 运行前提（请提前装好）：
#   - JDK 26（须与 Dockerfile 的 JAVA_VERSION 保持一致，否则运行时报 UnsupportedClassVersionError）
#   - Node 22 + corepack / pnpm
#   - Maven Wrapper（仓库自带 ./mvnw，无需单独安装 Maven）
#   - 如需容器运行：Docker Desktop / Docker Engine
#
# 用法（在仓库根目录执行）：
#   ./build.sh
# 完成后执行：docker compose up -d --build
#
# 前后端分离说明：jar 不再内嵌前端静态资源；前端 dist 由 nginx 容器
# （Dockerfile.nginx）提供，外部统一走 http://localhost（nginx:80）。
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

echo "==> [1/2] 构建前端 (web-naive) ..."
cd frontend
corepack enable
pnpm install
cd apps/web-naive
# 先把旧 dist 移出项目树（而不是原地删除），避免安全软件拦截批量删除导致旧 chunk 残留
if [ -d dist ]; then
    STALE_DIST="${TMPDIR:-/tmp}/shellforge-dist-stale-$(date +%Y%m%d-%H%M%S)"
    mv dist "$STALE_DIST"
    echo "    旧 dist 已移至 $STALE_DIST（可手动清理）"
fi
npx vite build
if [ ! -f dist/index.html ]; then
    echo "错误：vite build 后未找到 dist/index.html，产物异常" >&2
    exit 1
fi
cd "$ROOT"

echo "==> [2/2] 清理历史遗留 static 并 Maven 打包 ..."

# 前后端分离：jar 不再需要前端。若 resources 下残留历史构建的 static 目录，
# 会被 resources 插件继续打进 jar（虚胖 44MB），这里直接清理。
rm -rf src/main/resources/static

# clean 会删掉 target/upload（用户上传的图片在容器内映射于此），先备份再打包，完成后还原
UPLOAD_DIR="target/upload"
UPLOAD_BACKUP=""
if [ -d "$UPLOAD_DIR" ]; then
    UPLOAD_BACKUP="${TMPDIR:-/tmp}/shellforge-upload-bak-$(date +%Y%m%d-%H%M%S)"
    cp -r "$UPLOAD_DIR" "$UPLOAD_BACKUP"
    echo "    已备份 target/upload -> $UPLOAD_BACKUP"
fi

./mvnw -B clean package -DskipTests

# 还原上传目录
if [ -n "$UPLOAD_BACKUP" ]; then
    mkdir -p "$UPLOAD_DIR"
    cp -r "$UPLOAD_BACKUP"/. "$UPLOAD_DIR"/
    echo "    target/upload 已从 $UPLOAD_BACKUP 还原"
fi

# jar 轻量复核：BOOT-INF/classes/static 条目数必须为 0（证明旧 static 已清干净）
JAR_PATH="target/ShellForge-0.0.1-SNAPSHOT.jar"
if [ -f "$JAR_PATH" ]; then
    STATIC_COUNT="$(unzip -l "$JAR_PATH" 'BOOT-INF/classes/static/*' 2>/dev/null | grep -c 'BOOT-INF/classes/static/' || true)"
    # unzip -l 的汇总行不含路径，grep 只匹配文件行；目录条目本身也计入，需为 0
    if [ "${STATIC_COUNT:-0}" -gt 0 ]; then
        echo "错误：jar 内残留 BOOT-INF/classes/static 条目 $STATIC_COUNT 个，旧前端未清干净，请勿使用该 jar" >&2
        exit 1
    fi
    echo "    jar 复核通过：BOOT-INF/classes/static 条目数为 0（前后端分离，无内嵌前端）"
else
    echo "警告：未找到 $JAR_PATH" >&2
    exit 1
fi

echo "完成：target/ShellForge-0.0.1-SNAPSHOT.jar 已生成，可执行 docker compose up -d --build"
echo "（前端由 nginx 容器提供，访问 http://localhost）"
