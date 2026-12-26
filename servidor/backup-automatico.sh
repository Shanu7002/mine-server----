#!/usr/bin/env bash
# Backup de todo dia as 5h de Brasilia, com avisos no chat 30, 15 e 5 minutos antes. Guarda os 3 ultimos.
# So mexe na subpasta automaticos. Os backups feitos a mao, com o backup.sh, nunca sao tocados.
# O instalar.sh agenda no cron, de hora em hora: quem confere a hora e este arquivo, porque o notebook
# pode estar em outro fuso. Para fazer um na hora, sem esperar: bash backup-automatico.sh agora
set -uo pipefail
export TZ='<-03>3' PATH="$PATH:/usr/local/bin:/usr/bin:/bin:/snap/bin"
GUARDAR=3
cd "$(dirname "$0")" || exit 1
[ "${1:-}" = agora ] || [ "$(date +%H)" = 04 ] || exit 0
. ./.env
mkdir -p dados-painel
exec 8>dados-painel/automatico.lock; flock -n 8 || exit 0
[ "${1:-}" = agora ] || exec >dados-painel/backup-automatico.log 2>&1
diz() { echo "$(date +'%F %T') $*"; }
jogo() { timeout 20 docker exec minecraft rcon-cli "$@" 2>/dev/null </dev/null; }
avisa() { diz "aviso: $1"; jogo tellraw @a "{\"text\":\"$1\",\"color\":\"gold\"}" >/dev/null || diz "o jogo nao respondeu ao aviso"; }
espera() { local s=$(( $1 - $(date +%s) )); [ "$s" -le 0 ] || sleep "$s"; }

if [ "${1:-}" != agora ]; then
  cinco="$(date -d "$(date +%F) 05:00:00" +%s)"
  avisa "Backup às 5h. O servidor vai desligar por alguns minutos daqui a 30 minutos."
  espera $((cinco - 900)); avisa "Backup em 15 minutos. O servidor vai desligar e volta sozinho."
  espera $((cinco - 300)); avisa "Backup em 5 minutos. Vá para um lugar seguro."
  espera "$cinco"
fi

# Sem espaco para a copia, nem desliga o jogo.
pasta="${BACKUPS:-$HOME/backups-minecraft}/automaticos"; mkdir -p "$pasta" || exit 1
mais_novo() { find "$pasta" -maxdepth 1 -type f -name 'automatico-*.tar.gz' -printf '%f\n' | sort | tail -1; }
ultimo="$(mais_novo)"
if [ -n "$ultimo" ]; then precisa=$(( $(stat -c %s "$pasta/$ultimo") / 1024 * 5 / 4 )); else precisa="$(du -sk "$PASTA" | cut -f1)"; fi
livre="$(df -Pk "$pasta" | awk 'NR==2{print $4}')"
if [ "$livre" -lt $((precisa + 2097152)) ]; then
  diz "Pouco espaco: $((livre / 1048576)) GB livres. Backup nao feito, nada foi apagado."
  echo "{\"t\": $(date +%s), \"ok\": false, \"arquivo\": \"automatico-$(date +%F_%H-%M-%S).tar.gz\", \"tamanho\": 0}" >> dados-painel/backups.jsonl
  avisa "Backup cancelado: o disco do notebook está quase cheio."
  exit 1
fi

chunky="$(jogo chunky progress || true)"
bash backup.sh automatico 8>&-; certo=$?

# O Chunky para quando o jogo desliga. Se estava gerando mapa, manda continuar.
if [[ "$chunky" == *"Task running"* ]]; then
  for _ in $(seq 60); do jogo list >/dev/null && break; sleep 10; done
  jogo chunky continue >/dev/null && diz "Chunky voltou a gerar o mapa."
fi
[ "$certo" = 0 ] || { diz "O backup falhou. Nenhum antigo foi apagado."; exit 1; }

# So depois de conferir a copia nova, apaga os automaticos que passarem de 3.
novo="$(mais_novo)"
if [ -z "$novo" ] || [ "$novo" = "$ultimo" ] || ! gzip -t "$pasta/$novo"; then
  diz "Nao achei uma copia nova boa. Nenhum antigo foi apagado."; exit 1
fi
find "$pasta" -maxdepth 1 -type f -printf '%f\n' |
  grep -E '^automatico-[0-9]{4}-[0-9]{2}-[0-9]{2}_[0-9]{2}-[0-9]{2}-[0-9]{2}\.tar\.gz$' | sort | head -n -"$GUARDAR" |
  while read -r velho; do
    rm -f -- "${pasta:?}/${velho:?}" && echo "{\"apagado\": \"$velho\"}" >> dados-painel/backups.jsonl && diz "Apagado o automatico antigo: $velho"
  done
diz "Pronto."
