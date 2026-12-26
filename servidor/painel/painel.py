"""Painel do servidor de Minecraft. So Python padrao, sem nada para instalar.

Le: o Fabric Exporter (TPS, chunks, entidades), o ping do jogo, os arquivos do servidor
(estatisticas e log), e o proprio computador. So leitura: nao manda nenhum comando ao servidor.
"""
import glob, json, os, re, socket, struct, threading, time, urllib.request, uuid, hashlib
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
mem = {"hist": [], "eventos": [], "fotos": [], "log": [0, 0], "online": {}, "visto": {}}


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
    """Compara o que o backup.sh anotou com o que ainda esta na pasta."""
    feitos = []
    for linha in ler(os.path.join(DADOS, "backups.jsonl"), "").splitlines()[-60:]:
        try:
            feitos.append(json.loads(linha))
        except ValueError:
            pass
    if not feitos:
        return None
    for b in feitos:
        try:
            b["la"] = os.stat(os.path.join(BACKUPS, os.path.basename(b["arquivo"]))).st_size == b["tamanho"]
        except (OSError, KeyError):
            b["la"] = False
    bons = [b for b in feitos if b.get("ok")]
    u = feitos[-1]
    return {"t": u["t"], "ok": u["ok"], "la": u["la"], "tamanho": u["tamanho"],
            "guardados": sum(b["la"] for b in bons), "sumiram": sum(not b["la"] for b in bons)}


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
    """Diferenca para a foto mais antiga das ultimas 24 horas."""
    velha = mem["fotos"][0]["s"] if mem["fotos"] else {}
    return {n: {k: max(0, v - velha.get(n, {}).get(k, 0)) for k, v in s.items()} for n, s in total.items()}


REGISTRO = re.compile(r"^\[(?:\S+ )?(\d\d):(\d\d):(\d\d)(?:\.\d+)?\] \[[^\]]*\](?: \[[^\]]*\])?: (?:System chat: )?(.*)$")
ENTROU = re.compile(r"^(\w{2,16})(?: \(formerly known as \w+\))? joined the game$")
SAIU = re.compile(r"^(\w{2,16}) left the game$")
CAIU = re.compile(r"^(\w{2,16}) lost connection: (.*)$")
ENDERECO = re.compile(r"^(\w{2,16})\[/([0-9a-fA-F.:]+):\d+\] logged in")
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
            mem["eventos"].append({"t": int(quando), "tipo": tipo, "nome": nome, "texto": texto})
        m = ENDERECO.match(t)
        if m:
            mem["online"][m[1]] = {"desde": int(quando), "ip": m[2]}
            continue
        m = ENTROU.match(t)
        if m:
            mem["online"].setdefault(m[1], {"desde": int(quando), "ip": None})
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


pings = {}


def eco(ip, n):
    """Ping comum ate o PC do jogador, pelo Tailscale. Precisa so do que o Docker ja libera."""
    if ":" in ip:
        return None
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM, socket.IPPROTO_ICMP) as s:
        s.settimeout(1.5)
        s.connect((ip, 0))
        corpo = b"painel--"
        soma = 0x0800 + n + sum(struct.unpack(">4H", corpo))
        soma = (soma >> 16) + (soma & 0xFFFF)
        soma += soma >> 16
        ini = time.perf_counter()
        s.send(struct.pack(">BBHHH", 8, 0, ~soma & 0xFFFF, 0, n) + corpo)
        while True:
            r = s.recv(256)
            if len(r) >= 8 and r[0] == 0 and struct.unpack(">H", r[6:8])[0] == n:
                return (time.perf_counter() - ini) * 1000


def laco_ping():
    n = 0
    while True:
        with trava:
            alvos = {k: v.get("ip") for k, v in mem["online"].items()}
        n = n % 60000 + 1
        for nome, ip in alvos.items():
            if not ip:
                continue
            try:
                r = eco(ip, n)
            except OSError:
                r = None
            pings.setdefault(nome, []).append(r)
            del pings[nome][:-30]
        for nome in list(pings):
            if nome not in alvos:
                pings.pop(nome, None)
        time.sleep(4)


# ---------- coleta ----------
def ciclo(cont):
    agora = int(time.time())
    j, pc = ler_jogo(), ler_pc()
    with trava:
        ler_log()
        if not j["ligado"] or j.get("jogando") == 0:
            mem["online"].clear()
        if cont % 6 == 0:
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
        dia = de_24h(ciclo.total)
        jogadores = []
        for nome in sorted(set(ciclo.total) | set(mem["online"]) | set(mem["visto"])):
            on = mem["online"].get(nome)
            p = pings.get(nome, [])
            bons = [x for x in p if x is not None]
            jogadores.append({
                "nome": nome, "online": bool(on), "desde": on and on["desde"], "visto": mem["visto"].get(nome),
                "ping": round(sum(bons[-5:]) / len(bons[-5:])) if on and bons else None,
                "perda": round(100 * (1 - len(bons) / len(p))) if on and bons else None,
                "total": ciclo.total.get(nome), "dia": dia.get(nome)})
        novo = {"agora": agora, "jogo": j, "pc": pc, "mundo": ciclo.mundo, "jogadores": jogadores,
                "eventos": mem["eventos"][::-1][:60], "hist": mem["hist"],
                "desde_foto": mem["fotos"][0]["t"] if mem["fotos"] else None,
                "backup": backups()}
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
        elif caminho == "/":
            corpo = (ler(os.path.join(AQUI, "index.html")) or "").encode()
            tipo = "text/html; charset=utf-8"
        else:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", tipo)
        self.send_header("Content-Length", str(len(corpo)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(corpo)


if __name__ == "__main__":
    mem.update(ler_json(os.path.join(DADOS, "painel.json"), {}))
    for f in (laco, laco_ping, laco_mundo):
        threading.Thread(target=f, daemon=True).start()
    print("Painel no ar na porta", PORTA)
    ThreadingHTTPServer(("", PORTA), Pagina).serve_forever()
