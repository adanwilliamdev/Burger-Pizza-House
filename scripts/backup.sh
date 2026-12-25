#!/bin/sh
# Um backup do Postgres em /backups (formato do pg_restore) e limpeza dos antigos.
set -eu
umask 077
file="/backups/bph-$(date +%Y%m%d-%H%M%S).dump"
trap 'rm -f "$file.tmp"' EXIT
pg_dump --format=custom --file="$file.tmp"
pg_restore --list "$file.tmp" >/dev/null
mv "$file.tmp" "$file"
echo "Backup criado: $file"
# só apaga os antigos depois de um backup novo dar certo
find /backups -name 'bph-*.dump' -mtime +"${BACKUP_KEEP_DAYS:-14}" -delete
