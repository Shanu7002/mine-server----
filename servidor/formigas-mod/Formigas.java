package minhaserver;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.BossEvent.BossBarOverlay;
import net.minecraft.world.level.Level;

/**
 * A piada das formigas no PC do Quinco: quanto mais quente o PC, mais formiga morre. Se ele aceitou a
 * telemetria (mod pc-do-jogador), a temperatura e a de verdade. Senao e inventada e sobe com o que ele
 * faz no jogo. Nao mexe em nada do jogo em si.
 * Vale para o nick dele e para quem tiver a etiqueta: /tag NICK add formiga
 */
public final class Formigas implements ModInitializer {
    private static final String NICK = "(qu|k)[ie]n?[ckq]+u?o.*2014.*";
    private static final double FRIO = 45, PERTO = 16;
    private static final long[] MARCOS = {10, 50, 100, 500, 1000, 2500, 5000, 10000, 25000, 50000, 100000};
    private static final String[] TITULOS = {"Pisador de Formiga", "Dedetizador", "Inimigo do Formigueiro",
            "Tamanduá", "Tamanduá-Bandeira", "Cooler do Inferno", "Terror da Rainha", "Fim do Formigueiro",
            "Extinção em Massa", "Lenda das Formigas", "Deus do Baygon"};
    private static final String[] ENTRADAS = {"As formigas já sentiram o cooler ligar.",
            "O formigueiro da placa-mãe entrou em alerta.", "A rainha mandou evacuar o gabinete.",
            "Tem formiga fazendo a mala."};
    private static final String[] SUSTOS = {"Uma formiga entrou na fonte.", "Acharam o caminho da placa de vídeo.",
            "Formiga fazendo ninho no cooler.", "Roeram um cabo. Era importante."};

    private static final Random SORTE = new Random();
    private static final Map<UUID, Pc> DENTRO = new HashMap<>();
    private static Path arquivo;

    private static final class Pc {
        double temp = FRIO, resto, x, y, z;
        long mortas, travadas, avisou;
        int segundos;
        ServerBossEvent barra;
    }

    @Override
    public void onInitialize() {
        arquivo = FabricLoader.getInstance().getGameDir().resolve("formigas.properties");
        Thread t = new Thread(Formigas::laco, "Formigas");
        t.setDaemon(true);
        t.start();
    }

    private static void laco() {
        while (true) {
            try {
                Thread.sleep(1000);
                if (FabricLoader.getInstance().getGameInstance() instanceof MinecraftServer s) s.execute(() -> segundo(s));
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                System.err.println("[Formigas] " + e);
            }
        }
    }

