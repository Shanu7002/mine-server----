#!/usr/bin/env bash
# Deixa a pasta mods do servidor igual a mods.txt. O que sobrar vai para mods-antigos.
# Usa o que o baixar-mods.sh baixou, com o servidor parado.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
guarda="$PASTA/mods-antigos/$(date +%F_%H-%M-%S)"
for f in "$PASTA"/mods/*.jar; do
  [ -e "$f" ] || continue
  nome="$(basename "$f")"
  if ! awk -v n="$nome" '$2==n{a=1} END{exit !a}' mods.txt; then
    mkdir -p "$guarda"; mv "$f" "$guarda/"; echo "Guardado em mods-antigos: $nome"
  fi
done
while read -r sha nome _; do
  case "$sha" in ""|\#*) continue;; esac
  confere "$sha" "$PASTA/mods/$nome" || cp "$MODS_BAIXADOS/$nome" "$PASTA/mods/$nome"
done < mods.txt
