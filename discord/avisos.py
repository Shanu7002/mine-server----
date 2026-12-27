"""Avisos no Discord, por webhook. O painel do servidor carrega este arquivo e chama as funcoes daqui.

O link do canal nao fica no GitHub: ele e lido de servidor/dados-painel/discord.txt, no notebook. Veja o README.md.
"""
import hashlib, json, os, re, threading, time, urllib.error, urllib.request

DADOS, DIA = "/dados", 86400
mem, trava, evento, salvar = {}, threading.Lock(), None, None     # o painel entrega os dele em ligar()


def ligar(memoria, trava_do_painel, evento_do_painel, pasta, salvar_do_painel):
    global mem, trava, evento, DADOS, salvar
    mem, trava, evento, DADOS, salvar = memoria, trava_do_painel, evento_do_painel, pasta, salvar_do_painel
    for chave, vazio in (("fila", []), ("quedas", []), ("disc", {})):
        mem.setdefault(chave, vazio)
    threading.Thread(target=laco_discord, daemon=True).start()


WEBHOOK = re.compile(r"https://(?:\w+\.)?discord(?:app)?\.com/api/(?:v\d+/)?webhooks/\d+/[\w-]+")
ICONE = {"entrou": "🟢", "saiu": "⚪", "caiu": "🟠", "morreu": "💀", "avanco": "🏆", "chefe": "👹", "ligou": "✅", "desligou": "🛑"}
JUNTOS, ESPERA = 40, 45      # segundos: quedas do mesmo problema, e quanto esperar antes de avisar uma queda


def link_discord():
    """O link da acesso ao canal: fica so neste arquivo do notebook, nunca no GitHub, na pagina ou no log."""
    try:
        with open(os.path.join(DADOS, "discord.txt"), encoding="utf-8") as f:
            m = WEBHOOK.fullmatch(f.read().strip())
    except (OSError, ValueError):
        return None
    return m and m[0]


def limpo(t):
    return re.sub(r"([\\*_~`|>#\[\]@])", r"\\\1", str(t))


def avisa(texto, quando=None):
    if link_discord():
        mem["fila"] = (mem["fila"] + [[int(quando or time.time()), texto]])[-60:]


def evento_discord(tipo, nome, texto, quando):
    d, antes = mem["disc"], mem["disc"].get("estado")
    if tipo == "ligou":
        d["estado"], d["falhas"] = "on", 0
        texto = "Servidor ligado de novo, depois de cair sem aviso" if antes in ("on", "caiu") else texto
    elif tipo == "desligou":
        if antes == "parado" and 0 <= quando - d.get("parou", 0) < 120:
            return      # o mesmo desligamento, escrito de novo no log
        d["estado"], d["parou"] = "parado", int(quando)
    elif tipo in ("saiu", "caiu") and 0 <= quando - d.get("parou", 0) < 60:
        return          # o servidor foi desligado, e o aviso disso basta
    if quando < time.time() - 600:
        return          # linha antiga do log, lida quando o painel abre
    if tipo == "caiu":
        # Segura um pouco: se todos cairem juntos, vira um aviso so.
        mem["quedas"].append([int(quando), nome])
        juntos = sorted({n for t, n in mem["quedas"] if quando - t <= JUNTOS})
        if len(juntos) >= 2 and not mem["online"]:
            mem["quedas"] = []
            evento("caiu", None, "Todo mundo caiu ao mesmo tempo", quando)
            avisa(f"🚨 **Todo mundo caiu ao mesmo tempo** ({limpo(', '.join(juntos))}). O Minecraft continua ligado, "
                  "então deve ser a internet do servidor ou o Tailscale.", quando)
        return
    avisa(f"{ICONE[tipo]} " + (f"**{limpo(nome)}** {limpo(texto)}" if nome else f"**{limpo(texto)}**"), quando)


