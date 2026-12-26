#!/usr/bin/env bash
set -Eeuo pipefail
. "$(dirname "$0")/comum.sh"

solta() { [ -d "$1" ] && [ "$(dirname "$1")" = "$HOME" ] && [ "$1" != "$HOME/mine" ]; }
mudar() {
  local novo; novo="$HOME/mine/$(basename "$2")"
  mv "$2" "$novo"
  sed -i "s|^$1=.*|$1=\"$novo\"|" .env || { mv "$novo" "$2"; return 1; }
  echo "Mudou de lugar: $2 -> $novo"
}

mover=()
if solta "$PASTA"; then mover+=(PASTA); fi
if solta "$BACKUPS"; then mover+=(BACKUPS); fi
[ ${#mover[@]} -gt 0 ] || exit 0

for nome in "${mover[@]}"; do
  novo="$HOME/mine/$(basename "${!nome}")"
  [ ! -e "$novo" ] || { echo "Ja existe $novo. Nao mexi no servidor: veja qual das duas e a certa, ${!nome} ou ela."; exit 1; }
done
exec 8>dados-painel/automatico.lock 9>dados-painel/backup.lock
{ flock -n 8 && flock -n 9; } || { echo "Tem um backup rodando. Nao mexi no servidor: espere acabar e rode de novo."; exit 1; }

bash scripts/parar-servidor.sh
docker compose stop painel
trap 'echo "Nao consegui mudar as pastas. Ligando o servidor de novo com o que deu certo."; docker compose up -d' ERR
mkdir -p "$HOME/mine"
for nome in "${mover[@]}"; do mudar "$nome" "${!nome}"; done
