#!/usr/bin/env bash
# Poe o atualizacao-automatica.sh no cron. Para desligar, ponha ATUALIZACAO_AUTOMATICA=nao no .env e rode o instalar.sh.
# Sem o cron, so avisa: o servidor funciona igual.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
marca="# mine-server: atualizacao automatica"
if ! command -v crontab >/dev/null; then echo "Sem o cron, a atualizacao automatica nao foi agendada. Instale com: sudo apt install cron"; exit 0; fi
atual="$(crontab -l 2>/dev/null | grep -vF "$marca" || true)"
{
  [ -z "$atual" ] || printf '%s\n' "$atual"
  [ "${ATUALIZACAO_AUTOMATICA:-sim}" = nao ] || printf '*/5 * * * * bash "%s/atualizacao-automatica.sh" %s\n' "$PWD" "$marca"
} | crontab - || { echo "Nao consegui agendar a atualizacao automatica."; exit 0; }
if [ "${ATUALIZACAO_AUTOMATICA:-sim}" = nao ]; then echo "Atualizacao automatica: desligada."; exit 0; fi
echo "Atualizacao automatica: confere o GitHub de 5 em 5 minutos."
