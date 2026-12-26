#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"; . ./.env
destino="${BACKUPS:-$HOME/mine/backups-minecraft}"; nome=minecraft
[ "${1:-}" != automatico ] || { destino="$destino/automaticos"; nome=automatico; }
mkdir -p "$destino" dados-painel
exec 9>dados-painel/backup.lock; flock -n 9 || { echo "Ja tem um backup rodando."; exit 1; }
arquivo="$destino/$nome-$(date +%F_%H-%M-%S).tar.gz"
ligado="$(docker compose ps -q --status running minecraft)"
ok=false
terminar() {
  local t=0; [ "$ok" = false ] || t="$(stat -c %s "$arquivo")"
  rm -f -- "${arquivo:?}.parcial"
  echo "{\"t\": $(date +%s), \"ok\": $ok, \"arquivo\": \"$(basename "$arquivo")\", \"tamanho\": $t}" >> dados-painel/backups.jsonl
  [ -z "$ligado" ] || docker compose start minecraft
}
trap terminar EXIT
[ -z "$ligado" ] || docker compose stop minecraft
tar czf "$arquivo.parcial" -C "$PASTA" .
mv "$arquivo.parcial" "$arquivo"
ok=true
echo "Backup pronto: $arquivo"
