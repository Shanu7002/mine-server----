#!/usr/bin/env bash
# Espera o jogo voltar, por ate 10 minutos, e manda o Chunky continuar o mapa.
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
for _ in $(seq 60); do jogo list >/dev/null && break; sleep 10; done
jogo chunky continue >/dev/null && diz "Chunky voltou a gerar o mapa."
