#!/usr/bin/env bash
set -Eeuo pipefail

usage() {
  printf '%s\n' '用法: deploy/scripts/migrate-volume-ownership.sh --maintenance --backup /secure/backup/path' \
    '仅用于已批准的维护窗口；先完成并校验备份，再将共享卷统一为 UID 10001、GID 0。'
}
MODE=""
BACKUP=""
while (($#)); do
  case "$1" in
    --maintenance) MODE=maintenance ;;
    --backup) BACKUP=${2:?缺少备份目录}; shift ;;
    -h|--help) usage; exit 0 ;;
    *) usage >&2; exit 2 ;;
  esac
  shift
done
[[ "$MODE" == maintenance && -n "$BACKUP" && -d "$BACKUP" ]] || { usage >&2; exit 2; }
BACKUP=$(cd -- "$BACKUP" && pwd)
(cd -- "$BACKUP" && sha256sum -c SHA256SUMS)
for entry in codify-workspaces codify-ide-data codify-git codify-archives codify-app-upload codify-published; do
  [[ -s "$BACKUP/$entry.tar.gz" ]] || { printf '备份缺少必需卷: %s\n' "$entry" >&2; exit 2; }
done
SCRIPT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
COMPOSE_FILE="$SCRIPT_DIR/../docker-compose.yml"
PROJECT=${COMPOSE_PROJECT_NAME:-codify}
[[ "$PROJECT" =~ ^[A-Za-z0-9_-]+$ ]] || { printf '%s\n' 'Compose 项目名不合法' >&2; exit 2; }
IDE_IDS=()
STARTED=""

wait_for_app_health() {
  local i
  for ((i=0; i<45; i++)); do
    [[ "$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{end}}' codify-app 2>/dev/null || true)" == healthy ]] \
      && return 0
    sleep 2
  done
  return 1
}

rollback_start() {
  local status=$? recovery_failed=false
  trap - EXIT INT TERM
  if ((${#IDE_IDS[@]})); then
    docker start "${IDE_IDS[@]}" >/dev/null 2>&1 || recovery_failed=true
  fi
  if [[ -n "$STARTED" ]]; then
    docker compose -f "$COMPOSE_FILE" start $STARTED >/dev/null 2>&1 || recovery_failed=true
    for service in $STARTED; do
      [[ "$(docker inspect -f '{{.State.Running}}' "codify-$service" 2>/dev/null || true)" == true ]] \
        || recovery_failed=true
    done
    [[ " $STARTED " != *' app '* ]] || wait_for_app_health || recovery_failed=true
  fi
  if ((status == 0 && recovery_failed)); then
    printf '%s\n' '属主迁移完成，但服务恢复失败，请立即人工处理。' >&2
    status=1
  elif ((status != 0)); then
    printf '%s\n' '属主迁移失败，已尝试恢复维护前运行状态；请人工核对服务。' >&2
  fi
  exit "$status"
}
trap rollback_start EXIT
trap 'exit 130' INT
trap 'exit 143' TERM

mapfile -t IDE_IDS < <(docker ps -q --filter label=codify.ide=code-server)
if ((${#IDE_IDS[@]})); then
  docker stop -t 30 "${IDE_IDS[@]}" >/dev/null
fi
for service in app nginx gitea sandbox-manager minio; do
  if [[ "$(docker inspect -f '{{.State.Running}}' "codify-$service" 2>/dev/null || true)" == true ]]; then
    docker compose -f "$COMPOSE_FILE" stop -t 30 "$service" >/dev/null
    STARTED+=" $service"
  fi
done

find_volume() {
  local suffix=$1 match name
  match=""
  while IFS= read -r name; do
    [[ "$name" == *"-$suffix" ]] || continue
    [[ -z "$match" ]] || { printf '%s\n' "卷匹配不唯一: $suffix" >&2; return 2; }
    match=$name
  done < <(docker volume ls --filter "label=com.docker.compose.project=$PROJECT" --format '{{.Name}}')
  [[ -n "$match" ]] || { printf '必需卷缺失: %s\n' "$suffix" >&2; return 1; }
  printf '%s' "$match"
}
for entry in codify-workspaces codify-ide-data codify-git codify-archives codify-app-upload codify-published; do
  volume=$(find_volume "$entry")
  printf 'migrating %s\n' "$entry"
  docker run --rm --pull=never -v "$volume:/source" alpine:3.22 sh -c \
    'chown -hR 10001:0 /source && find /source -type d -exec chmod g=u {} +'
done
printf '%s\n' '共享卷属主迁移完成；请验证工作区、IDE、上传与发布功能。'
