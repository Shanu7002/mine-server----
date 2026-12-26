#!/usr/bin/env bash
# Leva as skins da pasta skins para o Skin Restorer: /skin set grupo NOME. Cada PNG vira uma skin.
# Quem entra sem skin ganha uma delas. Mexe so nessa parte do config.json do mod, com o servidor parado.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
if ! command -v python3 >/dev/null; then echo "Sem o python3, as skins do grupo nao foram instaladas. O resto funciona igual."; exit 0; fi
destino="$PASTA/config/skinrestorer"
mkdir -p "$destino/skins"
cp skins/*.png "$destino/skins/"
python3 - "$destino" <<'PY' || echo "Nao consegui configurar as skins do grupo. O resto funciona igual."
import json, os, sys
pasta = sys.argv[1]
arquivo = os.path.join(pasta, "config.json")
config = {}
if os.path.exists(arquivo):
    with open(arquivo, encoding="utf-8") as f:
        config = json.load(f)
nomes = sorted(n[:-4] for n in os.listdir(os.path.join(pasta, "skins")) if n.endswith(".png"))
colecao = config.setdefault("providers", {}).setdefault("collection", {})
colecao.update(enabled=True, name="grupo",
               sources=[{"path": f"skins/{n}.png", "variant": "classic", "name": n} for n in nomes])
busca = config.setdefault("join", {}).setdefault("autoFetch", {})
busca["providers"] = [p for p in busca.get("providers") or ["mojang"] if p != "collection"] + ["collection"]
with open(arquivo + ".novo", "w", encoding="utf-8") as f:
    json.dump(config, f, indent=2, ensure_ascii=False)
os.replace(arquivo + ".novo", arquivo)
print("Skins do grupo:", ", ".join(nomes))
PY
