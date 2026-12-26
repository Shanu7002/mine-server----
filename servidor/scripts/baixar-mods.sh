#!/usr/bin/env bash
# Baixa e confere os mods de mods.txt numa pasta separada. Nao mexe no servidor.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
mkdir -p "$MODS_BAIXADOS"
n=0
while read -r sha arquivo origem; do
  case "$sha" in ""|\#*) continue;; esac
  n=$((n+1))
  novo="$MODS_BAIXADOS/$arquivo"
  confere "$sha" "$novo" && continue
  if confere "$sha" "$PASTA/mods/$arquivo"; then cp "$PASTA/mods/$arquivo" "$novo"
  elif [ "$origem" = repo ]; then cp "../usuarios/mods/$arquivo" "$novo"
  elif [ "$origem" = servidor ]; then cp "mods-proprios/$arquivo" "$novo"
  else
    echo "Baixando $arquivo"
    curl -fsSL --retry 3 -o "$novo" "${CDN:-https://cdn.modrinth.com}/data/${origem%/*}/versions/${origem#*/}/${arquivo//+/%2B}" </dev/null
  fi
  confere "$sha" "$novo" || { echo "$arquivo veio diferente do esperado. Nada foi alterado no servidor. Rode de novo."; exit 1; }
done < mods.txt
echo "$n mods conferidos."
