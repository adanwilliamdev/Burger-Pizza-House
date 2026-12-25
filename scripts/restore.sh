#!/bin/sh
# Substitui TODO o banco pelo conteúdo de um backup. Pare a aplicação antes.
# Uso: sh /scripts/restore.sh /backups/bph-AAAAMMDD-HHMMSS.dump
set -eu
[ -f "${1:-}" ] || { echo "Uso: $0 /backups/arquivo.dump" >&2; exit 1; }
sql="$(mktemp)"
trap 'rm -f "$sql"' EXIT
pg_restore --no-owner --file="$sql" "$1"   # arquivo corrompido falha aqui, antes de apagar qualquer coisa
# tudo numa transação: se algo falhar, o banco fica como estava
psql -v ON_ERROR_STOP=1 --single-transaction -c 'DROP SCHEMA public CASCADE' -c 'CREATE SCHEMA public' -f "$sql" >/dev/null
echo "Restaurado: $1"
