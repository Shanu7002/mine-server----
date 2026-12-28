"""Painel do servidor de Minecraft. So Python padrao, sem nada para instalar.

Le: o Fabric Exporter (TPS, chunks, entidades), o mod painel-do-servidor (ping), a resposta do jogo, os arquivos do servidor
(estatisticas e log), e o proprio computador. Nao manda nenhum comando ao servidor: os botoes da pagina so
comecam e param os testes, que ficam guardados na pasta de dados do painel. Os avisos
no Discord ficam na pasta discord deste repositorio. Sem ela, o painel funciona igual, so nao avisa.
"""
import base64, collections, datetime, glob, gzip, json, os, re, socket, struct, sys, threading, time, urllib.request, uuid, hashlib, zlib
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

sys.path += ["/discord", os.path.join(AQUI, "..", "..", "discord")]
try:
    import avisos
except ImportError:
    avisos = None

trava = threading.Lock()
estado = {}                       # o que a pagina recebe em /api
mem = {"hist": [], "eventos": [], "fotos": [], "log": [0, 0], "online": {}, "visto": {},
       "primeiro": {}, "sessoes": {}, "maquinas": {}}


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
            if "apagado" in b:   # automatico antigo, apagado de proposito pelo backup-automatico.sh
                feitos.pop(os.path.basename(b["apagado"]), None)
                continue
            feitos[os.path.basename(b["arquivo"])] = {"t": b["t"], "ok": bool(b["ok"]), "tamanho": b["tamanho"], "la": False}
        except (ValueError, KeyError, TypeError):
            pass
    # Qualquer arquivo compactado conta, para aparecer tambem o que foi feito a mao com outro nome.
    for arq in [a for pasta in (BACKUPS, os.path.join(BACKUPS, "automaticos")) for a in glob.glob(os.path.join(pasta, "*"))
                if a.endswith((".tar.gz", ".tgz", ".tar", ".zip"))]:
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


def rodou_backup():
    """Quando o agendamento deu sinal de vida pela ultima vez, e a ultima linha que ele escreveu."""
    arq = os.path.join(DADOS, "backup-automatico.log")
    linhas = (ler(arq) or "").strip().splitlines()
    return {"t": int(os.stat(arq).st_mtime), "texto": linhas[-1][:200]} if linhas else None


# ---------- jogadores ----------
def offline(nome):
    b = bytearray(hashlib.md5(("OfflinePlayer:" + nome).encode()).digest())
    b[6] = b[6] & 15 | 48
    b[8] = b[8] & 63 | 128
    return str(uuid.UUID(bytes=bytes(b)))


NUMEROS = {   # nome na ficha do jogador: estatisticas do jogo que entram na soma
    "correu": ["sprint_one_cm"], "nadou": ["swim_one_cm", "walk_under_water_one_cm", "walk_on_water_one_cm"], "voou": ["aviate_one_cm"],
    "montou": ["horse_one_cm", "pig_one_cm", "strider_one_cm", "happy_ghast_one_cm", "nautilus_one_cm"],
    "pulos": ["jump"], "bateu": ["damage_dealt"], "apanhou": ["damage_taken"], "matou_jogador": ["player_kills"], "criou": ["animals_bred"],
    "pescou": ["fish_caught"], "encantou": ["enchant_item"], "negociou": ["traded_with_villager"], "dormiu": ["sleep_in_bed"],
    "baus": ["open_chest", "open_barrel", "open_enderchest", "open_shulker_box"]}


def nomes_dos_jogadores():
    nomes = {}
    for x in ler_json(os.path.join(MUNDO, "usercache.json"), []):
        if isinstance(x, dict) and x.get("uuid") and x.get("name"):
            nomes[x["uuid"]] = x["name"]
    for n in mem["visto"]:
        nomes.setdefault(offline(n), n)
    return nomes


def dos_jogadores(tipo):
    """{nome: arquivo} de stats ou advancements. O caminho mudou entre versoes do jogo, entao procura nos dois."""
    nomes, base = nomes_dos_jogadores(), glob.escape(pasta_mundo())
    achou = glob.glob(base + "/" + tipo + "/*.json") + glob.glob(base + "/players/" + tipo + "/*.json")
    return {nomes[os.path.basename(f)[:-5]]: f for f in achou if os.path.basename(f)[:-5] in nomes}


