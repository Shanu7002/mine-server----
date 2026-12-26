#!/usr/bin/env bash
# Apaga os backups automaticos que passarem de 3, so depois de conferir a copia nova.
# Recebe o nome do mais novo de antes do backup, para saber se apareceu outro.
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
GUARDAR=3
[ $# = 1 ] || { echo "Este script e chamado pelo backup-automatico.sh. Nada foi apagado."; exit 1; }
novo="$(automatico_mais_novo)"
if [ -z "$novo" ] || [ "$novo" = "$1" ] || ! gzip -t "$AUTOMATICOS/$novo"; then
  diz "Nao achei uma copia nova boa. Nenhum antigo foi apagado."; exit 1
fi
find "$AUTOMATICOS" -maxdepth 1 -type f -printf '%f\n' |
  grep -E '^automatico-[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}\.tar\.gz$' | sort | head -n -"$GUARDAR" |
  while read -r velho; do
    rm -f -- "${AUTOMATICOS:?}/${velho:?}" && echo "{\"apagado\": \"$velho\"}" >> dados-painel/backups.jsonl && diz "Apagado o automatico antigo: $velho"
  done
exit 0
