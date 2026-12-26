#!/usr/bin/env bash
# Avisa no chat 30, 15 e 5 minutos antes do backup, e so termina as 5h.
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
espera() { local s=$(( $1 - $(date +%s) )); [ "$s" -le 0 ] || sleep "$s"; }
cinco="$(date -d "$(date +%F) 05:00:00" +%s)"
avisa backup.30 "Backup at 5 AM. The server will go down for a few minutes, 30 minutes from now."
espera $((cinco - 900)); avisa backup.15 "Backup in 15 minutes. The server will shut down and come back on its own."
espera $((cinco - 300)); avisa backup.5 "Backup in 5 minutes. Get somewhere safe."
espera "$cinco"
