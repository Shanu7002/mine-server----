package minhaserver;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * A cada 5 segundos grava painel-jogadores.json na pasta do servidor, com quem esta dentro e o ping
 * que o proprio jogo mede. A cada 10 segundos, salva as estatisticas desses jogadores, que o jogo so
 * salvaria a cada 5 minutos ou quando a pessoa sai. Um erro aqui nunca derruba o servidor.
 */
public final class Painel implements ModInitializer {
    private static final long PAUSA = 5000;

    @Override
    public void onInitialize() {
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
            StringBuilder s = new StringBuilder("{\"t\":").append(System.currentTimeMillis() / 1000).append(",\"jogadores\":{");
            boolean primeiro = true;
            for (Object o : servidor.getPlayerList().getPlayers()) {
                ServerPlayer j = (ServerPlayer) o;
                if (salvar) j.getStats().save();
                if (!primeiro) s.append(',');
                primeiro = false;
                s.append('"').append(j.getScoreboardName().replaceAll("[^A-Za-z0-9_]", "")).append("\":")
                        .append(j.connection == null ? 0 : j.connection.latency());
            }
            Path novo = pasta.resolve("painel-jogadores.json.novo");
            Files.write(novo, s.append("}}").toString().getBytes(StandardCharsets.UTF_8));
            Files.move(novo, pasta.resolve("painel-jogadores.json"), StandardCopyOption.REPLACE_EXISTING);
        } catch (Throwable e) {
            System.err.println("[Painel do servidor] " + e);
        }
    }
}
