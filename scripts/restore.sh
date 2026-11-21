#!/usr/bin/env sh
# Restores a dump created by backup.sh. THIS REPLACES ALL CURRENT DATA.
# Usage: ./scripts/restore.sh backups/subalert-YYYYMMDD-HHMMSS.dump
set -eu
cd "$(dirname "$0")/.."
FILE="${1:?usage: restore.sh <dump-file>}"
[ -f "$FILE" ] || { echo "No such file: $FILE" >&2; exit 1; }

printf 'This will overwrite the current database with %s. Continue? [y/N] ' "$FILE"
read -r answer
[ "$answer" = "y" ] || [ "$answer" = "Y" ] || { echo "Aborted."; exit 1; }

docker compose stop backend
docker compose exec -T db pg_restore -U subalert -d subalert --clean --if-exists --no-owner < "$FILE"
docker compose start backend
echo "Restore finished."