def estatisticas():
    s = {}
    for nome, f in dos_jogadores("stats").items():
        d = ler_json(f, {}).get("stats", {})
        if not d:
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
            "fabricou": sum(d.get("minecraft:crafted", {}).values()),
        }
        for k, quais in NUMEROS.items():
            v = sum(c.get("minecraft:" + q, 0) for q in quais)
            s[nome][k] = v // 100 if quais[0].endswith("_one_cm") else v // 10 if quais[0].startswith("damage") else v
    return s


def primeira_vez(nome, arquivo):
    """A data da primeira conquista ou receita, que o jogo da logo nos primeiros minutos."""
    t = mem["primeiro"].get(nome)
    for q in re.findall(r'"(\d{4}-\d\d-\d\d \d\d:\d\d:\d\d [+-]\d{4})"', ler(arquivo, "") if arquivo else ""):
        v = int(datetime.datetime.strptime(q, "%Y-%m-%d %H:%M:%S %z").timestamp())
        t = min(t or v, v)
    return t


def tarefas():
    """Os niveis do mod titulos. A lista vem dele: tarefa nova aparece aqui sozinha."""
    d = ler_json(os.path.join(pasta_mundo(), "titulos.json"), {})
    if not isinstance(d, dict) or not isinstance(d.get("tarefas"), list):
        return [], {}
    nomes = nomes_dos_jogadores()
    return d["tarefas"], {f.get("nick") or nomes.get(u): {"niveis": f.get("niveis") or {}, "feito": f.get("feito") or {}}
                          for u, f in (d.get("jogadores") or {}).items() if isinstance(f, dict) and (f.get("nick") or nomes.get(u))}


def nome_do_chefe(ingles):
    """O registro do jogo vem em ingles. O nome em portugues quem escreve e o mod titulos."""
    d = ler_json(os.path.join(pasta_mundo(), "titulos.json"), {})
    nomes = d.get("chefes") if isinstance(d, dict) else None
    return (nomes or {}).get(ingles.upper().replace(" ", "_"), ingles)


def ficha(nome):
    """Tudo de um jogador, para o perfil."""
    d = ler_json(dos_jogadores("stats").get(nome, ""), {}).get("stats", {})
    maiores = lambda g, n=8: sorted(((k.split(":")[-1], v) for k, v in d.get("minecraft:" + g, {}).items() if v), key=lambda x: -x[1])[:n]
    sessoes = mem["sessoes"].get(nome, [])
    with trava_chunks:
        meus = {dim: sum(b.bit_count() for b in rs.values()) for dim, rs in andados.get(nome, {}).items()}
        juntos = {}
        for rs in andados.values():
            for dim, r in rs.items():
                for k, b in r.items():
                    juntos.setdefault(dim, {})[k] = juntos.get(dim, {}).get(k, 0) | b
    for dim, rs in list(mapa.items()):
        for k, r in list(rs.items()):
            juntos.setdefault(dim, {})[k] = juntos.get(dim, {}).get(k, 0) | r["e"]
    return {"nome": nome, "primeira": primeira_vez(nome, dos_jogadores("advancements").get(nome)),
            "sessoes": sessoes[-10:][::-1], "conta_desde": mem.get("conta_desde"),
            "chunks": meus, "chunks_todos": {dim: sum(b.bit_count() for b in rs.values()) for dim, rs in juntos.items()},
            "maquina": mem["maquinas"].get(nome),
            "minerou": maiores("mined"), "matou": maiores("killed"), "morreu": maiores("killed_by", 5), "fabricou": maiores("crafted"), "usou": maiores("used")}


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
                if k in velho or not velho:       # numero que o painel ainda nao guardava na foto antiga nao conta
                    d[k] = d.get(k, 0) + max(0, v - velho.get(k, 0))
            antes[nome] = s
    return dia


