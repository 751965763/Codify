#!/usr/bin/env bash
#
# ShellForge 停止并重启（含重建镜像），修复「改了代码但页面不生效」。
# 适用：Git Bash / WSL / macOS / Linux
#
# 根因：前端 dist 与后端 jar 是 COPY 进镜像的（Dockerfile.nginx / Dockerfile），
# 不是挂载卷。build.sh 只更新宿主机产物；docker compose up -d 不带 --build
# 会复用旧镜像，宿主机上的新产物根本没进容器，所以页面还是旧的。
#
# 流程：
#   [1] 检查 Docker daemon
#   [2] docker compose down（保留 mysql-data / app-upload 数据卷，绝不加 -v）
#   [3] 重新执行 build.sh（--skip-build 可跳过）
#   [4] 校验产物存在，避免把空前端 / 缺失 jar 打进镜像
#   [5] docker compose build app nginx（关键步骤）
#   [6] docker compose up -d，并校验容器内 index.html 与宿主机一致
#
# 用法（仓库根目录）：
#   ./restart.sh                  全量重建并重启
#   ./restart.sh --skip-build     已跑过 build.sh，只重建镜像并重启（快）
#   ./restart.sh --no-cache       镜像缓存可疑时强制无缓存重建
#   ./restart.sh --stop-only      仅停止
#   ./restart.sh --help
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

SKIP_BUILD=0
NO_CACHE=0
STOP_ONLY=0

usage() {
    cat <<'EOF'
用法: ./restart.sh [选项]
  --skip-build, -s   跳过 build.sh，只重建镜像并重启
  --no-cache         重建镜像时追加 --no-cache
  --stop-only        仅停止并移除容器，不启动
  -h, --help         显示本帮助
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --skip-build|-s) SKIP_BUILD=1 ;;
        --no-cache)      NO_CACHE=1 ;;
        --stop-only)     STOP_ONLY=1 ;;
        -h|--help)       usage; exit 0 ;;
        *) echo "未知参数: $1" >&2; usage >&2; exit 1 ;;
    esac
    shift
done

step() { echo ""; echo "==> $*"; }

echo "ShellForge restart | 项目目录: $ROOT"
echo "说明：dist / jar 是 COPY 进镜像的，不是挂载卷；up -d 不带 --build 会复用旧镜像。"

# ---------------------------------------------------------------- [1/6] Docker
step "[1/6] 检查 Docker daemon"
if ! docker info >/dev/null 2>&1; then
    echo "失败：Docker 未就绪，请先启动 Docker Desktop / Docker Engine" >&2
    exit 1
fi

# ---------------------------------------------------------------- [2/6] 停止
step "[2/6] 停止并移除容器（docker compose down；数据卷 mysql-data / app-upload 保留）"
docker compose down
if [[ "$STOP_ONLY" -eq 1 ]]; then
    echo "已停止（--stop-only），未启动。"
    exit 0
fi

# ---------------------------------------------------------------- [3/6] 产物
if [[ "$SKIP_BUILD" -eq 1 ]]; then
    step "[3/6] 跳过产物构建（--skip-build），复用现有 dist / jar"
else
    step "[3/6] 重新构建前端 dist + 后端 jar（build.sh，约 1-2 分钟）"
    if [[ ! -f build.sh ]]; then
        echo "未找到 build.sh，无法构建产物" >&2
        exit 1
    fi
    bash ./build.sh
fi

# ---------------------------------------------------------------- [4/6] 校验产物
step "[4/6] 校验宿主机产物是否完整"
DIST_INDEX="frontend/apps/web-naive/dist/index.html"
JAR_PATH="target/ShellForge-0.0.1-SNAPSHOT.jar"
if [[ ! -f "$DIST_INDEX" ]]; then
    echo "缺少 $DIST_INDEX —— 前端产物不完整，已中止（避免发布空白页）" >&2
    exit 1
fi
if [[ ! -f "$JAR_PATH" ]]; then
    echo "缺少 $JAR_PATH —— 后端 jar 不存在，已中止" >&2
    exit 1
fi
echo "    dist/index.html OK；jar OK"

# ---------------------------------------------------------------- [5/6] 重建镜像
step "[5/6] 重建 app / nginx 镜像（关键：不重建就还是旧页面）"
if [[ "$NO_CACHE" -eq 1 ]]; then
    docker compose build --no-cache app nginx
else
    docker compose build app nginx
fi

# ---------------------------------------------------------------- [6/6] 启动
step "[6/6] 启动全部服务"
docker compose up -d
docker compose ps

# ---------------------------------------------------------------- 一致性校验
step "校验：容器内 index.html 是否与宿主机新产物一致"
if command -v md5sum >/dev/null 2>&1; then
    LOCAL_HASH="$(md5sum "$DIST_INDEX" | awk '{print $1}')"
    REMOTE_LINE=""
    for _ in $(seq 1 10); do
        if REMOTE_LINE="$(docker exec shellforge-nginx md5sum /usr/share/nginx/html/index.html 2>/dev/null)"; then
            [[ -n "$REMOTE_LINE" ]] && break
        fi
        sleep 2
    done
    if [[ -n "$REMOTE_LINE" ]]; then
        REMOTE_HASH="$(echo "$REMOTE_LINE" | awk '{print $1}')"
        if [[ "$REMOTE_HASH" == "$LOCAL_HASH" ]]; then
            echo "    前端已生效：容器内 index.html 与宿主机一致 ($LOCAL_HASH)"
        else
            echo "    警告：容器内 ($REMOTE_HASH) != 宿主机 ($LOCAL_HASH)，镜像可能用了缓存；请用 --no-cache 重试"
        fi
    else
        echo "    暂无法读取容器内 index.html（nginx 可能还没起来），请执行 docker compose ps 查看状态"
    fi
else
    echo "    本机无 md5sum，跳过一致性校验"
fi

echo ""
echo "完成。访问 http://localhost ，浏览器按 Ctrl+F5 强制刷新。"
echo "常用：./restart.sh | ./restart.sh --skip-build | ./restart.sh --no-cache | ./restart.sh --stop-only"
