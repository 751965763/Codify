#!/usr/bin/env bash
set -Eeuo pipefail

ROOT=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
cd -- "$ROOT"
TAG=""
usage() {
  printf '%s\n' '用法: ./push-acr.sh --tag <版本标签>' \
    '先完成前端构建与 Maven 打包；脚本只构建和推送镜像，不提交容器、不重启服务。'
}
while (($#)); do
  case "$1" in
    --tag) TAG=${2:?缺少镜像标签}; shift 2 ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
  esac
done
[[ "$TAG" =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,127}$ ]] || { usage >&2; exit 2; }

# 默认上海 ACR（2026-12-01 起 212 会话登录的是上海实例）；可用 CODIFY_ACR_REGISTRY 覆盖
REGISTRY=${CODIFY_ACR_REGISTRY:-registry.cn-shanghai.aliyuncs.com/hbcit_linux}
[[ -f target/Codify-0.0.1-SNAPSHOT.jar ]] || {
  printf '%s\n' '缺少后端 jar，请先执行 Maven 打包' >&2; exit 2;
}
[[ -f frontend/apps/web-naive/dist/index.html ]] || {
  printf '%s\n' '缺少前端 dist，请先构建 web-naive' >&2; exit 2;
}
docker info >/dev/null

docker build -f Dockerfile -t "$REGISTRY/codify-app:$TAG" .
docker build -f Dockerfile.nginx -t "$REGISTRY/codify-nginx:$TAG" .
docker build -f deploy/sandbox-manager/Dockerfile \
  -t "$REGISTRY/codify-sandbox-manager:$TAG" deploy/sandbox-manager
docker build -f deploy/sandbox-manager/Dockerfile.code-server \
  -t "$REGISTRY/codify-code-server:$TAG" deploy/sandbox-manager

# --platform linux/amd64 推送单平台 manifest，避免 Docker 29 默认附带的 OCI
# attestation（application/vnd.oci.empty.v1+json）被 ACR 老网关拒绝
for image in codify-app codify-nginx codify-sandbox-manager codify-code-server; do
  docker push --platform linux/amd64 "$REGISTRY/$image:$TAG"
done
printf '镜像已推送：%s（tag=%s）；服务器更新必须另行授权。\n' "$REGISTRY" "$TAG"