REGISTRO = re.compile(r"^\[(?:\S+ )?(\d\d):(\d\d):(\d\d)(?:\.\d+)?\] \[[^\]]*\](?: \[[^\]]*\])?: (?:System chat: )?(.*)$")
TITULO = re.compile(r"(?:^|(?<= by ))\[[^\]]{1,30}\] (?=\w{2,16}\b)")     # o "[Miner] " que o mod titulos poe antes do nick
CHEFE = re.compile(r"^Boss level (\d): ([\w ]+?) (?:(appeared) at X (-?\d+), Z (-?\d+)\. .*|was (defeated) by (.+)!|(went) away\.|(died)\.)$")    # do mod titulos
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


def evento(tipo, nome, texto, quando=None):
    mem["eventos"].append({"t": int(quando or time.time()), "tipo": tipo, "nome": nome, "texto": texto})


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
        t = TITULO.sub("", r[4].strip())

        def anota(tipo, nome, texto):
            evento(tipo, nome, texto, quando)
            if avisos:
                avisos.evento_discord(tipo, nome, texto, quando)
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
        if t.startswith("Done (") or t.strip() == "Stopping server":   # o YAWP escreve "Stopping server. Saving..."
            mem["online"].clear()
            liga = t.startswith("Done (")
            anota("ligou" if liga else "desligou", None, "Servidor ligado" if liga else "Servidor desligado")
            continue
        m = CHEFE.match(t)
        if m:
            quem = f"{nome_do_chefe(m[2])}, nível {m[1]},"
            anota("chefe", None, f"{quem} apareceu em X {m[4]}, Z {m[5]}" if m[3] else f"{quem} foi derrotado por {m[7]}" if m[6]
                  else f"{quem} foi embora" if m[8] else f"{quem} morreu")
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


def pcs():
    """PC de quem aceitou a telemetria (mod pc-do-jogador). So vale a medida dos ultimos 30 segundos."""
    d = ler_json(os.path.join(MUNDO, "painel-pcs.json"), {})
    if not isinstance(d, dict):
        return {}
    return {n: v for n, v in d.items() if isinstance(v, dict) and abs(time.time() - (v.get("t") or 0)) < 30}


skins, da_mojang = {}, {}
TEXTURA = re.compile(r"https?://textures\.minecraft\.net/texture/([0-9a-f]+)")


def ler_textura(valor):
    try:
        s = json.loads(base64.b64decode(valor))["textures"]["SKIN"]
        m = TEXTURA.fullmatch(s["url"])
        return m and {"id": m[1], "fina": s.get("metadata", {}).get("model") == "slim"}
    except (ValueError, KeyError, TypeError, AttributeError):
        return None


def skin_mojang(quem):
    vence, skin = da_mojang.get(quem, (0, None))
    if time.time() < vence:
        return skin
    try:
        with urllib.request.urlopen("https://sessionserver.mojang.com/session/minecraft/profile/" + quem, timeout=5) as r:
            perfil = json.loads(r.read() or b"{}")
        skin = next((ler_textura(p["value"]) for p in perfil.get("properties", []) if p["name"] == "textures"), None)
        vence = time.time() + 3600
    except (OSError, ValueError, KeyError):
        vence = time.time() + 300
    da_mojang[quem] = vence, skin
    return skin


def achar_skin(nome, original, cache):
    quem = offline(nome)
    if original:
        quem = next((x["uuid"] for x in cache if x.get("name") == nome and x.get("uuid", "")[14:15] == "4"), None)
        if not quem:
            return None
    guardadas = [f for f in (os.path.join(pasta_mundo(), "skinrestorer", quem + ".json"),
                             os.path.join(MUNDO, "config", "skinrestorer", "saved_skins", quem + ".json")) if os.path.exists(f)]
    if guardadas:
        d = ler_json(max(guardadas, key=os.path.getmtime), {})
        return ler_textura((d.get("value") or {}).get("value"))
    return skin_mojang(quem) if original else None


