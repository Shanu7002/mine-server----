"""Painel do servidor de Minecraft. So Python padrao, sem nada para instalar.

Le: o Fabric Exporter (TPS, chunks, entidades), o mod painel-do-servidor (ping), a resposta do jogo, os arquivos do servidor
(estatisticas e log), e o proprio computador. Nao manda nenhum comando ao servidor: os botoes da pagina so
comecam e param os testes, que ficam guardados na pasta de dados do painel. Se existir o arquivo
dados-painel/discord.txt com o link de um webhook, tambem avisa num canal do Discord (veja DISCORD.md).
"""
import glob, json, os, re, socket, struct, threading, time, urllib.error, urllib.request, uuid, hashlib, zlib
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

SERVIDOR = os.environ.get("SERVIDOR", "minecraft")
PORTA_JOGO = int(os.environ.get("PORTA_JOGO", 25565))
PORTA_METRICAS = int(os.environ.get("PORTA_METRICAS", 25585))
PORTA = int(os.environ.get("PORTA", 8080))
MUNDO = os.environ.get("MUNDO", "/mundo")
BACKUPS = os.environ.get("BACKUPS", "/backups")
DADOS = os.environ.get("DADOS", "/dados")
AQUI = os.path.dirname(os.path.abspath(__file__))
DIA = 86400

trava = threading.Lock()
estado = {}                       # o que a pagina recebe em /api
mem = {"hist": [], "eventos": [], "fotos": [], "log": [0, 0], "online": {}, "visto": {},
       "fila": [], "quedas": [], "disc": {}}


