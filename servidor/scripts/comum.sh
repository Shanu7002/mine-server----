cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 1
[ ! -f .env ] || . ./.env

MODS_BAIXADOS="$PWD/dados-painel/mods-baixados"
AUTOMATICOS="${BACKUPS:-$HOME/mine/backups-minecraft}/automaticos"

confere() { [ -f "$2" ] && echo "$1  $2" | sha1sum -c --status -; }

diz() { echo "$(date +'%F %T') $*"; }
jogo() { timeout 20 docker exec minecraft rcon-cli "$@" 2>/dev/null </dev/null; }
avisa() { diz "aviso: $1"; jogo tellraw @a "{\"text\":\"$1\",\"color\":\"gold\"}" >/dev/null || diz "o jogo nao respondeu ao aviso"; }
automatico_mais_novo() { find "$AUTOMATICOS" -maxdepth 1 -type f -name 'automatico-*.tar.gz' -printf '%f\n' | sort | tail -1; }