def laco_skins():
    while True:
        try:
            original = re.search(r"^online-mode=true\s*$", ler(os.path.join(MUNDO, "server.properties"), ""), re.M)
            cache = [x for x in ler_json(os.path.join(MUNDO, "usercache.json"), []) if isinstance(x, dict)]
            for j in estado.get("jogadores", []):
                skins[j["nome"]] = achar_skin(j["nome"], original, cache)
        except Exception as e:
            print("Erro nas skins:", repr(e))
        time.sleep(5)


chat = collections.deque(maxlen=1000)
chat_lido = {"arquivo": None, "ate": 0, "n": 0}
INICIO = int(time.time())


def ler_chat():
    arq = os.path.join(MUNDO, "painel-chat.jsonl")
    try:
        with open(arq, "rb") as f:
            st = os.fstat(f.fileno())
            if chat_lido["arquivo"] != st.st_ino or st.st_size < chat_lido["ate"]:
                chat_lido.update(arquivo=st.st_ino, ate=0)
            f.seek(chat_lido["ate"])
            novo = f.read()
    except OSError:
        return
    fim = novo.rfind(b"\n") + 1
    chat_lido["ate"] += fim
    guardar_chat(novo[:fim])


def guardar_chat(dados):
    for linha in dados.decode("utf-8", "replace").splitlines():
        try:
            e = json.loads(linha)
            e = {"t": int(e["t"]), "tipo": str(e["tipo"]), "nome": e.get("nome"), "texto": str(e["texto"])}
        except (ValueError, KeyError, TypeError, AttributeError):
            continue
        chat_lido["n"] += 1
        chat.append({"n": chat_lido["n"], **e})


def laco_chat():
    with trava:
        guardar_chat((ler(os.path.join(MUNDO, "painel-chat-antigo.jsonl")) or "").encode())
    while True:
        try:
            with trava:
                ler_chat()
        except Exception as e:
            print("Erro no chat:", repr(e))
        time.sleep(1)


def chat_pagina(depois):
    return {"inicio": INICIO, "existe": bool(chat_lido["arquivo"]), "linhas": [e for e in chat if e["n"] > depois]}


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
    if avisos:
        avisos.aviso_teste(testes["atual"])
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
    if avisos:
        avisos.aviso_teste(t)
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


def ler_chunk(f, lugar):
    inicio, setores = lugar >> 8, lugar & 255
    f.seek(inicio * 4096)
    tam, tipo = struct.unpack(">IB", f.read(5))
    if tipo not in (1, 2, 3) or not 1 < tam <= setores * 4096:
        return b""
    dados = f.read(tam - 1)
    return zlib.decompress(dados, 47) if tipo != 3 else dados


def visitado(dados):
    """O jogo conta por quanto tempo teve jogador perto de cada chunk. Zero e chunk so gerado."""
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
                    if visitado(ler_chunk(f, lugar[n])):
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


# ---------- mapa desenhado ----------
RAIO = 8                                   # chunks em volta do jogador, o mesmo do mod que desenha
andados, trava_chunks = {}, threading.Lock()   # {jogador: {dimensao: {"x,z" da regiao: bits dos chunks}}}


def andou(onde):
    """Marca por onde cada um passou. Comeca a contar quando esta versao do painel entra no ar."""
    with trava_chunks:
        for nome, (dim, x, _, z, *_) in onde.items():
            cx, cz = x >> 4, z >> 4
            if ultimo_chunk.get(nome) == (dim, cx, cz):
                continue
            ultimo_chunk[nome] = dim, cx, cz
            meu = andados.setdefault(nome, {}).setdefault(dim, {})
            for a in range(-RAIO, RAIO + 1):
                for b in range(-RAIO, RAIO + 1):
                    if a * a + b * b <= RAIO * RAIO + 4:
                        k = "%d,%d" % (cx + a >> 5, cz + b >> 5)
                        meu[k] = meu.get(k, 0) | 1 << (cz + b & 31) * 32 + (cx + a & 31)


ultimo_chunk = {}


