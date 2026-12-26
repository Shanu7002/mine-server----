#!/usr/bin/env bash
set -uo pipefail
. "$(dirname "$0")/comum.sh" || exit 1
for _ in $(seq 60); do jogo list >/dev/null && break; sleep 10; done
jogo chunky continue >/dev/null && diz "Chunky voltou a gerar o mapa."