def vigia(agora, j, mod, copia):
    """Problemas que nao aparecem no log. Um aviso quando comeca e, no TPS, um quando passa."""
    d = mem["disc"]
    if j["ligado"]:
        d["falhas"] = 0
        if d.get("estado") == "caiu":
            evento("ligou", None, "Servidor voltou a responder")
            avisa("✅ **O servidor voltou a responder**")
        if d.get("estado") in (None, "caiu"):
            d["estado"] = "on"
    elif d.get("estado") == "on":
        d["falhas"] = d.get("falhas", 0) + 1
        if d["falhas"] >= 6:     # uns 30 segundos sem resposta, e ninguem mandou desligar
            d["estado"], mem["quedas"] = "caiu", []
            evento("desligou", None, "Servidor parou de responder sem aviso")
            avisa("🚨 **O servidor caiu ou travou sem aviso**")
    for q in [q for q in mem["quedas"] if agora - q[0] >= ESPERA]:
        mem["quedas"].remove(q)
        avisa(f"{ICONE['caiu']} **{limpo(q[1])}** perdeu a conexão", q[0])
    tps = mod.get("tps", j.get("tps") if j.get("jogando") else None)
    ruim, bom = tps is not None and tps < 15, tps is not None and tps >= 18
    d["lento"] = (d.get("lento") or agora) if ruim else None
    d["liso"] = (d.get("liso") or agora) if bom or not j["ligado"] else None
    if d["lento"] and agora - d["lento"] >= 60 and not d.get("travando") and agora - d.get("alerta", 0) >= 1800:
        d["travando"] = d["alerta"] = agora
        avisa(f"⚠️ **O servidor está travando**: TPS em {numero(tps)}, e o normal é 20.")
    if d.get("travando") and d["liso"] and agora - d["liso"] >= 60:
        if j["ligado"]:
            avisa("✅ O servidor voltou ao normal.")
        d["travando"] = None
    if copia and not copia["ok"] and copia["t"] != d.get("backup"):
        d["backup"] = copia["t"]
        if copia["t"] > agora - DIA:
            avisa("⚠️ **O backup falhou.** O mundo continua como estava, mas sem cópia nova.", copia["t"])
    try:
        with open(os.path.join(DADOS, "atualizacao.json"), encoding="utf-8") as f:
            nova = json.load(f)
        if nova["t"] != d.get("atualizacao"):
            d["atualizacao"] = nova["t"]
            if nova["t"] > agora - DIA:
                avisa(("🔄 **Servidor atualizado:** " if nova["ok"] else "⚠️ **A atualização não deu certo.** ") + limpo(nova["texto"]), nova["t"])
    except (OSError, ValueError, KeyError, TypeError):
        pass        # ainda nao teve nenhuma


def numero(v, casas=1):
    return "sem medida" if v is None else f"{round(v, casas):g}".replace(".", ",")


def duracao(s):
    h, m = int(s) // 3600, int(s) % 3600 // 60
    return f"{h}h {m:02d}" if h else f"{m} min" if m else f"{int(s)} s"


def aviso_teste(t):
    quem = limpo(t["alvo"] or "todo mundo")
    if not t["fim"]:
        tempo = "por " + duracao(t["ate"] - t["ini"]) if t["ate"] else "sem hora para acabar"
        return avisa(f"🧪 Teste **{limpo(t['nome'])}** começou, {tempo}, medindo {quem}.")
    s, pings = t["soma"], list(t["ping"].values())
    m = {k: v[1] / v[0] for k, v in s.items()}
    linhas = [f"🧪 Teste **{limpo(t['nome'])}** terminou, depois de {duracao(t['fim'] - t['ini'])}.",
              f"TPS médio {numero(m.get('tps'))}, mínimo {numero(s['tps'][2] if 'tps' in s else None)}",
              f"Pior tick {numero(s['pior'][3] if 'pior' in s else None)} ms, média {numero(m.get('tick'))} ms"]
    if pings:
        linhas.append(f"Ping médio {numero(sum(p[1] for p in pings) / sum(p[0] for p in pings), 0)} ms, "
                      f"pior {max(p[3] for p in pings)} ms")
    avisa("\n".join(linhas))


def enviar(link, texto):
    corpo = json.dumps({"content": texto[:1990], "allowed_mentions": {"parse": []}}).encode()
    pedido = urllib.request.Request(link, corpo, {"Content-Type": "application/json",
                                    "User-Agent": "DiscordBot (https://github.com/Shanu7002/mine-server----, 1.0)"})
    with urllib.request.urlopen(pedido, timeout=10):
        pass


def laco_discord():
    pausa = 3
    while True:
        time.sleep(pausa)
        pausa = 3
        try:
            link = link_discord()
            with trava:
                marca = link and hashlib.sha256(link.encode()).hexdigest()[:12]
                if marca != mem["disc"].get("canal"):
                    mem["disc"]["canal"], mem["fila"] = marca, []
                    avisa("👋 **O painel do servidor vai avisar por aqui.**")
                agora = time.time()
                mem["fila"] = [a for a in mem["fila"] if a[0] > agora - DIA / 4]
                lote, tam = [], 0
                for a in mem["fila"][:15]:
                    linha = (time.strftime("(às %H:%M) ", time.localtime(a[0])) if agora - a[0] > 120 else "") + a[1]
                    if lote and tam + len(linha) > 1800:
                        break
                    lote.append((a, linha))
                    tam += len(linha) + 1
            if not link or not lote:
                continue
            enviar(link, "\n".join(x[1] for x in lote))
            with trava:
                enviados = [x[0] for x in lote]
                mem["fila"] = [a for a in mem["fila"] if not any(a is e for e in enviados)]
                salvar()        # se o painel reiniciar agora, nao manda de novo
        except urllib.error.HTTPError as e:
            pausa = 600 if e.code in (401, 403, 404) else 30
            print("O Discord recusou o aviso, codigo", e.code)
        except (OSError, ValueError) as e:      # sem internet: a fila espera e vai depois
            pausa = 30
            print("Sem contato com o Discord:", type(e).__name__)
        except Exception as e:
            pausa = 60
            print("Erro no aviso do Discord:", type(e).__name__)
