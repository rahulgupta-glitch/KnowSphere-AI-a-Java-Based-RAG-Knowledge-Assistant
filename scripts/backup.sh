#!/bin/sh
# Backs up the database and the uploaded files into ./backups. Run from the repository root (stack must be running).
set -eu
TS="$(date +%Y%m%d-%H%M%S)"
mkdir -p backups
docker compose exec -T db sh -c 'pg_dump -U knowsphere -Fc knowsphere > /tmp/backup.dump'
docker compose cp db:/tmp/backup.dump "backups/knowsphere-$TS.dump"
docker compose exec -T db rm -f /tmp/backup.dump
docker compose cp backend:/app/data/uploads "backups/uploads-$TS"
echo "Backup written: backups/knowsphere-$TS.dump and backups/uploads-$TS"
