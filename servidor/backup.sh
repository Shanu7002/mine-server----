#!/usr/bin/env bash
# Guarda o servidor inteiro (mundo, mods e config) em ~/backups-minecraft. Desliga o jogo enquanto copia.
# Os antigos nao sao apagados: de vez em quando, veja quanto espaco ocupam.
set -euo pipefail
cd "$(dirname "$0")"; . ./.env
destino="${BACKUPS:-$HOME/backups-minecraft}"; mkdir -p "$destino"
arquivo="$destino/minecraft-$(date +%F_%H-%M-%S).tar.gz"
ligado="$(docker compose ps -q --status running minecraft)"
ok=false
terminar() {
  local t=0; [ "$ok" = false ] || t="$(stat -c %s "$arquivo")"
  mkdir -p dados-painel  # o painel compara estas linhas com a pasta dos backups
  echo "{\"t\": $(date +%s), \"ok\": $ok, \"arquivo\": \"$(basename "$arquivo")\", \"tamanho\": $t}" >> dados-painel/backups.jsonl
  [ -z "$ligado" ] || docker compose start minecraft
}
trap terminar EXIT
[ -z "$ligado" ] || docker compose stop minecraft
tar czf "$arquivo.parcial" -C "$PASTA" .
mv "$arquivo.parcial" "$arquivo"
ok=true
echo "Backup pronto: $arquivo"
