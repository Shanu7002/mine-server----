#!/usr/bin/env bash
# Monta (ou atualiza) o servidor de Minecraft e o painel. Pode rodar quantas vezes quiser.
#   curl -fsSL https://raw.githubusercontent.com/Shanu7002/mine-server----/main/servidor/instalar.sh | bash
set -euo pipefail
REPO="${REPO:-https://github.com/Shanu7002/mine-server----.git}"

main() {
  local aqui; aqui="$(cd "$(dirname "${BASH_SOURCE[0]:-/}")" 2>/dev/null && pwd || true)"
  for c in docker curl git; do command -v $c >/dev/null || { echo "Falta instalar: $c"; exit 1; }; done
  docker compose version >/dev/null 2>&1 || { echo "Falta o Docker Compose (pacote docker-compose-plugin ou docker-compose-v2)."; exit 1; }
  docker info >/dev/null 2>&1 || { echo "O Docker nao respondeu. Veja se esta ligado e se o seu usuario esta no grupo docker."; exit 1; }

  # Chamado pelo curl: baixa o repositorio e continua por ele.
  if [ ! -f "$aqui/docker-compose.yml" ]; then
    local destino="$HOME/mine-server"
    if [ -d "$destino/.git" ]; then git -C "$destino" pull --ff-only
    else git clone --depth 1 "$REPO" "$destino"; fi
    exec bash "$destino/servidor/instalar.sh"
  fi
  cd "$aqui"

  configurar
  # shellcheck disable=SC1091
  . ./.env
  mkdir -p "$PASTA/mods" "$PASTA/config" "$BACKUPS" dados-painel
  baixar_mods
  liberar_porta
  trocar_mods
  docker compose up -d --force-recreate
  agendar_backup

  local ip; ip="$(tailscale ip -4 2>/dev/null | head -1 || true)"
  echo
  echo "Pronto. A primeira subida demora alguns minutos. Para acompanhar: docker logs -f minecraft"
  echo "Painel: http://${ip:-IP-DO-TAILSCALE}:${PORTA_PAINEL:-8080}"
}

perguntar() { # pergunta, resposta padrao. Le do teclado mesmo quando o script vem do curl.
  local r=""
  if { true </dev/tty; } 2>/dev/null; then read -r -p "$1 [$2]: " r </dev/tty || true; fi
  echo "${r:-$2}"
}

configurar() {
  [ -f .env ] && return
  local pasta online
  pasta="$(perguntar "Pasta do servidor (mundo, mods e config)" "$HOME/mcserver")"
  pasta="${pasta/#\~/$HOME}"
  online="$(sed -n 's/^online-mode=//p' "$pasta/server.properties" 2>/dev/null | tr -d '\r' || true)"
  [ -n "$online" ] || online="$(perguntar "Aceitar so contas originais? true ou false" "true")"
  case "$online" in true|false) ;; *) echo "Resposta invalida: use true ou false."; exit 1;; esac
  cat > .env <<EOF
# Configuracao desta maquina. Nao vai para o GitHub.
PASTA="$pasta"
BACKUPS="$HOME/backups-minecraft"
MEMORIA=12G
ONLINE_MODE=$online
DONO_UID=$(id -u)
DONO_GID=$(id -g)
PORTA_PAINEL=8080
EOF
  echo "Configuracao salva em $PWD/.env"
}

confere() { [ -f "$2" ] && echo "$1  $2" | sha1sum -c --status -; }

# Baixa e confere tudo numa pasta separada, antes de mexer no servidor.
baixar_mods() {
  novos="$PWD/dados-painel/mods-baixados"; mkdir -p "$novos"
  local sha arquivo origem n=0
  while read -r sha arquivo origem; do
    case "$sha" in ""|\#*) continue;; esac
    n=$((n+1))
    confere "$sha" "$novos/$arquivo" && continue
    if confere "$sha" "$PASTA/mods/$arquivo"; then cp "$PASTA/mods/$arquivo" "$novos/$arquivo"
    elif [ "$origem" = repo ]; then cp "../usuarios/mods/$arquivo" "$novos/$arquivo"
    elif [ "$origem" = servidor ]; then cp "mods-proprios/$arquivo" "$novos/$arquivo"
    else
      echo "Baixando $arquivo"
      curl -fsSL --retry 3 -o "$novos/$arquivo" "${CDN:-https://cdn.modrinth.com}/data/${origem%/*}/versions/${origem#*/}/${arquivo//+/%2B}" </dev/null
    fi
    confere "$sha" "$novos/$arquivo" || { echo "$arquivo veio diferente do esperado. Nada foi alterado no servidor. Rode de novo."; exit 1; }
  done < mods.txt
  echo "$n mods conferidos."
}

# O servidor antigo, criado com docker run, usa a mesma porta. Ele e parado, nao apagado.
liberar_porta() {
  local antigo
  if docker container inspect minecraft >/dev/null 2>&1 && [ -z "$(docker compose ps -aq minecraft)" ]; then
    echo "Ja existe um container chamado minecraft, criado de outro jeito. Rode: docker rename minecraft minecraft-antigo"; exit 1
  fi
  docker compose stop minecraft
  for antigo in $(docker ps --filter publish=25565 --format '{{.Names}}'); do
    echo "Parando o servidor antigo: $antigo"
    docker update --restart=no "$antigo" >/dev/null
    docker stop -t 120 "$antigo" >/dev/null
  done
}

# Deixa a pasta mods igual a mods.txt. O que sobrar vai para mods-antigos.
trocar_mods() {
  local f sha nome guarda; guarda="$PASTA/mods-antigos/$(date +%F_%H-%M-%S)"
  for f in "$PASTA"/mods/*.jar; do
    [ -e "$f" ] || continue
    nome="$(basename "$f")"
    if ! awk -v n="$nome" '$2==n{a=1} END{exit !a}' mods.txt; then
      mkdir -p "$guarda"; mv "$f" "$guarda/"; echo "Guardado em mods-antigos: $nome"
    fi
  done
  while read -r sha nome _; do
    case "$sha" in ""|\#*) continue;; esac
    confere "$sha" "$PASTA/mods/$nome" || cp "$novos/$nome" "$PASTA/mods/$nome"
  done < mods.txt
}

# Backup de todo dia as 5h. Para desligar, ponha BACKUP_AUTOMATICO=nao no .env e rode de novo.
agendar_backup() {
  local marca="# mine-server: backup automatico" atual
  if ! command -v crontab >/dev/null; then echo "Sem o cron, o backup automatico nao foi agendado. Instale com: sudo apt install cron"; return; fi
  atual="$(crontab -l 2>/dev/null | grep -vF "$marca" || true)"
  {
    [ -z "$atual" ] || printf '%s\n' "$atual"
    [ "${BACKUP_AUTOMATICO:-sim}" = nao ] || printf '30 * * * * bash "%s/backup-automatico.sh" %s\n' "$PWD" "$marca"
  } | crontab - || { echo "Nao consegui agendar o backup automatico."; return; }
  if [ "${BACKUP_AUTOMATICO:-sim}" = nao ]; then echo "Backup automatico: desligado."; return; fi
  echo "Backup automatico: todo dia as 5h de Brasilia, guardando os 3 ultimos."
  pgrep -x cron >/dev/null || pgrep -x crond >/dev/null || echo "Atencao: o cron esta parado. Ligue com: sudo systemctl enable --now cron"
}

main "$@"
