# Backs up the database and the uploaded files into .\backups. Run from the repository root (stack must be running).
$ErrorActionPreference = "Stop"
$ts = Get-Date -Format "yyyyMMdd-HHmmss"
New-Item -ItemType Directory -Force -Path backups | Out-Null
docker compose exec -T db sh -c "pg_dump -U knowsphere -Fc knowsphere > /tmp/backup.dump"
docker compose cp db:/tmp/backup.dump "backups/knowsphere-$ts.dump"
docker compose exec -T db rm -f /tmp/backup.dump
docker compose cp backend:/app/data/uploads "backups/uploads-$ts"
Write-Host "Backup written: backups/knowsphere-$ts.dump and backups/uploads-$ts"