    private static boolean ehEle(ServerPlayer j) {
        return j.entityTags().contains("formiga")
                || j.getScoreboardName().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "").matches(NICK);
    }

    private static void segundo(MinecraftServer s) {
        try {
            List<ServerPlayer> todos = new ArrayList<>(s.getPlayerList().getPlayers());
            Set<UUID> agora = new HashSet<>();
            for (ServerPlayer j : todos) {
                if (!ehEle(j)) continue;
                agora.add(j.getUUID());
                Pc pc = DENTRO.get(j.getUUID());
                if (pc == null) {
                    pc = ler(j.getUUID());
                    DENTRO.put(j.getUUID(), pc);
                    chegou(s, j, pc);
                }
                viver(s, j, pc, todos);
            }
            DENTRO.entrySet().removeIf(e -> {
                if (agora.contains(e.getKey())) return false;
                e.getValue().barra.removeAllPlayers();
                gravar(e.getKey(), e.getValue());
                return true;
            });
        } catch (Throwable e) {
            System.err.println("[Formigas] " + e);
        }
    }

    private static void chegou(MinecraftServer s, ServerPlayer j, Pc pc) {
        pc.barra = new ServerBossEvent(UUID.randomUUID(), Component.literal(""), BossBarColor.GREEN, BossBarOverlay.NOTCHED_10);
        pc.x = j.getX();
        pc.y = j.getY();
        pc.z = j.getZ();
        falar(s, "O PC do " + nome(j) + " ligou. " + ENTRADAS[SORTE.nextInt(ENTRADAS.length)]
                + (pc.mortas > 0 ? " Já foram " + formigas(pc.mortas) + "." : ""), ChatFormatting.GOLD);
        titulo(j, "PC ligado", "Mais quente, mais formiga morta", ChatFormatting.GOLD);
    }

    private static void viver(MinecraftServer s, ServerPlayer j, Pc pc, List<ServerPlayer> todos) {
        double dx = j.getX() - pc.x, dy = j.getY() - pc.y, dz = j.getZ() - pc.z;
        pc.x = j.getX();
        pc.y = j.getY();
        pc.z = j.getZ();
        pc.segundos++;

        double real = real(j.getUUID());
        boolean deVerdade = real > 0;
        double calor = 0;
        if (dx * dx + dy * dy + dz * dz > 4) calor += 0.18;
        if (j.isSprinting()) calor += 0.06;
        if (j.isSwinging()) calor += 0.12;
        if (j.level().dimension() == Level.NETHER) calor += 0.15;
        if (j.isInLava()) calor += 6;
        else if (j.isOnFire()) calor += 3;
        if (j.isInWaterOrRain()) calor -= 0.4;
        if (deVerdade) pc.temp += (real - pc.temp) * 0.3;
        else pc.temp = Math.max(30, Math.min(100, pc.temp) + calor - 0.004 * (pc.temp - FRIO));

        if (!deVerdade && pc.segundos % 60 == 0 && SORTE.nextInt(20) == 0) {
            pc.temp += 12;
            j.sendOverlayMessage(Component.literal(SUSTOS[SORTE.nextInt(SUSTOS.length)] + " +12 °C").withStyle(ChatFormatting.RED));
        }

        long antes = pc.mortas;
        double q = Math.max(0, pc.temp - 50) / 10;
        pc.resto += q * q * 0.04;
        long novas = (long) pc.resto;
        pc.resto -= novas;
        pc.mortas += novas;
        if (novas > 0) j.level().sendParticles(ParticleTypes.SMOKE, j.getX(), j.getY() + 1, j.getZ(), 4, 0.3, 0.4, 0.3, 0.01);
        // Um PC de verdade pode ficar horas a 90 graus: ai conta uma vez a cada 10 minutos.
        if (deVerdade ? pc.temp >= 90 && System.currentTimeMillis() - pc.avisou >= 600_000 : pc.temp >= 100) {
            superaqueceu(s, j, pc, deVerdade);
        }
        for (int i = 0; i < MARCOS.length; i++) {
            if (antes < MARCOS[i] && pc.mortas >= MARCOS[i]) {
                falar(s, nome(j) + " passou de " + formigas(MARCOS[i]) + " e virou " + TITULOS[i] + "!", ChatFormatting.GREEN);
            }
        }

        pc.barra.setName(Component.literal(String.format(Locale.ROOT, "PC do %s: %.0f °C%s  |  %s  |  %s",
                nome(j), pc.temp, deVerdade ? " de verdade" : "", formigas(pc.mortas), cargo(pc.mortas))));
        pc.barra.setProgress((float) Math.max(0, Math.min(1, (pc.temp - 30) / 70)));
        pc.barra.setColor(pc.temp >= 80 ? BossBarColor.RED : pc.temp >= 60 ? BossBarColor.YELLOW : BossBarColor.GREEN);
        // So ele e quem esta por perto veem a barra.
        List<ServerPlayer> veem = new ArrayList<>();
        for (ServerPlayer o : todos) {
            if (o == j || o.level() == j.level() && o.distanceToSqr(j) <= PERTO * PERTO) veem.add(o);
        }
        for (ServerPlayer o : new ArrayList<>(pc.barra.getPlayers())) if (!veem.contains(o)) pc.barra.removePlayer(o);
        for (ServerPlayer o : veem) pc.barra.addPlayer(o);

        if (pc.segundos % 30 == 0) gravar(j.getUUID(), pc);
    }

    private static void superaqueceu(MinecraftServer s, ServerPlayer j, Pc pc, boolean deVerdade) {
        long cozidas = 30 + SORTE.nextInt(71);
        pc.mortas += cozidas;
        pc.travadas++;
        double pico = pc.temp;
        if (!deVerdade) pc.temp = 60;
        j.level().sendParticles(ParticleTypes.LARGE_SMOKE, j.getX(), j.getY() + 1, j.getZ(), 60, 0.5, 0.8, 0.5, 0.03);
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1, 0.8f);
        titulo(j, "SUPERAQUECEU", formigas(cozidas) + " de uma vez", ChatFormatting.RED);
        // No chat de todos, no maximo uma vez a cada 10 minutos.
        long agora = System.currentTimeMillis();
        if (agora - pc.avisou >= 600_000) {
            pc.avisou = agora;
            falar(s, "O PC do " + nome(j) + " bateu " + Math.round(pico) + " °C" + (deVerdade ? " de verdade" : "") + ": " + formigas(cozidas) + " de uma vez.", ChatFormatting.RED);
        }
        gravar(j.getUUID(), pc);
    }

    /** Temperatura medida no PC dele nos ultimos 20 segundos, ou -1. */
    private static double real(UUID id) {
        if (FabricLoader.getInstance().getObjectShare().get("pc-do-jogador:temperaturas") instanceof Map<?, ?> m
                && m.get(id) instanceof long[] v && System.currentTimeMillis() - v[1] < 20_000) return v[0];
        return -1;
    }

    private static String cargo(long mortas) {
        String c = "Hospedeiro";
        for (int i = 0; i < MARCOS.length; i++) if (mortas >= MARCOS[i]) c = TITULOS[i];
        return c;
    }

    private static String nome(ServerPlayer j) {
        return j.getScoreboardName();
    }

    private static String formigas(long n) {
        return String.format(Locale.ROOT, "%,d", n).replace(',', '.') + (n == 1 ? " formiga morta" : " formigas mortas");
    }

    private static void falar(MinecraftServer s, String texto, ChatFormatting cor) {
        s.getPlayerList().broadcastSystemMessage(Component.literal(texto).withStyle(cor), false);
    }

    private static void titulo(ServerPlayer j, String grande, String pequeno, ChatFormatting cor) {
        j.connection.send(new ClientboundSetTitlesAnimationPacket(10, 50, 15));
        j.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(pequeno)));
        j.connection.send(new ClientboundSetTitleTextPacket(Component.literal(grande).withStyle(cor)));
    }

    private static Properties tudo() {
        Properties p = new Properties();
        if (Files.exists(arquivo)) {
            try (Reader r = Files.newBufferedReader(arquivo)) {
                p.load(r);
            } catch (Exception e) {
                System.err.println("[Formigas] " + e);
            }
        }
        return p;
    }

    private static Pc ler(UUID id) {
        Pc pc = new Pc();
        String[] v = tudo().getProperty(id.toString(), "").split(";");
        try {
            if (v.length == 3) {
                long mortas = Long.parseLong(v[0]), travadas = Long.parseLong(v[1]);
                double temp = Double.parseDouble(v[2]);
                pc.mortas = mortas;
                pc.travadas = travadas;
                pc.temp = temp;
            }
        } catch (NumberFormatException e) {
            System.err.println("[Formigas] " + e);
        }
        return pc;
    }

    /** formigas.properties: uuid=mortas;superaquecimentos;temperatura */
    private static void gravar(UUID id, Pc pc) {
        try {
            Properties p = tudo();
            p.setProperty(id.toString(), pc.mortas + ";" + pc.travadas + ";" + String.format(Locale.ROOT, "%.1f", pc.temp));
            Path novo = arquivo.resolveSibling("formigas.properties.novo");
            try (Writer w = Files.newBufferedWriter(novo)) {
                p.store(w, null);
            }
            Files.move(novo, arquivo, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) {
            System.err.println("[Formigas] " + e);
        }
    }
}
