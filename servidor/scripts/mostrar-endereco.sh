#!/usr/bin/env bash
# Mostra o endereco do painel no Tailscale.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
ip="$(tailscale ip -4 2>/dev/null | head -1 || true)"
echo
echo "Pronto. A primeira subida demora alguns minutos. Para acompanhar: docker logs -f minecraft"
echo "Painel: http://${ip:-IP-DO-TAILSCALE}:${PORTA_PAINEL:-8080}"
