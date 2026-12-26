package minhaserver.lobby;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.PlayerSpawnFinder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * /lobby, para todos: leva ao ponto marcado com /lobby set (so op) ou, sem marca, ao bloco do
 * /setworldspawn. Tem que ficar parado 5 segundos sem levar dano, para nao
 * servir de fuga no meio da briga, e so da para usar de novo depois de 5 minutos.
 */
public final class Lobby implements ModInitializer {
    private static final int ESPERA = 5 * 20;
    private static final long DESCANSO = 5 * 60_000L;

    private static final Map<UUID, Pedido> PEDIDOS = new HashMap<>();
    private static final Map<UUID, Long> USOU = new HashMap<>();

    private static Path arquivo;
    private static Ponto marcado;

    private record Ponto(String mundo, double x, double y, double z, float yaw, float pitch) {}

    private static final class Pedido {
        final Vec3 onde;
        final ServerLevel mundo;
        float vida;
        int falta = ESPERA;

        Pedido(ServerPlayer j) {
            onde = j.position();
            mundo = j.level();
            vida = j.getHealth();
        }
    }

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((comandos, registros, ambiente) ->
                comandos.register(Commands.literal("lobby")
                        .executes(c -> pedir(c.getSource().getPlayerOrException()))
                        .then(Commands.literal("set").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(c -> marcar(c.getSource().getPlayerOrException())))
                        .then(Commands.literal("unset").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                                .executes(c -> desmarcar(c.getSource())))));
        arquivo = FabricLoader.getInstance().getGameDir().resolve("lobby.properties");
        ler();
        ServerTickEvents.END_SERVER_TICK.register(Lobby::tique);
    }

    private static int pedir(ServerPlayer j) {
        long falta = USOU.getOrDefault(j.getUUID(), 0L) + DESCANSO - System.currentTimeMillis();
        if (falta > 0) {
            long s = (falta + 999) / 1000;
            dizer(j, "Wait " + (s >= 60 ? s / 60 + " min " + s % 60 + " s" : s + " s") + " before using /lobby again.", ChatFormatting.RED);
            return 0;
        }
        if (PEDIDOS.putIfAbsent(j.getUUID(), new Pedido(j)) == null) dizer(j, "Stand still for 5 seconds.", ChatFormatting.GOLD);
        return 1;
    }

    private static void tique(MinecraftServer s) {
        if (PEDIDOS.isEmpty()) return;
        PEDIDOS.entrySet().removeIf(e -> {
            ServerPlayer j = s.getPlayerList().getPlayer(e.getKey());
            Pedido p = e.getValue();
            if (j == null || !j.isAlive()) return true;
            if (j.level() != p.mundo || j.position().distanceToSqr(p.onde) > 0.25) {
                dizer(j, "You moved. /lobby canceled.", ChatFormatting.RED);
                return true;
            }
            if (j.getHealth() < p.vida) {
                dizer(j, "You took damage. /lobby canceled.", ChatFormatting.RED);
                return true;
            }
            p.vida = j.getHealth();
            if (--p.falta > 0) return false;
            levar(s, j);
            return true;
        });
    }

    private static int marcar(ServerPlayer j) {
        Ponto p = new Ponto(j.level().dimension().identifier().toString(), j.getX(), j.getY(), j.getZ(), j.getYRot(), j.getXRot());
        Properties t = new Properties();
        t.setProperty("mundo", p.mundo);
        t.setProperty("x", "" + p.x);
        t.setProperty("y", "" + p.y);
        t.setProperty("z", "" + p.z);
        t.setProperty("yaw", "" + p.yaw);
        t.setProperty("pitch", "" + p.pitch);
        try (Writer w = Files.newBufferedWriter(arquivo)) {
            t.store(w, null);
        } catch (IOException e) {
            dizer(j, "Could not save the spot: " + e.getMessage(), ChatFormatting.RED);
            return 0;
        }
        marcado = p;
        dizer(j, "Done. /lobby now leads here.", ChatFormatting.GREEN);
        return 1;
    }

    private static int desmarcar(CommandSourceStack c) {
        try {
            Files.deleteIfExists(arquivo);
        } catch (IOException e) {
            c.sendFailure(Component.literal("Could not delete the spot: " + e.getMessage()));
            return 0;
        }
        marcado = null;
        c.sendSuccess(() -> Component.literal("Done. /lobby leads to the world spawn again."), false);
        return 1;
    }

    private static void ler() {
        if (!Files.exists(arquivo)) return;
        try (Reader r = Files.newBufferedReader(arquivo)) {
            Properties t = new Properties();
            t.load(r);
            marcado = new Ponto(t.getProperty("mundo"), Double.parseDouble(t.getProperty("x")), Double.parseDouble(t.getProperty("y")),
                    Double.parseDouble(t.getProperty("z")), Float.parseFloat(t.getProperty("yaw")), Float.parseFloat(t.getProperty("pitch")));
        } catch (Exception e) {
            System.err.println("[Lobby] lobby.properties com erro, vou usar o spawn do mundo: " + e);
        }
    }

    private static void levar(MinecraftServer s, ServerPlayer j) {
        Ponto p = marcado;
        if (p != null) {
            for (ServerLevel m : s.getAllLevels()) {
                if (!m.dimension().identifier().toString().equals(p.mundo)) continue;
                j.teleportTo(m, p.x, p.y, p.z, Set.of(), p.yaw, p.pitch, true);
                chegou(j);
                return;
            }
        }
        ServerLevel mundo = s.findRespawnDimension();
        BlockPos pos = s.getRespawnData().pos();
        mundo.getChunk(pos);   // sem o pedaco do mapa carregado, o jogo nao acharia o chao
        CompletableFuture<Vec3> lugar = PlayerSpawnFinder.findSpawn(mundo, pos);
        lugar.thenAcceptAsync(v -> {
            if (!j.isAlive() || j.hasDisconnected()) return;
            j.teleportTo(mundo, v.x, v.y, v.z, Set.of(), s.getRespawnData().yaw(), s.getRespawnData().pitch(), true);
            chegou(j);
        }, s);
    }

    private static void chegou(ServerPlayer j) {
        j.resetFallDistance();
        USOU.put(j.getUUID(), System.currentTimeMillis());
        j.createCommandSourceStack().sendSuccess(() -> Component.literal("Teleported " + j.getScoreboardName() + " to the lobby"), true);
    }

    private static void dizer(ServerPlayer j, String texto, ChatFormatting cor) {
        j.sendSystemMessage(Component.literal(texto).withStyle(cor));
    }
}