def ler(caminho, padrao=None):
    try:
        with open(caminho, encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return padrao


def ler_json(caminho, padrao):
    try:
        return json.loads(ler(caminho) or "")
    except ValueError:
        return padrao


def salvar():
    destino = os.path.join(DADOS, "painel.json")
    try:
        with open(destino + ".novo", "w", encoding="utf-8") as f:
            json.dump(mem, f)
        os.replace(destino + ".novo", destino)
    except OSError as e:
        print("Nao consegui salvar o historico:", e)


# ---------- jogo ----------
def varint(n):
    n &= 0xFFFFFFFF
    s = b""
    while True:
        b = n & 0x7F
        n >>= 7
        s += bytes([b | (0x80 if n else 0)])
        if not n:
            return s


def ping_jogo():
    """O mesmo pedido que a lista de servidores do Minecraft faz."""
    with socket.create_connection((SERVIDOR, PORTA_JOGO), 3) as s:
        s.settimeout(3)
        nome = SERVIDOR.encode()
        ola = b"\x00" + varint(-1) + varint(len(nome)) + nome + struct.pack(">H", PORTA_JOGO) + b"\x01"
        s.sendall(varint(len(ola)) + ola + b"\x01\x00")
        f = s.makefile("rb")

        def lv():
            r = 0
            for i in range(5):
                c = f.read(1)
                if not c:
                    raise OSError("conexao fechada")
                r |= (c[0] & 0x7F) << (7 * i)
                if not c[0] & 0x80:
                    return r
            raise OSError("resposta invalida")
        lv(); lv()
        n = lv()
        if n > 2_000_000:
            raise OSError("resposta grande demais")
        return json.loads(f.read(n))


LINHA = re.compile(r'^(\w+)(?:\{(.*)\})? (\S+)')
ROTULO = re.compile(r'(\w+)="((?:[^"\\]|\\.)*)"')


def metricas():
    with urllib.request.urlopen(f"http://{SERVIDOR}:{PORTA_METRICAS}/metrics", timeout=4) as r:
        texto = r.read().decode("utf-8", "replace")
    m = {}
    for linha in texto.splitlines():
        if linha.startswith("#"):
            continue
        c = LINHA.match(linha)
        if c:
            try:
                v = float(c[3])
            except ValueError:
                continue
            if v == v:
                m.setdefault(c[1], []).append((dict(ROTULO.findall(c[2] or "")), v))
    return m


def um(m, nome, **r):
    for rot, v in m.get(nome, []):
        if all(rot.get(k) == x for k, x in r.items()):
            return v
    return None


def ler_jogo():
    j = {"ligado": False}
    try:
        p = ping_jogo()
    except (OSError, ValueError):
        return j
    j["ligado"] = True
    j["jogando"] = p.get("players", {}).get("online", 0)
    j["vagas"] = p.get("players", {}).get("max")
    j["versao"] = p.get("version", {}).get("name")
    try:
        m = metricas()
    except (OSError, ValueError):
        return j
    j["tps"] = um(m, "minecraft_tps")
    j["tick"] = um(m, "minecraft_mspt", type="mean")
    j["tick_max"] = um(m, "minecraft_mspt", type="max")
    j["chunks"] = {r.get("world", "?"): int(v) for r, v in m.get("minecraft_loaded_chunks", [])}
    ent, tipos = {}, {}
    for r, v in m.get("minecraft_entities", []):
        if v:
            ent[r.get("world", "?")] = ent.get(r.get("world", "?"), 0) + int(v)
            tipos[r.get("type", "?")] = tipos.get(r.get("type", "?"), 0) + int(v)
    j["entidades"] = ent
    j["tipos"] = sorted(tipos.items(), key=lambda t: -t[1])[:6]
    j["mem"] = um(m, "jvm_memory_bytes_used", area="heap") or um(m, "jvm_memory_used_bytes", area="heap")
    j["mem_max"] = um(m, "jvm_memory_bytes_max", area="heap") or um(m, "jvm_memory_max_bytes", area="heap")
    j["desde"] = um(m, "process_start_time_seconds")
    return j


# ---------- computador ----------
cpu_antes = None


def ler_pc():
    global cpu_antes
    pc = {}
    t = [int(x) for x in ler("/proc/stat", "cpu 0 0 0 0 0").splitlines()[0].split()[1:9]]
    agora = (sum(t), t[3] + (t[4] if len(t) > 4 else 0))
    if cpu_antes and agora[0] > cpu_antes[0]:
        pc["cpu"] = round(100 * (1 - (agora[1] - cpu_antes[1]) / (agora[0] - cpu_antes[0])), 1)
    cpu_antes = agora
    mi = dict(re.findall(r"^(\w+):\s+(\d+)", ler("/proc/meminfo", ""), re.M))
    if "MemTotal" in mi:
        pc["mem_max"] = int(mi["MemTotal"]) * 1024
        pc["mem"] = pc["mem_max"] - int(mi.get("MemAvailable", 0)) * 1024
    try:
        d = os.statvfs(MUNDO)
        pc["disco_max"] = d.f_blocks * d.f_frsize
        pc["disco_livre"] = d.f_bavail * d.f_frsize
    except OSError:
        pass
    quentes = {}
    for z in glob.glob("/sys/class/thermal/thermal_zone*"):
        v = (ler(z + "/temp") or "").strip()
        if v.lstrip("-").isdigit():
            quentes[(ler(z + "/type") or "").strip()] = int(v) / 1000
    if quentes:
        pc["temp"] = round(quentes.get("x86_pkg_temp", max(quentes.values())))
    for f in glob.glob("/sys/class/power_supply/*"):
        tipo = (ler(f + "/type") or "").strip()
        if tipo == "Mains":
            pc["tomada"] = (ler(f + "/online") or "").strip() == "1"
        elif tipo == "Battery" and (ler(f + "/capacity") or "").strip().isdigit():
            pc["bateria"] = int(ler(f + "/capacity"))
    return pc


def pasta_mundo():
    m = re.search(r"^level-name=(.+)$", ler(os.path.join(MUNDO, "server.properties"), ""), re.M)
    return os.path.join(MUNDO, os.path.basename((m[1] if m else "world").strip()) or "world")


def tamanho(pasta):
    total = 0
    for raiz, _, arquivos in os.walk(pasta):
        for a in arquivos:
            try:
                total += os.lstat(os.path.join(raiz, a)).st_size
            except OSError:
                pass
    return total


def backups():
    """Compara o que o backup.sh anotou com o que esta na pasta agora."""
    feitos = {}
    for linha in ler(os.path.join(DADOS, "backups.jsonl"), "").splitlines()[-200:]:
        try:
            b = json.loads(linha)
            feitos[os.path.basename(b["arquivo"])] = {"t": b["t"], "ok": bool(b["ok"]), "tamanho": b["tamanho"], "la": False}
        except (ValueError, KeyError, TypeError):
            pass
    for arq in glob.glob(os.path.join(BACKUPS, "minecraft-*.tar.gz")):
        nome = os.path.basename(arq)
        try:
            st = os.stat(arq)
        except OSError:
            continue
        b = feitos.setdefault(nome, {"t": int(st.st_mtime), "ok": True, "tamanho": st.st_size})
        b["la"] = b["tamanho"] == st.st_size
    if not feitos:
        return None
    lista = sorted(({"arquivo": n, **b} for n, b in feitos.items()), key=lambda b: -b["t"])
    u = lista[0]
    return {"t": u["t"], "ok": u["ok"], "la": u["la"], "tamanho": u["tamanho"], "lista": lista[:30],
            "guardados": sum(b["la"] for b in lista), "ocupam": sum(b["tamanho"] for b in lista if b["la"]),
            "sumiram": sum(b["ok"] and not b["la"] for b in lista)}


# ---------- jogadores ----------
def offline(nome):
    b = bytearray(hashlib.md5(("OfflinePlayer:" + nome).encode()).digest())
    b[6] = b[6] & 15 | 48
    b[8] = b[8] & 63 | 128
    return str(uuid.UUID(bytes=bytes(b)))


def estatisticas():
    nomes = {}
    for x in ler_json(os.path.join(MUNDO, "usercache.json"), []):
        if isinstance(x, dict) and x.get("uuid") and x.get("name"):
            nomes[x["uuid"]] = x["name"]
    for n in mem["visto"]:
        nomes.setdefault(offline(n), n)
    s = {}
    mundo = pasta_mundo()
    # O caminho mudou entre versoes do jogo, entao procura nos dois.
    for f in glob.glob(glob.escape(mundo) + "/stats/*.json") + glob.glob(glob.escape(mundo) + "/players/stats/*.json"):
        nome = nomes.get(os.path.basename(f)[:-5])
        d = ler_json(f, {}).get("stats", {})
        if not nome or not d:
            continue
        c = d.get("minecraft:custom", {})
        minerou = d.get("minecraft:mined", {})
        s[nome] = {
            "tempo": c.get("minecraft:play_time", 0) // 20,
            "andou": sum(v for k, v in c.items() if k.endswith("_one_cm") and k != "minecraft:fall_one_cm") // 100,
            "quebrou": sum(minerou.values()),
            "pegou": sum(d.get("minecraft:picked_up", {}).values()),
            "diamantes": minerou.get("minecraft:diamond_ore", 0) + minerou.get("minecraft:deepslate_diamond_ore", 0),
            "mobs": c.get("minecraft:mob_kills", 0),
            "mortes": c.get("minecraft:deaths", 0),
        }
    return s


def de_24h(total):
    """Soma o que cada um fez entre uma foto e a seguinte, nas ultimas 24 horas."""
    dia = {}
    fotos = [f["s"] for f in mem["fotos"]] + [total]
    antes = dict(fotos[0])
    for foto in fotos:
        for nome, s in foto.items():
            velho = antes.get(nome, {})
            # O tempo jogado so diminui quando o mundo e trocado: ai a conta recomeca do zero.
            if s["tempo"] < velho.get("tempo", 0):
                velho = {}
            d = dia.setdefault(nome, dict.fromkeys(s, 0))
            for k, v in s.items():
                d[k] += max(0, v - velho.get(k, 0))
            antes[nome] = s
    return dia


REGISTRO = re.compile(r"^\[(?:\S+ )?(\d\d):(\d\d):(\d\d)(?:\.\d+)?\] \[[^\]]*\](?: \[[^\]]*\])?: (?:System chat: )?(.*)$")
ENTROU = re.compile(r"^(\w{2,16})(?: \(formerly known as \w+\))? joined the game$")
SAIU = re.compile(r"^(\w{2,16}) left the game$")
CAIU = re.compile(r"^(\w{2,16}) lost connection: (.*)$")
ENDERECO = re.compile(r"^(\w{2,16})\[/[^\]]+\] logged in")
AVANCO = re.compile(r"^(\w{2,16}) has (?:made the advancement|completed the challenge|reached the goal) \[(.+)\]$")
MORTE = re.compile(r"^(\w{2,16}) ((?:was|drowned|died|fell|hit the ground|blew up|burned|went up|went off|walked|tried to swim|"
                   r"starved|suffocated|froze|withered|experienced kinetic|discovered|didn't want|left the confines).*)$")
CAUSAS = [
    (r"^was (?:slain|killed) by (.+?)(?: using .+)?$", "foi morto por {}"), (r"^was shot by (.+?)(?: using .+)?$", "levou uma flechada de {}"),
    (r"^was blown up by (.+?)(?: using .+)?$", "foi explodido por {}"), (r"^blew up", "explodiu"), (r"^drowned", "se afogou"),
    (r"^(?:tried to swim in lava|discovered the floor was lava|walked into .*lava)", "morreu na lava"),
    (r"^(?:burned to death|went up in flames|was burn|walked into fire)", "morreu queimado"), (r"^starved", "morreu de fome"),
    (r"^(?:hit the ground too hard|fell from a high place|fell off|fell while|was doomed to fall)", "caiu de muito alto"),
    (r"^experienced kinetic", "bateu voando de elytra"), (r"^(?:suffocated|was squashed|was squished)", "morreu esmagado"),
    (r"^(?:fell out of the world|didn't want|left the confines)", "caiu no vazio"), (r"^(?:froze|was frozen)", "morreu congelado"),
    (r"^was pricked", "morreu no cacto"), (r"^was poked", "morreu no arbusto de frutinhas"), (r"^was struck by lightning", "levou um raio"),
    (r"^was impaled", "morreu espetado"), (r"^withered", "morreu de decomposição"), (r"^was killed by magic", "morreu por magia"),
]


def traduz(causa):
    for padrao, texto in CAUSAS:
        m = re.match(padrao, causa)
        if m:
            return texto.format(*m.groups()) if m.groups() else texto
    return "morreu (" + causa + ")"


# ---------- Discord ----------
WEBHOOK = re.compile(r"https://(?:\w+\.)?discord(?:app)?\.com/api/(?:v\d+/)?webhooks/\d+/[\w-]+")
ICONE = {"entrou": "🟢", "saiu": "⚪", "caiu": "🟠", "morreu": "💀", "avanco": "🏆", "ligou": "✅", "desligou": "🛑"}
JUNTOS, ESPERA = 40, 45      # segundos: quedas do mesmo problema, e quanto esperar antes de avisar uma queda


def link_discord():
    """O link da acesso ao canal: fica so neste arquivo do notebook, nunca no GitHub, na pagina ou no log."""
    m = WEBHOOK.fullmatch((ler(os.path.join(DADOS, "discord.txt")) or "").strip())
    return m and m[0]


def limpo(t):
    return re.sub(r"([\\*_~`|>#\[\]@])", r"\\\1", str(t))


def avisa(texto, quando=None):
    if link_discord():
        mem["fila"] = (mem["fila"] + [[int(quando or time.time()), texto]])[-60:]


def evento(tipo, nome, texto, quando=None):
    mem["eventos"].append({"t": int(quando or time.time()), "tipo": tipo, "nome": nome, "texto": texto})


def evento_discord(tipo, nome, texto, quando):
    d, antes = mem["disc"], mem["disc"].get("estado")
    if tipo == "ligou":
        d["estado"] = "on"
        texto = "Servidor ligado de novo, depois de cair sem aviso" if antes in ("on", "caiu") else texto
    elif tipo == "desligou":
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
        except urllib.error.HTTPError as e:
            pausa = 600 if e.code in (401, 403, 404) else 30
            print("O Discord recusou o aviso, codigo", e.code)
        except (OSError, ValueError) as e:      # sem internet: a fila espera e vai depois
            pausa = 30
            print("Sem contato com o Discord:", type(e).__name__)
        except Exception as e:
            pausa = 60
            print("Erro no aviso do Discord:", type(e).__name__)


def ler_log():
    arq = os.path.join(MUNDO, "logs", "latest.log")
    try:
        st = os.stat(arq)
        if st.st_ino != mem["log"][0] or st.st_size < mem["log"][1]:
            mem["log"] = [st.st_ino, 0]
        with open(arq, "rb") as f:
            f.seek(mem["log"][1])
            novo = f.read(8_000_000)
    except OSError:
        return
    fim = novo.rfind(b"\n") + 1
    mem["log"][1] += fim
    agora = time.time()
    hoje = time.localtime(agora)
    for linha in novo[:fim].decode("utf-8", "replace").splitlines():
        r = REGISTRO.match(linha)
        if not r:
            continue
        quando = time.mktime((hoje.tm_year, hoje.tm_mon, hoje.tm_mday, int(r[1]), int(r[2]), int(r[3]), 0, 0, -1))
        if quando > agora + 120:
            quando -= DIA
        t = r[4].strip()

        def anota(tipo, nome, texto):
            evento(tipo, nome, texto, quando)
            evento_discord(tipo, nome, texto, quando)
        m = ENDERECO.match(t)
        if m:
            mem["online"][m[1]] = {"desde": int(quando)}
            continue
        m = ENTROU.match(t)
        if m:
            mem["online"].setdefault(m[1], {"desde": int(quando)})
            mem["visto"][m[1]] = int(quando)
            anota("entrou", m[1], "entrou")
            continue
        m = CAIU.match(t)
        if m:
            if m[1] in mem["online"] and m[2] != "Disconnected":
                mem["online"][m[1]]["queda"] = True
            continue
        m = SAIU.match(t)
        if m:
            caiu = mem["online"].pop(m[1], {}).get("queda")
            mem["visto"][m[1]] = int(quando)
            anota("caiu" if caiu else "saiu", m[1], "perdeu a conexão" if caiu else "saiu")
            continue
        if t.startswith("Done (") or t.startswith("Stopping server"):
            mem["online"].clear()
            liga = t.startswith("Done (")
            anota("ligou" if liga else "desligou", None, "Servidor ligado" if liga else "Servidor desligado")
            continue
        m = AVANCO.match(t)
        if m and m[1] in mem["visto"]:
            anota("avanco", m[1], "conquistou " + m[2])
            continue
        m = MORTE.match(t)
        if m and m[1] in mem["visto"]:
            anota("morreu", m[1], traduz(m[2]))
    mem["eventos"] = [e for e in mem["eventos"] if e["t"] > agora - DIA][-400:]


def dentro():
    """O que o mod painel-do-servidor grava: quem esta no servidor, o ping e o ritmo dos ultimos 5 segundos."""
    d = ler_json(os.path.join(MUNDO, "painel-jogadores.json"), {})
    if isinstance(d, dict) and abs(time.time() - d.get("t", 0)) < 30 and isinstance(d.get("jogadores"), dict):
        return d
    return {}


# ---------- testes ----------
# Um teste guarda so o trecho entre comecar e parar. O resto do painel nao depende dele.
testes = {"atual": None, "feitos": []}
MEDIDAS = ["tps", "tick", "pior", "chunks", "entidades", "cpu", "mem", "jogando"]
MAX_PONTOS, MAX_TESTES = 720, 30


def salvar_testes():
    destino = os.path.join(DADOS, "testes.json")
    try:
        with open(destino + ".novo", "w", encoding="utf-8") as f:
            json.dump(testes, f)
        os.replace(destino + ".novo", destino)
    except OSError as e:
        print("Nao consegui salvar os testes:", e)


def comecar_teste(p):
    if testes["atual"]:
        return "Já tem um teste rodando."
    if not estado:
        return "O painel ainda está abrindo. Tente de novo em alguns segundos."
    if not estado["jogo"]["ligado"]:
        return "O servidor está fora do ar."
    minutos, alvo = p.get("minutos"), p.get("alvo") or None
    if minutos is not None and (type(minutos) not in (int, float) or not 1 <= minutos <= 1440):
        return "O tempo vai de 1 a 1.440 minutos."
    if alvo is not None and alvo not in {j["nome"] for j in estado["jogadores"]}:
        return "Não achei esse jogador."
    agora = int(time.time())
    n = max([t["id"] for t in testes["feitos"]] + [0]) + 1
    testes["atual"] = {"id": n, "nome": str(p.get("nome") or "").strip()[:40] or f"Teste {n}", "alvo": alvo,
                       "ini": agora, "ate": agora + int(minutos * 60) if minutos else None, "fim": None, "fora": 0,
                       "soma": {}, "ping": {}, "antes": ciclo.total, "jog": {}, "passo": 1, "n": 0, "pontos": []}
    aviso_teste(testes["atual"])
    salvar_testes()


def soma(d, chave, v):
    if v is not None:
        a = d.setdefault(chave, [0, 0, v, v])   # quantos, total, menor, maior
        a[:] = [a[0] + 1, a[1] + v, min(a[2], v), max(a[3], v)]


def junta(a, b):
    """Dois pontos viram um: media das medidas, e o maior valor no pior tick e no ping."""
    def f(i, x, y):
        v = [k for k in (x, y) if k is not None]
        return None if not v else max(v) if i in (3, 9) else round(sum(v) / len(v), 2)
    return [b[0]] + [f(i, a[i], b[i]) for i in range(1, 10)]


def diferenca(antes, total, alvo):
    jog = {}
    for nome, s in total.items():
        velho = antes.get(nome, {})
        if s["tempo"] < velho.get("tempo", 0):   # o mundo foi trocado
            velho = {}
        d = {k: max(0, v - velho.get(k, 0)) for k, v in s.items()}
        if nome == alvo or (alvo is None and any(d.values())):
            jog[nome] = d
    return jog


def medir_teste(agora, j, pc, mod):
    t = testes["atual"]
    if not t:
        return
    pausado = j["ligado"] and not j.get("jogando") and "tps" not in mod
    v = {"tps": mod.get("tps"), "tick": mod.get("tick"), "pior": mod.get("pior"),
         "chunks": sum(j["chunks"].values()) if j.get("chunks") else None,
         "entidades": sum(j["entidades"].values()) if j.get("entidades") else None,
         "cpu": pc.get("cpu"), "mem": j.get("mem") and round(j["mem"] / 2**30, 2), "jogando": j.get("jogando")}
    if "tps" not in mod and not pausado:   # sem o mod novo, vale a media de 1 minuto do Fabric Exporter
        v["tps"], v["tick"], v["pior"] = j.get("tps") and min(20, j["tps"]), j.get("tick"), j.get("tick_max")
    if not j["ligado"]:
        t["fora"] += 5
        v = dict.fromkeys(v) | {"cpu": v["cpu"]}
    for k in MEDIDAS:
        soma(t["soma"], k, v[k])
    pings = {n: p for n, p in (mod.get("jogadores") or {}).items() if p and t["alvo"] in (None, n)} if j["ligado"] else {}
    for n, p in pings.items():
        soma(t["ping"], n, p)
    ponto = [agora] + [v[k] for k in MEDIDAS] + [max(pings.values(), default=None)]
    # Um teste longo guarda pontos mais espacados, para a pagina continuar leve.
    if t["n"] % t["passo"]:
        t["pontos"][-1] = junta(t["pontos"][-1], ponto)
    else:
        t["pontos"].append(ponto)
    t["n"] += 1
    if len(t["pontos"]) >= MAX_PONTOS and t["n"] % t["passo"] == 0:
        p = t["pontos"]
        t["pontos"] = [junta(p[i], p[i + 1]) for i in range(0, len(p) - 1, 2)]
        t["passo"] *= 2
        t["n"] = 0
    t["jog"] = diferenca(t["antes"], ciclo.total, t["alvo"])
    if t["ate"] and agora >= t["ate"]:
        parar_teste(t["ate"])


def parar_teste(fim=None):
    t = testes["atual"]
    if not t:
        return "Não tem teste rodando."
    t["fim"] = int(fim or time.time())
    t.pop("antes")
    testes["feitos"] = ([t] + testes["feitos"])[:MAX_TESTES]
    testes["atual"] = None
    aviso_teste(t)
    salvar_testes()


def testes_pagina():
    def limpa(t, *fora):
        return {k: v for k, v in t.items() if k not in ("antes", "n", "passo") + fora}
    a = testes["atual"]
    return {"atual": a and limpa(a), "feitos": [limpa(t, "pontos") for t in testes["feitos"]]}


# ---------- mapa explorado ----------
mapa = {}   # {dimensao: {"x,z" da regiao: {"i": inode, "t": ultima leitura, "g": gerados, "e": explorados}}}
PASTAS = {"overworld": ["region", "dimensions/minecraft/overworld/region"],
          "the_nether": ["DIM-1/region", "dimensions/minecraft/the_nether/region"],
          "the_end": ["DIM1/region", "dimensions/minecraft/the_end/region"]}


def visitado(f, inicio, setores):
    """O jogo conta por quanto tempo teve jogador perto de cada chunk. Zero e chunk so gerado."""
    f.seek(inicio * 4096)
    tam, tipo = struct.unpack(">IB", f.read(5))
    if tipo not in (1, 2, 3) or not 1 < tam <= setores * 4096:
        return False
    dados = f.read(tam - 1)
    dados = zlib.decompress(dados, 47) if tipo != 3 else dados
    k = dados.find(b"\x04\x00\x0dInhabitedTime")
    return k >= 0 and struct.unpack(">q", dados[k + 16:k + 24])[0] > 0


def ler_regiao(arq, r):
    """Cada .mca guarda 32 por 32 chunks. So abre os que mudaram desde a ultima leitura."""
    st = os.stat(arq)
    if not r or r["i"] != st.st_ino:
        r = {"i": st.st_ino, "t": 0, "g": 0, "e": 0}
    if st.st_mtime < r["t"] - 60 or st.st_size < 8192:
        return r
    agora = int(time.time())
    with open(arq, "rb") as f:
        lugar = struct.unpack(">1024I", f.read(4096))
        salvo = struct.unpack(">1024I", f.read(4096))
        gerados, explorados = 0, r["e"]
        for n in range(1024):
            if not lugar[n]:
                continue
            gerados |= 1 << n
            if not explorados >> n & 1 and salvo[n] >= r["t"] - 60:
                try:
                    if visitado(f, lugar[n] >> 8, lugar[n] & 255):
                        explorados |= 1 << n
                except (OSError, struct.error, zlib.error):
                    pass
                if n % 16 == 0:
                    time.sleep(0.01)  # sem pressa, para nao disputar processador com o jogo
    return {"i": st.st_ino, "t": agora, "g": gerados, "e": explorados & gerados}


def laco_mapa():
    guardado = os.path.join(DADOS, "mapa.json")
    mapa.update(ler_json(guardado, {}))
    while True:
        try:
            base = pasta_mundo()
            for dim, pastas in PASTAS.items():
                novo, velho = {}, mapa.get(dim, {})
                for p in pastas:
                    for arq in glob.glob(os.path.join(glob.escape(base), p, "r.*.mca")):
                        chave = ",".join(os.path.basename(arq).split(".")[1:3])
                        try:
                            novo[chave] = ler_regiao(arq, velho.get(chave))
                        except (OSError, struct.error):
                            if chave in velho:
                                novo[chave] = velho[chave]
                mapa[dim] = novo
            with open(guardado + ".novo", "w") as f:
                json.dump(mapa, f)
            os.replace(guardado + ".novo", guardado)
        except Exception as e:
            print("Erro no mapa:", repr(e))
        time.sleep(120)


def mapa_pagina():
    """Dois numeros em hexadecimal por regiao: chunks explorados e chunks gerados."""
    return {d: {k: ["%x" % r["e"], "%x" % r["g"]] for k, r in list(rs.items()) if r["g"]} for d, rs in list(mapa.items())}


# ---------- coleta ----------
def ciclo(cont):
    agora = int(time.time())
    j, pc = ler_jogo(), ler_pc()
    with trava:
        ler_log()
        mod = dentro() if j["ligado"] else {}
        pings = mod.get("jogadores")
        if not j["ligado"] or j.get("jogando") == 0:
            mem["online"].clear()
        for nome in pings or {}:
            mem["online"].setdefault(nome, {"desde": agora})
            mem["visto"][nome] = agora
        if cont % 2 == 0:
            ciclo.total = estatisticas()
            if ciclo.total and (not mem["fotos"] or agora - mem["fotos"][-1]["t"] >= 1800):
                mem["fotos"].append({"t": agora, "s": ciclo.total})
            while len(mem["fotos"]) > 1 and mem["fotos"][0]["t"] < agora - DIA:
                mem["fotos"].pop(0)
        if cont % 12 == 0:
            mem["hist"].append([agora, j.get("jogando", 0) if j["ligado"] else None, j.get("tick"), j.get("tps"),
                                sum(j["chunks"].values()) if j.get("chunks") else None, pc.get("cpu"),
                                j.get("mem") and round(j["mem"] / 2**30, 2)])
            mem["hist"] = [h for h in mem["hist"] if h[0] > agora - DIA]
            salvar()
            if testes["atual"]:
                salvar_testes()
        copia = backups()
        try:
            vigia(agora, j, mod, copia)
        except Exception as e:
            print("Erro na vigia:", repr(e))
        try:
            medir_teste(agora, j, pc, mod)
        except Exception as e:   # um erro no teste nao pode parar o resto do painel
            print("Erro no teste:", repr(e))
        dia = de_24h(ciclo.total)
        jogadores = []
        for nome in sorted(set(ciclo.total) | set(mem["online"]) | set(mem["visto"])):
            on = mem["online"].get(nome)
            jogadores.append({
                "nome": nome, "online": bool(on), "desde": on and on["desde"], "visto": mem["visto"].get(nome),
                # O jogo mede a cada 15 segundos. Zero quer dizer que ainda nao mediu.
                "ping": ((pings or {}).get(nome) or None) if on else None,
                "total": ciclo.total.get(nome), "dia": dia.get(nome)})
        novo = {"agora": agora, "jogo": j, "pc": pc, "mundo": ciclo.mundo, "jogadores": jogadores,
                "eventos": mem["eventos"][::-1][:60], "hist": mem["hist"],
                "desde_foto": mem["fotos"][0]["t"] if mem["fotos"] else None,
                "backup": copia, "teste": testes_pagina()}
        estado.clear()
        estado.update(novo)


ciclo.total, ciclo.mundo = {}, None


def laco():
    cont = 0
    while True:
        ini = time.time()
        try:
            ciclo(cont)
        except Exception as e:  # um arquivo estranho nao pode derrubar o painel
            print("Erro na coleta:", repr(e))
        cont += 1
        time.sleep(max(1, 5 - (time.time() - ini)))


def laco_mundo():
    while True:
        try:
            ciclo.mundo = tamanho(pasta_mundo()) or None
        except OSError:
            pass
        time.sleep(900)


class Pagina(BaseHTTPRequestHandler):
    def log_message(self, *a):
        pass

    def do_GET(self):
        caminho = self.path.split("?")[0]
        if caminho == "/api":
            with trava:
                corpo = json.dumps(estado).encode()
            tipo = "application/json"
        elif caminho == "/api/mapa":
            corpo = json.dumps(mapa_pagina()).encode()
            tipo = "application/json"
        elif caminho.startswith("/api/teste/"):
            with trava:
                t = next((t for t in testes["feitos"] if str(t["id"]) == caminho[11:]), None)
                corpo = json.dumps(t).encode()
            tipo = "application/json"
        elif caminho == "/":
            corpo = (ler(os.path.join(AQUI, "index.html")) or "").encode()
            tipo = "text/html; charset=utf-8"
        else:
            self.send_error(404)
            return
        self.manda(200, tipo, corpo)

    def do_POST(self):
        """Comecar e parar teste. So aceita pedido feito pela propria pagina do painel."""
        origem = self.headers.get("Origin", "")
        tam = self.headers.get("Content-Length", "")
        if (self.path != "/api/teste" or origem.split("://")[-1] != self.headers.get("Host")
                or self.headers.get("Content-Type") != "application/json" or not tam.isdigit() or int(tam) > 2000):
            self.close_connection = True
            self.send_error(403)
            return
        try:
            p = json.loads(self.rfile.read(int(tam)))
            acao = p["acao"]
        except (ValueError, KeyError, TypeError):
            self.send_error(400)
            return
        with trava:
            erro = comecar_teste(p) if acao == "comecar" else parar_teste() if acao == "parar" else "Pedido desconhecido."
            if estado:
                estado["teste"] = testes_pagina()
            corpo = json.dumps({"erro": erro, "teste": testes_pagina()}).encode()
        self.manda(200, "application/json", corpo)

    def manda(self, codigo, tipo, corpo):
        self.send_response(codigo)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(corpo)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(corpo)


if __name__ == "__main__":
    mem.update(ler_json(os.path.join(DADOS, "painel.json"), {}))
    testes.update(ler_json(os.path.join(DADOS, "testes.json"), {}))
    for f in (laco, laco_mundo, laco_mapa, laco_discord):
        threading.Thread(target=f, daemon=True).start()
    print("Painel no ar na porta", PORTA)
    ThreadingHTTPServer(("", PORTA), Pagina).serve_forever()
