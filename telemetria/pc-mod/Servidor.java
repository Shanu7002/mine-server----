package minhaserver.pc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.level.ServerPlayer;

/** Recebe os dados e grava em painel-pcs.json, que o painel le. O mod das formigas usa a temperatura. */
public final class Servidor implements DedicatedServerModInitializer {
    /** uuid -> {temperatura, hora em ms}. So tipos do Java, para os dois mods nao dependerem um do outro. */
    private static final Map<UUID, long[]> TEMPS = new ConcurrentHashMap<>();
    private static final Map<String, String> LINHAS = new TreeMap<>();
    private static final Map<String, Long> HORAS = new TreeMap<>();
    // So esta linha mexe nas listas e no arquivo, para o jogo nao esperar o disco.
    private static final ExecutorService GRAVADOR = Executors.newSingleThreadExecutor(
            Thread.ofPlatform().daemon().name("PC do jogador").factory());

    @Override
    public void onInitializeServer() {
        FabricLoader.getInstance().getObjectShare().put("pc-do-jogador:temperaturas", TEMPS);
        ServerPlayNetworking.registerGlobalReceiver(Dados.TIPO, (d, c) -> GRAVADOR.execute(() -> chegou(c.player(), d)));
    }

    private static int entre(int v, int min, int max) {
        return v < min || v > max ? -1 : v;
    }

    private static void chegou(ServerPlayer j, Dados d) {
        try {
            long agora = System.currentTimeMillis();
            String nome = j.getScoreboardName().replaceAll("[^A-Za-z0-9_]", "");
            Long antes = HORAS.get(nome);
            if (antes != null && agora - antes < 2000) return;
            HORAS.put(nome, agora);
            int cpu = entre(d.tempCpu(), 1, 125), gpu = entre(d.tempGpu(), 1, 125);
            if (cpu > 0 || gpu > 0) TEMPS.put(j.getUUID(), new long[] {Math.max(cpu, gpu), agora});
            LINHAS.put(nome, "{\"t\":" + agora / 1000 + ",\"tcpu\":" + cpu + ",\"tgpu\":" + gpu
                    + ",\"cpu\":" + entre(d.usoCpu(), 0, 100) + ",\"gpu\":" + entre(d.usoGpu(), 0, 100)
                    + ",\"mem\":" + entre(d.memUsada(), 0, 4_000_000) + ",\"memt\":" + entre(d.memTotal(), 1, 4_000_000)
                    + ",\"fps\":" + entre(d.fps(), 0, 10_000)
                    + ",\"disco\":" + entre(d.discoUsado(), 0, 1_000_000) + ",\"discot\":" + entre(d.discoTotal(), 1, 1_000_000)
                    + ",\"tomada\":" + entre(d.tomada(), 0, 1) + ",\"bateria\":" + entre(d.bateria(), 0, 100)
                    + ",\"nome\":\"" + d.cpu().replaceAll("[^A-Za-z0-9 .()@+-]", "") + "\"}");
            HORAS.entrySet().removeIf(e -> agora - e.getValue() > 60_000);
            LINHAS.keySet().retainAll(HORAS.keySet());
            StringBuilder s = new StringBuilder("{");
            LINHAS.forEach((n, l) -> s.append(s.length() > 1 ? "," : "").append('"').append(n).append("\":").append(l));
            Path arq = FabricLoader.getInstance().getGameDir().resolve("painel-pcs.json"), novo = arq.resolveSibling("painel-pcs.json.novo");
            Files.writeString(novo, s.append('}'));
            Files.move(novo, arq, StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable e) {
            System.err.println("[PC do jogador] " + e);
        }
    }
}
