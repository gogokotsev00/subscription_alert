#!/usr/bin/env sh
# Creates a compressed, consistent PostgreSQL dump in ./backups (or the directory given as $1).
# Usage: ./scripts/backup.sh [target-dir]     (keeps the newest $KEEP dumps, default 14)
set -eu
cd "$(dirname "$0")/.."
TARGET="${1:-backups}"
KEEP="${KEEP:-14}"
mkdir -p "$TARGET"
FILE="$TARGET/subalert-$(date +%Y%m%d-%H%M%S).dump"

docker compose exec -T db pg_dump -U subalert -d subalert --format=custom > "$FILE"
echo "Backup written to $FILE"

ls -1t "$TARGET"/subalert-*.dump 2>/dev/null | tail -n +"$((KEEP + 1))" | xargs -r rm --
