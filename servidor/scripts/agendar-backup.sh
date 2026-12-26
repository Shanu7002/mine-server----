#!/usr/bin/env bash
# Poe o backup-automatico.sh no cron. Para desligar, ponha BACKUP_AUTOMATICO=nao no .env e rode o instalar.sh.
# Sem o cron, so avisa: o servidor funciona igual.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
marca="# mine-server: backup automatico"
if ! command -v crontab >/dev/null; then echo "Sem o cron, o backup automatico nao foi agendado. Instale com: sudo apt install cron"; exit 0; fi
atual="$(crontab -l 2>/dev/null | grep -vF "$marca" || true)"
{
  [ -z "$atual" ] || printf '%s\n' "$atual"
  [ "${BACKUP_AUTOMATICO:-sim}" = nao ] || printf '30 * * * * bash "%s/backup-automatico.sh" %s\n' "$PWD" "$marca"
} | crontab - || { echo "Nao consegui agendar o backup automatico."; exit 0; }
if [ "${BACKUP_AUTOMATICO:-sim}" = nao ]; then echo "Backup automatico: desligado."; exit 0; fi
echo "Backup automatico: todo dia as 5h de Brasilia, guardando os 3 ultimos."
pgrep -x cron >/dev/null || pgrep -x crond >/dev/null || echo "Atencao: o cron esta parado. Ligue com: sudo systemctl enable --now cron"