def guardar_andados(ler_antes=False):
    arq = os.path.join(DADOS, "andados.json")
    with trava_chunks:
        if ler_antes:
            for n, ds in ler_json(arq, {}).items():
                andados[n] = {d: {k: int(b, 16) for k, b in rs.items()} for d, rs in ds.items()}
            return
        texto = json.dumps({n: {d: {k: "%x" % b for k, b in rs.items()} for d, rs in ds.items()} for n, ds in andados.items()})
    with open(arq + ".novo", "w") as f:
        f.write(texto)
    os.replace(arq + ".novo", arq)


def nbt(b):
    """Le o formato de dados do jogo, so o bastante para achar as Waystones."""
    p = 0

    def num(f):
        nonlocal p
        v = struct.unpack_from(">" + f, b, p)[0]
        p += struct.calcsize(f)
        return v

    def texto():
        nonlocal p
        n = num("H")
        p += n
        return b[p - n:p].decode("utf-8", "replace")

    def valor(t):
        if t in (1, 2, 3, 4, 5, 6):
            return num(" bhiqfd"[t])
        if t in (7, 11, 12):
            return [num({7: "b", 11: "i", 12: "q"}[t]) for _ in range(num("i"))]
        if t == 8:
            return texto()
        if t == 9:
            tipo, n = num("b"), num("i")
            return [valor(tipo) for _ in range(n)]
        if t == 10:
            d = {}
            while (tipo := num("b")):
                nome = texto()
                d[nome] = valor(tipo)
            return d
        raise ValueError(t)

    tipo = num("b")
    texto()
    return valor(tipo)


def escrito(c):
    """O nome pode vir como texto puro ou no formato de texto do jogo."""
    if isinstance(c, str):
        return c
    if isinstance(c, list):
        return "".join(map(escrito, c))
    return c.get("text", "") + escrito(c.get("extra", [])) if isinstance(c, dict) else ""


def ativadas(arquivos):
    """As Waystones que cada jogador ativou, juntas."""
    ids = set()
    for arq in arquivos:
        with gzip.open(arq) as f:
            jogador = nbt(f.read())
        ids.update(jogador.get("BalmData", {}).get("WaystonesData", {}).get("Waystones", []))
    return ids


def material(dim, x, y, z):
    """De que a Waystone e feita, como "sandstone". So o bloco gravado no mapa diz."""
    for pasta in PASTAS.get(dim, []):
        arq = os.path.join(pasta_mundo(), pasta, f"r.{x >> 9}.{z >> 9}.mca")
        if not os.path.exists(arq):
            continue
        with open(arq, "rb") as f:
            f.seek(4 * ((z >> 4 & 31) * 32 + (x >> 4 & 31)))
            chunk = ler_chunk(f, struct.unpack(">I", f.read(4))[0])
        for secao in nbt(chunk)["sections"] if chunk else []:
            if secao["Y"] != y >> 4:
                continue
            for bloco in secao["block_states"]["palette"]:
                achou = re.fullmatch(r"waystones:(\w+)_waystone", bloco.get("id", ""))
                if achou:
                    return achou[1]
    return ""


pedras = {"versao": None, "lista": {}}


def waystones():
    """As que algum jogador ativou ou colocou, por dimensao: nome, X, Y, Z e material. So rele quando o jogo salva."""
    mundo = pasta_mundo()
    arq = os.path.join(mundo, "data", "waystones", "waystones.dat")
    jogadores = glob.glob(os.path.join(glob.escape(mundo), "players", "data", "*-*-*-*-*.dat"))
    try:
        versao = {a: os.stat(a).st_mtime for a in [arq, *jogadores]}
        if versao != pedras["versao"]:
            with gzip.open(arq) as f:
                todas = nbt(f.read())["data"]["Waystones"]
            ids, lista = ativadas(jogadores), {}
            for w in todas:
                if not w["Type"].endswith(":waystone"):       # placas de teleporte e afins
                    continue
                uid = str(uuid.UUID(bytes=struct.pack(">4i", *w["WaystoneUid"])))
                if uid in ids or w.get("Origin") == "player":
                    dim, onde = w["World"].split(":")[-1], w["BlockPos"]
                    lista.setdefault(dim, []).append([escrito(w.get("NameV2", ""))[:40], *onde, material(dim, *onde)])
            pedras.update(versao=versao, lista=lista)
    except (OSError, EOFError, KeyError, struct.error, zlib.error) as e:
        print("Nao consegui ler as Waystones:", repr(e))
    return pedras["lista"]


