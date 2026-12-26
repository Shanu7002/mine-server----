#!/usr/bin/env bash
# Para o Minecraft e libera a porta dele.
# O servidor antigo, criado com docker run, usa a mesma porta. Ele e parado, nao apagado.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
if docker container inspect minecraft >/dev/null 2>&1 && [ -z "$(docker compose ps -aq minecraft)" ]; then
  echo "Ja existe um container chamado minecraft, criado de outro jeito. Rode: docker rename minecraft minecraft-antigo"; exit 1
fi
docker compose stop minecraft
for antigo in $(docker ps --filter publish=25565 --format '{{.Names}}'); do
  echo "Parando o servidor antigo: $antigo"
  docker update --restart=no "$antigo" >/dev/null
  docker stop -t 120 "$antigo" >/dev/null
done
