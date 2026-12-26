#!/usr/bin/env bash
set -euo pipefail
REPO="${REPO:-https://github.com/Shanu7002/mine-server----.git}"

main() {
  local aqui; aqui="$(cd "$(dirname "${BASH_SOURCE[0]:-/}")" 2>/dev/null && pwd || true)"
  if [ ! -f "$aqui/docker-compose.yml" ]; then baixar_repositorio; fi
  cd "$aqui"

  bash scripts/conferir-programas.sh
  bash scripts/configurar.sh
  # Antes do mudar-pasta: se ele falhar, o cron ja aponta para o lugar novo do repositorio.
  bash scripts/agendar-backup.sh
  bash scripts/mudar-pasta.sh
  bash scripts/baixar-mods.sh
  bash scripts/parar-servidor.sh
  bash scripts/trocar-mods.sh
  docker compose up -d --force-recreate
  bash scripts/mostrar-endereco.sh
}

baixar_repositorio() {
  local destino="$HOME/mine/mine-server" antigo="$HOME/mine-server"
  command -v git >/dev/null || { echo "Falta instalar: git"; exit 1; }
  mkdir -p "$HOME/mine"
  if [ -d "$antigo/.git" ] && [ ! -e "$destino" ]; then
    git -C "$antigo" pull --ff-only
    mv "$antigo" "$destino"; echo "Mudou de lugar: $antigo -> $destino"
  elif [ -d "$destino/.git" ]; then git -C "$destino" pull --ff-only
  else git clone --depth 1 "$REPO" "$destino"; fi
  exec bash "$destino/servidor/instalar.sh"
}

main "$@"