def folhas():
    """Que pedacos do mapa ja estao desenhados e quando mudaram. Cada folha tem 512 por 512 blocos."""
    base = os.path.join(pasta_mundo(), "painel-mapa")
    achou = {}
    for f in glob.glob(os.path.join(glob.escape(base), "*", "*.gz")):
        m = re.fullmatch(r"(-?\d+\.-?\d+)\.gz", os.path.basename(f))
        if m:
            achou.setdefault(os.path.basename(os.path.dirname(f)), {})[m[1]] = int(os.stat(f).st_mtime)
    return {"cores": ler_json(os.path.join(base, "cores.json"), []), "folhas": achou, "waystones": waystones()}


def mapa_pagina():
    """Dois numeros em hexadecimal por regiao: chunks explorados e chunks gerados."""
    tudo = {d: {k: [r["e"], r["g"]] for k, r in list(rs.items()) if r["g"]} for d, rs in list(mapa.items())}
    with trava_chunks:                     # o jogo demora a salvar; por onde o painel viu alguem passar ja conta
        for ds in andados.values():
            for d, rs in ds.items():
                for k, b in rs.items():
                    r = tudo.setdefault(d, {}).setdefault(k, [0, 0])
                    r[0] |= b
                    r[1] |= b
    return {d: {k: ["%x" % e, "%x" % g] for k, (e, g) in rs.items()} for d, rs in tudo.items()}


# ---------- coleta ----------
def ciclo(cont):
    agora = int(time.time())
    j, pc = ler_jogo(), ler_pc()
    with trava:
        antes = len(mem["eventos"]), mem["eventos"][-1:]
        ler_log()
        if antes != (len(mem["eventos"]), mem["eventos"][-1:]):
            salvar()        # sem isto, um painel reiniciado leria e avisaria tudo de novo
        mod = dentro() if j["ligado"] else {}
        pings = mod.get("jogadores")
        if not j["ligado"] or j.get("jogando") == 0:
            mem["online"].clear()
        for nome in pings or {}:
            mem["online"].setdefault(nome, {"desde": agora})
            mem["visto"][nome] = agora
            mem["primeiro"].setdefault(nome, agora)
            idas = mem["sessoes"].setdefault(nome, [])
            if idas and agora - idas[-1][1] < 60:      # o painel reiniciou no meio, ou a pessoa caiu e voltou
                idas[-1][1] = agora
            else:
                idas.append([agora, agora])
                del idas[:-60]
        onde = mod.get("onde") if isinstance(mod.get("onde"), dict) else {}
        if onde:
            mem.setdefault("conta_desde", agora)
            andou(onde)
        if cont % 2 == 0:
            ciclo.tarefas, ciclo.niveis = tarefas()
            ciclo.total = estatisticas()
            if ciclo.total and (not mem["fotos"] or agora - mem["fotos"][-1]["t"] >= 1800):
                mem["fotos"].append({"t": agora, "s": ciclo.total})
            while len(mem["fotos"]) > 1 and mem["fotos"][0]["t"] < agora - DIA:
                mem["fotos"].pop(0)
        if cont % 12 == 0:
            # No primeiro minuto e meio depois de abrir, o jogo ainda esta carregando: TPS e tick nao dizem nada.
            abriu = j.get("desde") and agora - j["desde"] < 90
            mem["hist"].append([agora, j.get("jogando", 0) if j["ligado"] else None, None if abriu else j.get("tick"),
                                None if abriu or j.get("tps") is None else min(20, j["tps"]),
                                sum(j["chunks"].values()) if j.get("chunks") else None, pc.get("cpu"),
                                j.get("mem") and round(j["mem"] / 2**30, 2)])
            mem["hist"] = [h for h in mem["hist"] if h[0] > agora - DIA]
            salvar()
            guardar_andados()
            if testes["atual"]:
                salvar_testes()
        copia = backups()
        try:
            if avisos:
                avisos.vigia(agora, j, mod, copia)
        except Exception as e:
            print("Erro na vigia:", repr(e))
        try:
            medir_teste(agora, j, pc, mod)
        except Exception as e:   # um erro no teste nao pode parar o resto do painel
            print("Erro no teste:", repr(e))
        dia = de_24h(ciclo.total)
        maquinas = pcs() if j["ligado"] else {}
        mem["maquinas"].update(maquinas)
        jogadores = []
        for nome in sorted(set(ciclo.total) | set(mem["online"]) | set(mem["visto"])):
            on = mem["online"].get(nome)
            jogadores.append({
                "nome": nome, "online": bool(on), "desde": on and on["desde"], "visto": mem["visto"].get(nome),
                # O jogo mede a cada 15 segundos. Zero quer dizer que ainda nao mediu.
                "ping": ((pings or {}).get(nome) or None) if on else None,
                "maquina": maquinas.get(nome) if on else None, "skin": skins.get(nome),
                "onde": onde.get(nome) if on else None, "tarefas": ciclo.niveis.get(nome),
                "total": ciclo.total.get(nome), "dia": dia.get(nome)})
        novo = {"agora": agora, "jogo": j, "pc": pc, "mundo": ciclo.mundo, "jogadores": jogadores,
                "eventos": mem["eventos"][::-1], "hist": mem["hist"],
                "desde_foto": mem["fotos"][0]["t"] if mem["fotos"] else None,
                "tarefas": ciclo.tarefas, "backup_log": rodou_backup(),
                "backup": copia, "teste": testes_pagina()}
        estado.clear()
        estado.update(novo)


