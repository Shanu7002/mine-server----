#!/usr/bin/env bash
set -uo pipefail
export TZ='<-03>3' PATH="$PATH:/usr/local/bin:/usr/bin:/bin:/snap/bin"
# O cron chama de hora em hora: o notebook pode estar em outro fuso.
[ "${1:-}" = agora ] || [ "$(date +%H)" = 04 ] || exit 0
. "$(dirname "$0")/scripts/comum.sh" || exit 1
mkdir -p dados-painel
exec 8>dados-painel/automatico.lock; flock -n 8 || exit 0
[ "${1:-}" = agora ] || exec >dados-painel/backup-automatico.log 2>&1

[ "${1:-}" = agora ] || bash scripts/avisar-backup.sh
bash scripts/conferir-espaco.sh || exit 1
antes="$(automatico_mais_novo)"
mapa="$(jogo chunky progress || true)"
bash backup.sh automatico 8>&-; certo=$?
[[ "$mapa" != *"Task running"* ]] || bash scripts/continuar-mapa.sh
[ "$certo" = 0 ] || { diz "O backup falhou. Nenhum antigo foi apagado."; exit 1; }
bash scripts/apagar-backups-antigos.sh "$antes" || exit 1
diz "Pronto."
