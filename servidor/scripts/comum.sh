# O que os outros scripts usam. Nao roda sozinho: eles carregam este arquivo no comeco.
# Entra na pasta servidor e le o .env.
cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 1
# shellcheck disable=SC1091
[ ! -f .env ] || . ./.env

MODS_BAIXADOS="$PWD/dados-painel/mods-baixados"
AUTOMATICOS="${BACKUPS:-$HOME/mine/backups-minecraft}/automaticos"

confere() { [ -f "$2" ] && echo "$1  $2" | sha1sum -c --status -; }   # sha1, arquivo

diz() { echo "$(date +'%F %T') $*"; }
jogo() { timeout 20 docker exec minecraft rcon-cli "$@" 2>/dev/null </dev/null; }
# chave, texto em ingles. A chave esta em telemetria/painel-mod/data: cada jogador ve no idioma dele.
avisa() { diz "aviso: $2"; jogo tellraw @a "{\"translate\":\"$1\",\"fallback\":\"$2\",\"color\":\"gold\"}" >/dev/null || diz "o jogo nao respondeu ao aviso"; }
automatico_mais_novo() { find "$AUTOMATICOS" -maxdepth 1 -type f -name 'automatico-*.tar.gz' -printf '%f\n' | sort | tail -1; }
