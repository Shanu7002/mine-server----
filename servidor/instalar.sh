#!/usr/bin/env bash
# Monta (ou atualiza) o servidor de Minecraft e o painel. Pode rodar quantas vezes quiser.
#   curl -fsSL https://raw.githubusercontent.com/Shanu7002/mine-server----/main/servidor/instalar.sh | bash
# Este arquivo so chama os passos, em ordem. Cada passo e um script da pasta scripts. Se um falhar, para ali.
set -euo pipefail
REPO="${REPO:-https://github.com/Shanu7002/mine-server----.git}"

main() {
  local aqui; aqui="$(cd "$(dirname "${BASH_SOURCE[0]:-/}")" 2>/dev/null && pwd || true)"
  if [ ! -f "$aqui/docker-compose.yml" ]; then baixar_repositorio; fi
  cd "$aqui"

  bash scripts/conferir-programas.sh
  bash scripts/configurar.sh
  bash scripts/agendar-backup.sh   # logo no comeco: se o repositorio mudou de lugar, o cron tem que saber
  bash scripts/agendar-atualizacao.sh
  bash scripts/mudar-pasta.sh
  bash scripts/baixar-mods.sh
  bash scripts/parar-servidor.sh
  bash scripts/trocar-mods.sh
  bash scripts/por-skins.sh
  docker compose up -d --force-recreate
  bash scripts/mostrar-endereco.sh
}

# Chamado pelo curl, os outros scripts ainda nao existem: baixa o repositorio e continua por ele.
baixar_repositorio() {
  local destino="$HOME/mine/mine-server" antigo="$HOME/mine-server"
  command -v git >/dev/null || { echo "Falta instalar: git"; exit 1; }
  mkdir -p "$HOME/mine"
  # Antes ele ficava solto no ~. Vai junto o que so existe no notebook: .env e dados-painel.
  if [ -d "$antigo/.git" ] && [ ! -e "$destino" ]; then
    git -C "$antigo" pull --ff-only
    mv "$antigo" "$destino"; echo "Mudou de lugar: $antigo -> $destino"
  elif [ -d "$destino/.git" ]; then git -C "$destino" pull --ff-only
  else git clone --depth 1 "$REPO" "$destino"; fi
  exec bash "$destino/servidor/instalar.sh"
}

main "$@"
