#!/usr/bin/env bash
# Confere se o disco tem espaco para mais um backup. Sem espaco, avisa e termina com erro, sem desligar o jogo.
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
mkdir -p "$AUTOMATICOS" dados-painel || exit 1
ultimo="$(automatico_mais_novo)"
if [ -n "$ultimo" ]; then precisa=$(( $(stat -c %s "$AUTOMATICOS/$ultimo") / 1024 * 5 / 4 )); else precisa="$(du -sk "$PASTA" | cut -f1)"; fi
livre="$(df -Pk "$AUTOMATICOS" | awk 'NR==2{print $4}')"
[ "$livre" -lt $((precisa + 2097152)) ] || exit 0
diz "Pouco espaco: $((livre / 1048576)) GB livres. Backup nao feito, nada foi apagado."
echo "{\"t\": $(date +%s), \"ok\": false, \"arquivo\": \"automatico-$(date +%F_%H-%M-%S).tar.gz\", \"tamanho\": 0}" >> dados-painel/backups.jsonl
avisa backup.sem_espaco "Backup canceled: the server disk is almost full."
exit 1
