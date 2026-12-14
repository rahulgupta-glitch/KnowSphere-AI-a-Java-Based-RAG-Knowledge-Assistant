#!/bin/sh
# Restores a database dump:  scripts/restore.sh backups/knowsphere-YYYYMMDD-HHMMSS.dump
# WARNING: replaces the current database contents. Uploaded files: copy backups/uploads-*/ back with `docker compose cp`.
set -eu
[ $# -eq 1 ] || { echo "usage: $0 <dump-file>"; exit 2; }
docker compose cp "$1" db:/tmp/restore.dump
docker compose exec -T db pg_restore -U knowsphere -d knowsphere --clean --if-exists --no-owner /tmp/restore.dump
docker compose exec -T db rm -f /tmp/restore.dump
docker compose restart backend
echo "Restored from $1"
