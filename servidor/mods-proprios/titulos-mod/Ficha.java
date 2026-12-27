package minhaserver.titulos;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.Writer;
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

    /** O painel mostra o que estiver aqui: tarefa nova aparece la sozinha. */
    private static List<Map<String, Object>> tarefas() {
        List<Map<String, Object>> l = new ArrayList<>();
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
        } catch (IOException | RuntimeException e) {
            System.err.println("[Titulos] sem os textos para o painel: " + e);
        }
        return l;
    }

    /** O que um chefe deixou para esta pessoa. */
    record Premio(String chefe, int nivel, List<JsonElement> itens) {}

    record Lugar(String mundo, int x, int y, int z) {}

    private static final class Arquivo {
        List<Map<String, Object>> tarefas;                       // nomes e metas, para o painel
        Lugar altar, mercador, guia;
        Map<String, Ficha> jogadores = new LinkedHashMap<>();
    }

    private static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path arquivo;
    private static Arquivo tudo = new Arquivo();
    private static boolean mudou, estragado;

    static void ler(Path onde) {
        arquivo = onde;
        tudo = new Arquivo();
        mudou = estragado = false;
        if (!Files.exists(onde)) return;
        try (Reader r = Files.newBufferedReader(onde)) {
            Arquivo a = JSON.fromJson(r, Arquivo.class);
            if (a != null && a.jogadores != null) tudo = a;
        } catch (IOException | JsonParseException e) {
            // Nao grava por cima: o arquivo estragado ainda pode ser consertado na mao.
            estragado = true;
            System.err.println("[Titulos] titulos.json com erro, nada sera gravado ate arrumar: " + e);
        }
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
        tudo.tarefas = tarefas();
        try {
            Path novo = arquivo.resolveSibling("titulos.json.novo");
            try (Writer w = Files.newBufferedWriter(novo)) {
                JSON.toJson(tudo, w);
            }
            Files.move(novo, arquivo, StandardCopyOption.REPLACE_EXISTING);
            mudou = false;
        } catch (IOException e) {
            System.err.println("[Titulos] nao consegui gravar titulos.json: " + e);
        }
    }
}
