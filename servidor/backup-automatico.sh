#!/usr/bin/env bash
# Backup de todo dia as 5h de Brasilia, com avisos no chat 30, 15 e 5 minutos antes. Guarda os 3 ultimos.
# So mexe na subpasta automaticos. Os backups feitos a mao, com o backup.sh, nunca sao tocados.
# O instalar.sh agenda no cron, de hora em hora: quem confere a hora e este arquivo, porque o notebook
# pode estar em outro fuso. Para fazer um na hora, sem esperar: bash backup-automatico.sh agora
# Este arquivo so chama os passos, em ordem. Cada passo e um script da pasta scripts.
set -uo pipefail
export TZ='<-03>3' PATH="$PATH:/usr/local/bin:/usr/bin:/bin:/snap/bin"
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
# O Chunky para quando o jogo desliga. Se estava gerando mapa, manda continuar.
[[ "$mapa" != *"Task running"* ]] || bash scripts/continuar-mapa.sh
[ "$certo" = 0 ] || { diz "O backup falhou. Nenhum antigo foi apagado."; exit 1; }
bash scripts/apagar-backups-antigos.sh "$antes" || exit 1
diz "Pronto."
