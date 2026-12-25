#!/bin/sh
# Faz um backup ao subir e depois um por dia; se falhar, tenta de novo em 1 hora.
while true; do
  if sh /scripts/backup.sh; then
    sleep 86400
  else
    echo "ERRO: o backup falhou" >&2
    sleep 3600
  fi
done
