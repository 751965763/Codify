#!/usr/bin/env bash
#
# 把本地 ShellForge 三个容器提交为镜像，推送到阿里云 ACR 公开仓库。
# 适用：Git Bash / WSL / macOS / Linux
#
# 仓库：registry.cn-hangzhou.aliyuncs.com/hbcit_linux/
# 镜像：shellforge-app / shellforge-nginx / shellforge-mysql
# 历史 v1.0 推送记录见 .workbuddy/memory/2026-09-15.md。
#
# 重要：dist / jar 是 COPY 进镜像的，不是挂载卷。若上次只跑了
# docker compose up -d（无 --build），容器仍是旧镜像，直接 commit 会把旧代码推上去。
# 因此本脚本默认先重建产物与镜像并重启容器，再做 commit + push。
#
# 凭据已存于 Docker Desktop credential store（AllanFeng），通常无需 docker login。
# 注意：docker commit 不捕获命名卷 mysql-data / app-upload，
# 业务数据迁移需另用 deploy/SQL/2data.sql（mysqldump）。
#
# 用法（仓库根目录）：
#   ./push-acr.sh                          默认 tag=v1.0，重建后推送三个镜像
#   ./push-acr.sh --skip-rebuild           容器已是最新，直接 commit + push
#   ./push-acr.sh --tag v1.1              推新 tag（需同步改 deploy/docker-compose.yml）
#   ./push-acr.sh --exclude-mysql         跳过 mysql 镜像（约 1.1GB）
#   ./push-acr.sh --help
#
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$ROOT"

TAG="v1.0"
SKIP_REBUILD=0
EXCLUDE_MYSQL=0

usage() {
    cat <<'EOF'
用法: ./push-acr.sh [选项]
  --tag <tag>         镜像标签，默认 v1.0（与 deploy/docker-compose.yml 一致）
  --skip-rebuild      跳过 build.sh 与 compose up -d --build，直接提交当前容器
  --exclude-mysql     不推送 mysql 镜像
  -h, --help          显示本帮助
EOF
}

while [[ $# -gt 0 ]]; do
    case "$1" in
        --tag)           TAG="$2"; shift 2 ;;
        --skip-rebuild)  SKIP_REBUILD=1; shift ;;
        --exclude-mysql) EXCLUDE_MYSQL=1; shift ;;
        -h|--help)       usage; exit 0 ;;
        *) echo "未知参数: $1" >&2; usage >&2; exit 1 ;;
    esac
done

# Docker 凭据按 registry 主机名存储（不含命名空间），docker login 也用主机名
REG_HOST="registry.cn-hangzhou.aliyuncs.com"
REG="$REG_HOST/hbcit_linux"
CONTAINERS=("shellforge-app" "shellforge-nginx" "shellforge-mysql")

step() { echo ""; echo "==> $*"; }

echo "ShellForge -> 阿里云 ACR 公开仓库 | tag=$TAG | registry=$REG"

# ---------------------------------------------------------------- [1/5]
step "[1/5] 检查 Docker daemon"
if ! docker info >/dev/null 2>&1; then
    echo "失败：Docker 未就绪，请先启动 Docker Desktop / Docker Engine" >&2
    exit 1
fi

# ---------------------------------------------------------------- [2/5]
step "[2/5] 检查 ACR 登录凭据"
if command -v docker-credential-desktop.exe >/dev/null 2>&1; then
    CREDS="$(docker-credential-desktop.exe list 2>/dev/null || true)"
    if [[ "$CREDS" == *"$REG_HOST"* ]]; then
        echo "    凭据已就绪（Docker Desktop credential store）"
    else
        echo "    警告：凭据列表中没有 $REG_HOST，push 可能失败；请先执行" >&2
        echo "        docker login --username=AllanFeng $REG_HOST" >&2
    fi
else
    echo "    未找到 credential helper，跳过检查（push 若报 unauthorized 请手动 docker login）"
fi

# ---------------------------------------------------------------- [3/5]
step "[3/5] 重建产物与容器（保证推上去的是最新代码）"
if [[ "$SKIP_REBUILD" -eq 1 ]]; then
    echo "    跳过重建（--skip-rebuild），直接提交当前运行中的容器"
else
    if [[ ! -f build.sh ]]; then
        echo "未找到 build.sh" >&2
        exit 1
    fi
    bash ./build.sh
    # --build 是关键：不重建镜像，容器仍用旧的 dist / jar
    docker compose up -d --build
fi

# ---------------------------------------------------------------- [4/5]
step "[4/5] 校验三个容器都在运行"
for c in "${CONTAINERS[@]}"; do
    if [[ "$EXCLUDE_MYSQL" -eq 1 && "$c" == "shellforge-mysql" ]]; then continue; fi
    state="$(docker inspect --format '{{.State.Running}}' "$c" 2>/dev/null || true)"
    if [[ "$state" != "true" ]]; then
        echo "容器 $c 不存在或未运行，请先执行 docker compose up -d --build" >&2
        exit 1
    fi
    echo "    $c OK"
done

# ---------------------------------------------------------------- [5/5]
step "[5/5] docker commit + docker push"
for c in "${CONTAINERS[@]}"; do
    if [[ "$EXCLUDE_MYSQL" -eq 1 && "$c" == "shellforge-mysql" ]]; then continue; fi
    target="$REG/$c:$TAG"
    echo "---- $c -> $target"
    docker commit "$c" "$target"
    docker push "$target"
done

echo ""
echo "完成。三镜像已推送到 $REG（tag=$TAG）。"
echo "目标服务器更新（同名 tag 被覆盖，必须显式 pull）："
echo "    cd deploy && docker compose pull && docker compose up -d"
echo "提示：docker commit 不含 mysql-data / app-upload 卷数据；业务数据迁移用 deploy/SQL/2data.sql。"