ciclo.total, ciclo.mundo, ciclo.tarefas, ciclo.niveis = {}, None, [], {}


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
        elif caminho == "/api/folhas":
            corpo = json.dumps(folhas()).encode()
            tipo = "application/json"
        elif re.fullmatch(r"/api/folha/[a-z0-9_]{1,60}/-?\d{1,5}\.-?\d{1,5}", caminho):
            try:
                with open(os.path.join(pasta_mundo(), "painel-mapa", *caminho.split("/")[3:]) + ".gz", "rb") as f:
                    corpo = f.read()
            except OSError:
                self.send_error(404)
                return
            tipo = "application/gzip"
        elif re.fullmatch(r"/api/jogador/\w{1,20}", caminho):
            with trava:
                corpo = json.dumps(ficha(caminho[13:])).encode()
            tipo = "application/json"
        elif caminho == "/api/chat":
            depois = re.search(r"[?&]depois=(\d{1,12})(?:&|$)", self.path)
            with trava:
                corpo = json.dumps(chat_pagina(int(depois[1]) if depois else 0)).encode()
            tipo = "application/json"
        elif caminho.startswith("/api/teste/"):
            with trava:
                t = next((t for t in testes["feitos"] if str(t["id"]) == caminho[11:]), None)
                corpo = json.dumps(t).encode()
            tipo = "application/json"
        elif caminho == "/":
            corpo = (ler(os.path.join(AQUI, "index.html")) or "").encode()
            tipo = "text/html; charset=utf-8"
        elif re.fullmatch(r"/[a-z]+\.(css|js)", caminho):
            texto = ler(os.path.join(AQUI, caminho[1:]))
            if texto is None:
                self.send_error(404)
                return
            corpo = texto.encode()
            tipo = "text/css; charset=utf-8" if caminho.endswith(".css") else "text/javascript; charset=utf-8"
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
    mem["eventos"] = [e for i, e in enumerate(mem["eventos"]) if e not in mem["eventos"][:i]]     # repetidos de versoes antigas
    guardar_andados(True)
    testes.update(ler_json(os.path.join(DADOS, "testes.json"), {}))
    if avisos:
        avisos.ligar(mem, trava, evento, DADOS, salvar)
    for f in (laco, laco_mundo, laco_mapa, laco_skins, laco_chat):
        threading.Thread(target=f, daemon=True).start()
    print("Painel no ar na porta", PORTA)
    ThreadingHTTPServer(("", PORTA), Pagina).serve_forever()
