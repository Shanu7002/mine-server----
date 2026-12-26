#!/usr/bin/env bash
# Confere se o computador tem tudo que o servidor precisa.
set -euo pipefail
for c in docker curl git; do command -v $c >/dev/null || { echo "Falta instalar: $c"; exit 1; }; done
docker compose version >/dev/null 2>&1 || { echo "Falta o Docker Compose (pacote docker-compose-plugin ou docker-compose-v2)."; exit 1; }
docker info >/dev/null 2>&1 || { echo "O Docker nao respondeu. Veja se esta ligado e se o seu usuario esta no grupo docker."; exit 1; }
