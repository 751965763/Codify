#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

usage() {
  printf '%s\n' '用法: deploy/scripts/backup.sh --maintenance --output /secure/backup/path' \
    '必须在已批准的全平台维护窗口执行；会停止 app、nginx、gitea、sandbox-manager 和 code-server。'
}
MODE=""
OUTPUT=""
while (($#)); do
  case "$1" in
    --maintenance) MODE=maintenance ;;
    --output) OUTPUT=${2:?缺少输出目录}; shift ;;
    -h|--help) usage; exit 0 ;;
    *) usage; exit 2 ;;
  esac
  shift
done
[[ "$MODE" == maintenance && -n "$OUTPUT" ]] || { usage >&2; exit 2; }
[[ -n "${CODIFY_DB_PASSWORD:-}" ]] || { printf '%s\n' '缺少 CODIFY_DB_PASSWORD' >&2; exit 2; }
SCRIPT_DIR=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
COMPOSE_FILE="$SCRIPT_DIR/../docker-compose.yml"
mkdir -p -- "$OUTPUT"
OUTPUT=$(cd -- "$OUTPUT" && pwd)
exec 9>"$OUTPUT/.backup.lock"
flock -n 9 || { printf '%s\n' '同一目录已有备份任务' >&2; exit 2; }
STAMP=$(date -u +%Y%m%dT%H%M%SZ)
TARGET="$OUTPUT/$STAMP"
mkdir -- "$TARGET"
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
    printf '%s\n' '备份完成，但维护前服务恢复失败，请立即人工处理。' >&2
    status=1
  elif ((status != 0)); then
    printf '%s\n' '备份失败，已尝试恢复维护前运行状态；请人工核对服务。' >&2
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

docker compose -f "$COMPOSE_FILE" exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --protocol=socket -uroot -e "FLUSH BINARY LOGS"' \
  >"$TARGET/flush-binlog.txt"
docker compose -f "$COMPOSE_FILE" exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysqldump --protocol=socket -uroot --single-transaction --source-data=2 --quick --routines --events --triggers --hex-blob --set-gtid-purged=OFF codify' \
  2>"$TARGET/dump-binlog-position.txt" | gzip -9 >"$TARGET/database.sql.gz.tmp"
mv -- "$TARGET/database.sql.gz.tmp" "$TARGET/database.sql.gz"
docker compose -f "$COMPOSE_FILE" exec -T mysql sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --protocol=socket -uroot -N -e "SHOW MASTER STATUS"' \
  >"$TARGET/binlog-end.tsv"

docker compose -f "$COMPOSE_FILE" exec -T mysql sh -c \
  'cd /var/lib/mysql && tar -czf - binlog.[0-9]* mysql-bin.index' \
  >"$TARGET/mysql-binlogs.tar.gz"

find_volume() {
  local suffix=$1 match name
  match=""
  while IFS= read -r name; do
    [[ "$name" == *"-$suffix" ]] || continue
    [[ -z "$match" ]] || { printf '%s\n' "卷匹配不唯一: $suffix" >&2; return 2; }
    match=$name
  done < <(docker volume ls --filter "label=com.docker.compose.project=$PROJECT" --format '{{.Name}}')
  [[ -n "$match" ]] || return 1
  printf '%s' "$match"
}
for entry in codify-workspaces codify-ide-data codify-git codify-archives codify-app-upload codify-published codify-gitea-data codify-minio-data; do
  if volume=$(find_volume "$entry"); then
    printf 'saving %s\n' "$entry"
    docker run --rm --pull=never -v "$volume:/source:ro" alpine:3.22 \
      tar -C /source -czf - . | gzip -9 >"$TARGET/$entry.tar.gz.tmp"
    mv -- "$TARGET/$entry.tar.gz.tmp" "$TARGET/$entry.tar.gz"
  elif [[ "$entry" == codify-minio-data \
      && "$(docker inspect -f '{{.State.Running}}' codify-minio 2>/dev/null || true)" != true ]]; then
    printf 'skipping inactive %s\n' "$entry"
  else
    printf '必需卷缺失: %s\n' "$entry" >&2
    exit 1
  fi
done
printf 'compose_project=%s\ncreated_utc=%s\n' "$PROJECT" "$STAMP" >"$TARGET/metadata.txt"
(
  cd -- "$TARGET"
  sha256sum ./* >SHA256SUMS
)
printf '%s\n' "$TARGET"
