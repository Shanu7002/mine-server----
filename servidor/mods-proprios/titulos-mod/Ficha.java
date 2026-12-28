package minhaserver.titulos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** O que cada jogador ja conquistou. Tudo em titulos.json, dentro do mundo: mundo novo comeca do zero. */
final class Ficha {
    final Map<String, Integer> niveis = new LinkedHashMap<>();   // o maior nivel alcancado
    final Map<String, Integer> pegos = new LinkedHashMap<>();    // o nivel ja retirado no altar
    String nick;
    final List<Premio> premios = new ArrayList<>();              // de chefes, esperando a pessoa poder abrir
    final Map<String, Double> feito = new LinkedHashMap<>();     // progresso, para o painel
    final Map<String, Integer> compras = new LinkedHashMap<>();  // o que ja comprou hoje do Mercador
    String diaDasCompras;
    final Map<String, double[]> ajustes = new LinkedHashMap<>(); // do /tasks level: quanto somar ao progresso, e a contagem do jogo naquela hora
    final Map<String, JsonElement> runas = new LinkedHashMap<>(); // o que esta guardado no espaco de runas
    String tag;
    boolean guia;                                                // ja ganhou o livro do guia
    int chefes, colheitas, flechadas, desafios;
    final Set<String> estruturas = new LinkedHashSet<>();
    long salvou;                                                 // quando o Imortal pode evitar a morte de novo

    int nivel(Caminho c) {
        return niveis.getOrDefault(c.name(), 0);
    }

    int pego(Caminho c) {
        return pegos.getOrDefault(c.name(), 0);
    }

    /** O painel mostra o que estiver aqui: tarefa ou chefe novo aparece la sozinho. */
    private static void porTextosDoPainel() {
        List<Map<String, Object>> l = new ArrayList<>();
        Map<String, Object> chefes = new LinkedHashMap<>();
        try (Reader r = new InputStreamReader(Ficha.class.getResourceAsStream("/data/titulos/lang/pt_br.json"), StandardCharsets.UTF_8)) {
            Map<?, ?> textos = JSON.fromJson(r, Map.class);
            for (Caminho c : Caminho.values()) {
                Map<String, Object> t = new LinkedHashMap<>();
                List<Object> premios = new ArrayList<>();
                for (int n = 1; n <= Caminho.NIVEIS; n++) premios.add(textos.get(c.chave() + ".premio." + n));
                t.put("id", c.name());
                t.put("nome", textos.get(c.chave()));
                t.put("tarefa", textos.get(c.chave() + ".tarefa"));
                t.put("conta", textos.get(c.chave() + ".meta"));
                t.put("metas", c.metas);
                t.put("premios", premios);
                l.add(t);
            }
            for (Chefe chefe : Chefe.values()) chefes.put(chefe.name(), textos.get("titulos.chefe." + chefe.chave()));
        } catch (IOException | RuntimeException e) {
            System.err.println("[Titulos] sem os textos para o painel: " + e);
        }
        tudo.tarefas = l;
        tudo.chefes = chefes;
    }

    /** O que um chefe deixou para esta pessoa. */
    record Premio(String chefe, int nivel, List<JsonElement> itens) {}

    record Lugar(String mundo, int x, int y, int z) {
        static Lugar de(ServerPlayer jogador) {
            BlockPos onde = jogador.blockPosition();
            return new Lugar(jogador.level().dimension().identifier().toString(), onde.getX(), onde.getY(), onde.getZ());
        }

        boolean em(Level qual) {
            return mundo.equals(qual.dimension().identifier().toString());
        }

        BlockPos bloco() {
            return new BlockPos(x, y, z);
        }
    }

    private static final class Arquivo {
        List<Map<String, Object>> tarefas;                       // nomes e metas, para o painel
        Map<String, Object> chefes;                              // nomes, para o painel
        Lugar altar, mercador, guia;
        Map<String, Ficha> jogadores = new LinkedHashMap<>();
    }

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path arquivo;
    private static Arquivo tudo = new Arquivo();
    private static volatile boolean mudou;
    private static boolean estragado;

    // Um de cada vez e na ordem: uma gravacao velha nunca cai por cima de uma nova.
    private static final ExecutorService GRAVADOR = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("Titulos").factory());
    private static CompletableFuture<Void> gravacao = CompletableFuture.completedFuture(null);

    static void ler(Path onde) {
        arquivo = onde;
        mudou = false;
        estragado = false;
        tudo = Files.exists(onde) ? abrir(onde) : new Arquivo();
        porTextosDoPainel();
    }

    private static Arquivo abrir(Path onde) {
        try (Reader r = Files.newBufferedReader(onde)) {
            Arquivo a = JSON.fromJson(r, Arquivo.class);
            if (a != null && a.jogadores != null) return a;
        } catch (IOException | JsonParseException e) {
            // Nao grava por cima: o arquivo estragado ainda pode ser consertado na mao.
            estragado = true;
            System.err.println("[Titulos] titulos.json com erro, nada sera gravado ate arrumar: " + e);
        }
        return new Arquivo();
    }

    static Ficha de(UUID id) {
        return tudo.jogadores.computeIfAbsent(id.toString(), x -> new Ficha());
    }

    static Lugar altar() {
        return tudo.altar;
    }

    static void altar(Lugar l) {
        tudo.altar = l;
        mudou();
    }

    static Lugar mercador() {
        return tudo.mercador;
    }

    static void mercador(Lugar l) {
        tudo.mercador = l;
        mudou();
    }

    static Lugar guiaDoLobby() {
        return tudo.guia;
    }

    static void guiaDoLobby(Lugar l) {
        tudo.guia = l;
        mudou();
    }

    static void mudou() {
        mudou = true;
    }

    static void gravar() {
        if (!mudou || estragado || arquivo == null) return;
        mudou = false;
        String texto = JSON.toJson(tudo);
        gravacao = CompletableFuture.runAsync(() -> escrever(texto), GRAVADOR);
    }

    /** Espera terminar: para quando o inventario precisa ser gravado junto, e para quando o servidor desliga. */
    static void gravarAgora() {
        gravar();
        gravacao.join();
    }

    private static void escrever(String texto) {
        try {
            Path novo = arquivo.resolveSibling("titulos.json.novo");
            Files.writeString(novo, texto);
            Files.move(novo, arquivo, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            mudou = true;
            System.err.println("[Titulos] nao consegui gravar titulos.json: " + e);
        }
    }
}
