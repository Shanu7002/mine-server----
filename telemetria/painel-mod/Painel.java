package minhaserver;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A cada 5 segundos grava painel-jogadores.json na pasta do servidor, com quem esta dentro, onde, e o ping
 * que o proprio jogo mede, mais o TPS e o tempo dos ticks desses 5 segundos. A cada 10 segundos, salva as estatisticas desses jogadores, que o jogo so
 * salvaria a cada 5 minutos ou quando a pessoa sai. Um erro aqui nunca derruba o servidor.
 */
public final class Painel implements ModInitializer {
    private static final long PAUSA = 5000;
    private static int ticksAntes = -1;
    private static long horaAntes;

    @Override
    public void onInitialize() {
        Chat.ligar();
        Mapa.ligar();
        Thread t = new Thread(this::laco, "Painel do servidor");
        t.setDaemon(true);
        t.start();
    }

    private void laco() {
        Path pasta = FabricLoader.getInstance().getGameDir();
        boolean avisou = false;
        for (long volta = 0; ; volta++) {
            try {
                Thread.sleep(PAUSA);
                if (FabricLoader.getInstance().getGameInstance() instanceof MinecraftServer servidor) {
                    boolean salvar = volta % 2 == 0;
                    // As listas do jogo so podem ser lidas na linha principal dele.
                    servidor.execute(() -> ler(servidor, pasta, salvar));
                }
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                if (!avisou) System.err.println("[Painel do servidor] " + e);
                avisou = true;
            }
        }
    }

    private static void ler(MinecraftServer servidor, Path pasta, boolean salvar) {
        try {
            StringBuilder onde = new StringBuilder();
            StringBuilder s = new StringBuilder("{\"t\":").append(System.currentTimeMillis() / 1000).append(",\"jogadores\":{");
            boolean primeiro = true;
            for (Object o : servidor.getPlayerList().getPlayers()) {
                ServerPlayer j = (ServerPlayer) o;
                if (salvar) j.getStats().save();
                if (!primeiro) s.append(',');
                primeiro = false;
                String nome = j.getScoreboardName().replaceAll("[^A-Za-z0-9_]", "");
                s.append('"').append(nome).append("\":").append(j.connection == null ? 0 : j.connection.latency());
                onde.append(onde.isEmpty() ? "" : ",").append('"').append(nome).append("\":[\"").append(j.level().dimension().identifier().getPath())
                        .append("\",").append(j.getBlockX()).append(',').append(j.getBlockY()).append(',').append(j.getBlockZ())
                        .append(',').append(Math.round(j.getYRot())).append(']');
            }
            s.append("},\"onde\":{").append(onde).append('}').append(ritmo(servidor)).append('}');
            Path novo = pasta.resolve("painel-jogadores.json.novo");
            Files.write(novo, s.toString().getBytes(StandardCharsets.UTF_8));
            Files.move(novo, pasta.resolve("painel-jogadores.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable e) {
            System.err.println("[Painel do servidor] " + e);
        }
    }

    /** TPS, tick medio e pior tick desde a ultima leitura. Vazio quando o jogo esta pausado, sem ninguem. */
    private static String ritmo(MinecraftServer servidor) {
        int ticks = servidor.getTickCount(), novos = ticks - ticksAntes;
        long agora = System.nanoTime();
        double segundos = (agora - horaAntes) / 1e9;
        boolean primeira = ticksAntes < 0;
        ticksAntes = ticks;
        horaAntes = agora;
        if (primeira || novos <= 0 || segundos <= 0) return "";
        long[] tempos = servidor.getTickTimesNanos();
        int n = Math.min(novos, tempos.length);
        long soma = 0, pior = 0;
        for (int i = 0; i < n; i++) {
            long t = tempos[Math.floorMod(ticks - i, tempos.length)];
            soma += t;
            pior = Math.max(pior, t);
        }
        return String.format(Locale.ROOT, ",\"tps\":%.2f,\"tick\":%.2f,\"pior\":%.2f",
                Math.min(20, novos / segundos), soma / 1e6 / n, pior / 1e6);
    }
}
