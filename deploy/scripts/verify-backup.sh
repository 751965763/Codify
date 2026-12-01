#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
BACKUP=${1:?用法: verify-backup.sh <backup-directory>}
[[ -n "${CODIFY_DB_PASSWORD:-}" ]] || { printf '%s\n' '缺少隔离恢复演练所需 CODIFY_DB_PASSWORD' >&2; exit 2; }
[[ -d "$BACKUP" ]] || { printf '%s\n' '备份目录不存在' >&2; exit 2; }
BACKUP=$(cd -- "$BACKUP" && pwd)
(cd -- "$BACKUP" && sha256sum -c SHA256SUMS)
for archive in "$BACKUP"/*.tar.gz; do
  [[ -f "$archive" ]] || { printf '%s\n' '缺少卷归档' >&2; exit 1; }
  gzip -t "$archive"
  entries=$(tar -tzf "$archive" | wc -l)
  ((entries > 0)) || { printf '空归档: %s\n' "$archive" >&2; exit 1; }
done
for entry in codify-workspaces codify-ide-data codify-git codify-archives codify-app-upload codify-published codify-gitea-data; do
  [[ -f "$BACKUP/$entry.tar.gz" ]] || { printf '缺少必需卷归档: %s\n' "$entry" >&2; exit 1; }
done
[[ -s "$BACKUP/database.sql.gz" ]] || { printf '%s\n' '缺少数据库备份' >&2; exit 1; }
gzip -t "$BACKUP/database.sql.gz"
[[ -s "$BACKUP/dump-binlog-position.txt" && -s "$BACKUP/binlog-end.tsv" ]] \
  || { printf '%s\n' '缺少一致性备份的 binlog 位置' >&2; exit 1; }
CONTAINER="codify-restore-check-$$"
TEMP=$(mktemp -d)
cleanup() {
  local status=$?
  trap - EXIT INT TERM
  docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
  rm -rf -- "$TEMP"
  exit "$status"
}
trap cleanup EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
docker run -d --name "$CONTAINER" --network none \
  -e MYSQL_ROOT_PASSWORD="$CODIFY_DB_PASSWORD" -e MYSQL_DATABASE=codify \
  mysql:8 --skip-name-resolve >/dev/null
ready=false
for ((i=0; i<60; i++)); do
  if docker exec "$CONTAINER" sh -c \
      'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysqladmin ping --protocol=socket -uroot --silent' >/dev/null 2>&1; then
    ready=true
    break
  fi
  sleep 2
done
[[ "$ready" == true ]] || { printf '%s\n' '隔离 MySQL 未就绪' >&2; exit 1; }
gzip -dc "$BACKUP/database.sql.gz" | docker exec -i "$CONTAINER" sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --protocol=socket -uroot codify'
count=$(docker exec "$CONTAINER" sh -c \
  'MYSQL_PWD="$MYSQL_ROOT_PASSWORD" exec mysql --protocol=socket -uroot -N -e "SELECT COUNT(*) FROM flyway_schema_history" codify')
[[ "$count" =~ ^[0-9]+$ && "$count" -gt 0 ]] || { printf '%s\n' 'Flyway 历史恢复校验失败' >&2; exit 1; }
printf '校验通过: SHA256、压缩归档、MySQL 恢复、%s 条迁移历史\n' "$count"
