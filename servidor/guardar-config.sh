#!/usr/bin/env bash
# Copia as configuracoes do servidor para config-salva/, para subir no GitHub.
# O repositorio e publico: senhas, enderecos, lista de jogadores e o modo de login ficam de fora.
set -euo pipefail
cd "$(dirname "$0")"; . ./.env
mkdir -p config-salva
cp -r "$PASTA/config" config-salva/
grep -viE '^(rcon\.|server-ip|online-mode|white-list|enforce-whitelist|management-server)|password|secret|token' "$PASTA/server.properties" > config-salva/server.properties
suspeitos="$(grep -rliE '(password|secret|token|api[-_]?key)[^a-z]*[:=]' config-salva/config || true)"
if [ -n "$suspeitos" ]; then echo "Olhe estes arquivos antes de publicar, porque podem ter senha:"; echo "$suspeitos"; fi
echo "Copiado para $PWD/config-salva. Para publicar: git add config-salva && git commit -m 'Atualiza config' && git push"
