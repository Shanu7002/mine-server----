package minhaserver;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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

/**
 * A piada das formigas que estragaram o PC do Quinco: se o PC dele esquenta, a culpa e delas.
 * A temperatura e sempre a medida pelo mod pc-do-jogador. Sem medida, nao mostra numero nenhum.
 * Nao mexe em nada do jogo em si.
 * Vale para o nick dele e para quem tiver a etiqueta: /tag NICK add formiga
 * Os textos ficam em data/formigas/lang: cada jogador ve no idioma do jogo dele.
 */
public final class Formigas implements ModInitializer {
    private static final String NICK = "(qu|k)[ie]n?[ckq]+u?o.*2014.*";
    private static final double PERTO = 16;
    private static final int[] GRAUS = {60, 70, 80, 90};      // onde comeca cada fase. Abaixo da primeira, sem formiga
    private static final int FOLGA = 4;                       // so volta de fase com estes graus a menos, para nao ficar indo e vindo
    private static final int AVISA = 2, FRASES = 3;           // fase que ja avisa todo mundo, e frases de cada fase
    private static final int SEM_MEDIDA = 60;                 // segundos ate avisar que nada foi medido
    private static final long ENTRE_AVISOS = 10 * 60_000;

    private static final Random SORTE = new Random();
    private static final Map<UUID, Pc> DENTRO = new HashMap<>();

    private static final class Pc {
        int fase, pior, segundos;
        long avisou;
        boolean mediu, reclamou;
        ServerBossEvent barra;
    }

    @Override
    public void onInitialize() {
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
                viver(s, j, DENTRO.computeIfAbsent(j.getUUID(), id -> new Pc()), todos);
            }
            DENTRO.entrySet().removeIf(e -> {
                if (agora.contains(e.getKey())) return false;
                if (e.getValue().barra != null) e.getValue().barra.removeAllPlayers();
                return true;
            });
        } catch (Throwable e) {
            System.err.println("[Formigas] " + e);
        }
    }

    private static void viver(MinecraftServer s, ServerPlayer j, Pc pc, List<ServerPlayer> todos) {
        pc.segundos++;
        int temp = real(j.getUUID());
        if (temp < 0) {
            if (pc.barra != null) pc.barra.removeAllPlayers();
            if (!pc.mediu && !pc.reclamou && pc.segundos >= SEM_MEDIDA) {
                pc.reclamou = true;
                j.sendSystemMessage(Component.translatable("formigas.sem_medida").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        pc.mediu = true;

        int antes = pc.fase;
        while (pc.fase < GRAUS.length && temp >= GRAUS[pc.fase]) pc.fase++;
        while (pc.fase > 0 && temp < GRAUS[pc.fase - 1] - FOLGA) pc.fase--;
        if (pc.fase > antes && pc.fase >= AVISA) esquentou(s, j, pc, temp);
        if (pc.fase < AVISA && pc.pior >= AVISA) {
            pc.pior = 0;
            falar(s, Component.translatable("formigas.esfriou", nome(j), "" + temp), ChatFormatting.GREEN);
        }

        if (pc.fase > AVISA) j.level().sendParticles(ParticleTypes.SMOKE, j.getX(), j.getY() + 1, j.getZ(), 4, 0.3, 0.4, 0.3, 0.01);
        if (pc.barra == null) pc.barra = new ServerBossEvent(UUID.randomUUID(), Component.empty(), BossBarColor.GREEN, BossBarOverlay.NOTCHED_10);
        pc.barra.setName(Component.translatable("formigas.barra", nome(j), "" + temp, Component.translatable("formigas.fase." + pc.fase)));
        pc.barra.setProgress(Math.clamp((temp - 30) / 70f, 0, 1));
        pc.barra.setColor(pc.fase > AVISA ? BossBarColor.RED : pc.fase > 0 ? BossBarColor.YELLOW : BossBarColor.GREEN);
        // So ele e quem esta por perto veem a barra.
        List<ServerPlayer> veem = new ArrayList<>();
        for (ServerPlayer o : todos) {
            if (o == j || o.level() == j.level() && o.distanceToSqr(j) <= PERTO * PERTO) veem.add(o);
        }
        for (ServerPlayer o : new ArrayList<>(pc.barra.getPlayers())) if (!veem.contains(o)) pc.barra.removePlayer(o);
        for (ServerPlayer o : veem) pc.barra.addPlayer(o);
    }

    /** Avisa todo mundo quando piora. A mesma fase so se repete depois de 10 minutos: um PC pode ficar horas quente. */
    private static void esquentou(MinecraftServer s, ServerPlayer j, Pc pc, int temp) {
        long agora = System.currentTimeMillis();
        if (pc.fase <= pc.pior && agora - pc.avisou < ENTRE_AVISOS) return;
        pc.pior = Math.max(pc.pior, pc.fase);
        pc.avisou = agora;
        Component culpa = Component.translatable("formigas.culpa." + pc.fase + "." + SORTE.nextInt(FRASES));
        falar(s, Component.translatable("formigas.quente", nome(j), "" + temp, culpa), pc.fase > AVISA ? ChatFormatting.RED : ChatFormatting.GOLD);
        if (pc.fase == AVISA) return;
        j.connection.send(new ClientboundSetTitlesAnimationPacket(10, 60, 15));
        j.connection.send(new ClientboundSetSubtitleTextPacket(culpa));
        j.connection.send(new ClientboundSetTitleTextPacket(Component.literal(temp + " °C").withStyle(ChatFormatting.RED)));
        j.level().sendParticles(ParticleTypes.LARGE_SMOKE, j.getX(), j.getY() + 1, j.getZ(), 60, 0.5, 0.8, 0.5, 0.03);
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.FIRE_EXTINGUISH, SoundSource.PLAYERS, 1, 0.8f);
    }

    /** Temperatura medida no PC nos ultimos 20 segundos, a maior entre processador e placa de video, ou -1. */
    private static int real(UUID id) {
        if (FabricLoader.getInstance().getObjectShare().get("pc-do-jogador:temperaturas") instanceof Map<?, ?> m
                && m.get(id) instanceof long[] v && System.currentTimeMillis() - v[1] < 20_000) return (int) v[0];
        return -1;
    }

    private static String nome(ServerPlayer j) {
        return j.getScoreboardName();
    }

    private static void falar(MinecraftServer s, MutableComponent texto, ChatFormatting cor) {
        s.getPlayerList().broadcastSystemMessage(texto.withStyle(cor), false);
    }
}
