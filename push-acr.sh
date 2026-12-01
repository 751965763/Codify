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

# 默认双站推送：杭州（历史默认）+ 上海（2026-12-01 新增）。
# 可用 CODIFY_ACR_REGISTRY 覆盖为单一 registry（填完整 namespace，如 registry.cn-hangzhou.aliyuncs.com/hbcit_linux）。
if [[ -n "${CODIFY_ACR_REGISTRY:-}" ]]; then
  REGISTRIES=("$CODIFY_ACR_REGISTRY")
else
  REGISTRIES=(
    registry.cn-hangzhou.aliyuncs.com/hbcit_linux
    registry.cn-shanghai.aliyuncs.com/hbcit_linux
  )
fi
[[ -f target/Codify-0.0.1-SNAPSHOT.jar ]] || {
  printf '%s\n' '缺少后端 jar，请先执行 Maven 打包' >&2; exit 2;
}
[[ -f frontend/apps/web-naive/dist/index.html ]] || {
  printf '%s\n' '缺少前端 dist，请先构建 web-naive' >&2; exit 2;
}
docker info >/dev/null

IMAGES=(codify-app codify-nginx codify-sandbox-manager codify-code-server)

# 先构建为本地 tag，再分别打标签推送到各站，避免重复 build
docker build -f Dockerfile -t "codify-app:$TAG" .
docker build -f Dockerfile.nginx -t "codify-nginx:$TAG" .
docker build -f deploy/sandbox-manager/Dockerfile -t "codify-sandbox-manager:$TAG" deploy/sandbox-manager
docker build -f deploy/sandbox-manager/Dockerfile.code-server -t "codify-code-server:$TAG" deploy/sandbox-manager

# --platform linux/amd64 推送单平台 manifest，避免 Docker 29 默认附带的 OCI
# attestation（application/vnd.oci.empty.v1+json）被 ACR 老网关拒绝。
# 单站失败不阻断其它站，最后汇总退出码。
push_failed=0
for reg in "${REGISTRIES[@]}"; do
  for image in "${IMAGES[@]}"; do
    docker tag "$image:$TAG" "$reg/$image:$TAG"
    if ! docker push --platform linux/amd64 "$reg/$image:$TAG"; then
      printf '推送失败：%s/%s:%s\n' "$reg" "$image" "$TAG" >&2
      push_failed=1
    fi
  done
done
printf '镜像已推送到 %d 个 registry（tag=%s）；服务器更新必须另行授权。\n' "${#REGISTRIES[@]}" "$TAG"
exit "$push_failed"
