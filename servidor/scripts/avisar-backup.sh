#!/usr/bin/env bash
# Avisa no chat 30, 15 e 5 minutos antes do backup, e so termina as 5h.
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
espera() { local s=$(( $1 - $(date +%s) )); [ "$s" -le 0 ] || sleep "$s"; }
cinco="$(date -d "$(date +%F) 05:00:00" +%s)"
avisa "Backup às 5h. O servidor vai desligar por alguns minutos daqui a 30 minutos."
espera $((cinco - 900)); avisa "Backup em 15 minutos. O servidor vai desligar e volta sozinho."
espera $((cinco - 300)); avisa "Backup em 5 minutos. Vá para um lugar seguro."
espera "$cinco"
