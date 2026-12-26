#!/usr/bin/env bash
# Na primeira vez, faz as perguntas e cria o .env. Depois, so garante que as pastas existem.
set -euo pipefail
. "$(dirname "$0")/comum.sh"

perguntar() { # pergunta, resposta padrao. Le do teclado mesmo quando o script vem do curl.
  local r=""
  if { true </dev/tty; } 2>/dev/null; then read -r -p "$1 [$2]: " r </dev/tty || true; fi
  echo "${r:-$2}"
}

criar_env() {
  local pasta online padrao="$HOME/mine/mcserver"
  # Servidor de antes, solto no ~: usa ele. O mudar-pasta.sh leva para ~/mine.
  if [ -d "$HOME/mcserver" ] && [ ! -e "$padrao" ]; then padrao="$HOME/mcserver"; fi
  pasta="$(perguntar "Pasta do servidor (mundo, mods e config)" "$padrao")"
  pasta="${pasta/#\~/$HOME}"
  online="$(sed -n 's/^online-mode=//p' "$pasta/server.properties" 2>/dev/null | tr -d '\r' || true)"
  [ -n "$online" ] || online="$(perguntar "Aceitar so contas originais? true ou false" "true")"
  case "$online" in true|false) ;; *) echo "Resposta invalida: use true ou false."; exit 1;; esac
  cat > .env <<FIM
# Configuracao desta maquina. Nao vai para o GitHub.
PASTA="$pasta"
BACKUPS="$HOME/mine/backups-minecraft"
MEMORIA=12G
ONLINE_MODE=$online
DONO_UID=$(id -u)
DONO_GID=$(id -g)
PORTA_PAINEL=8080
FIM
  echo "Configuracao salva em $PWD/.env"
}

[ -f .env ] || criar_env
# shellcheck disable=SC1091
. ./.env
mkdir -p "$PASTA/mods" "$PASTA/config" "$BACKUPS" dados-painel
