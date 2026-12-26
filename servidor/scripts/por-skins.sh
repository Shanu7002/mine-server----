#!/usr/bin/env bash
# Leva as skins da pasta skins para o Skin Restorer: /skin set grupo NOME. Cada PNG vira uma skin.
# Quem entra sem skin ganha a dele, que esta em skins/donos.txt, ou uma das outras. Mexe so nessa parte do config.json do mod, com o servidor parado.
set -euo pipefail
. "$(dirname "$0")/comum.sh"
if ! command -v python3 >/dev/null; then echo "Sem o python3, as skins do grupo nao foram instaladas. O resto funciona igual."; exit 0; fi
destino="$PASTA/config/skinrestorer"
mkdir -p "$destino/skins"
cp skins/*.png "$destino/skins/"
python3 - "$destino" skins/donos.txt <<'PY' || echo "Nao consegui configurar as skins do grupo. O resto funciona igual."
import glob, json, os, sys
pasta, donos = sys.argv[1:]
servidor = os.path.join(pasta, "..", "..")

def ler(caminho, padrao):
    try:
        with open(caminho, encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return padrao

arquivo = os.path.join(pasta, "config.json")
# Sem a versao, o mod acha que o arquivo e antigo e apaga a parte "join".
config = {"version": 3}
if os.path.exists(arquivo):
    with open(arquivo, encoding="utf-8") as f:
        config = json.load(f)
config["language"] = "en_us"
nomes = sorted(n[:-4] for n in os.listdir(os.path.join(pasta, "skins")) if n.endswith(".png"))
nicks = {n: n for n in nomes}
with open(donos, encoding="utf-8") as f:
    nicks.update(linha.split() for linha in f if linha.strip())
for nick in [n for n, skin in nicks.items() if skin not in nomes]:
    print("Nao achei a skin", nicks.pop(nick) + ", de", nick)
iguais = {n.lower(): skin for n, skin in nicks.items()}
entraram = {j["uuid"]: j["name"] for j in ler(os.path.join(servidor, "usercache.json"), [])}
nicks.update({n: iguais[n.lower()] for n in entraram.values() if n.lower() in iguais})
colecao = config.setdefault("providers", {}).setdefault("collection", {})
colecao.update(enabled=True, name="grupo",
               sources=[{"path": f"skins/{n}.png", "variant": "classic", "name": nick} for nick, n in sorted(nicks.items())])
busca = config.setdefault("join", {}).setdefault("autoFetch", {})
if "mojang" in busca.get("providers", []):
    for guardada in glob.glob(os.path.join(glob.escape(servidor), "*", "skinrestorer", "*.json")):
        nick = entraram.get(os.path.basename(guardada)[:-5])
        skin = ler(guardada, {})
        if nick in nicks and skin.get("provider") == "mojang" and skin.get("argument") == nick:
            os.remove(guardada)
            print("Trocada pela do grupo a skin que a Mojang deu a", nick)
busca["providers"] = ["collection"]
config.setdefault("command", {}).update(enabled=True, permissionLevel=0, targetsPermissionLevel=2)
with open(arquivo + ".novo", "w", encoding="utf-8") as f:
    json.dump(config, f, indent=2, ensure_ascii=False)
os.replace(arquivo + ".novo", arquivo)
print("Skins do grupo:", ", ".join(nomes))
PY
