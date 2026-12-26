#!/usr/bin/env bash
# Volta um backup:  bash restaurar.sh ~/mine/backups-minecraft/minecraft-DATA.tar.gz
set -euo pipefail
[ $# = 1 ] && [ -f "$1" ] || { echo "Uso: bash restaurar.sh ARQUIVO.tar.gz"; exit 1; }
arquivo="$(realpath "$1")"; cd "$(dirname "$0")"; . ./.env
tar tzf "$arquivo" >/dev/null || { echo "Esse backup esta corrompido. Nada foi alterado."; exit 1; }
docker compose stop minecraft
if [ -d "$PASTA" ]; then velho="$PASTA-antes-$(date +%F_%H-%M-%S)"; mv "$PASTA" "$velho"; echo "O que estava antes ficou em $velho"; fi
mkdir -p "$PASTA"; tar xzf "$arquivo" -C "$PASTA"
docker compose up -d --force-recreate
echo "Restaurado."
