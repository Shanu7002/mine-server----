package minhaserver.titulos;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetPlayerTeamPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/**
 * Tarefas com 5 niveis (veja Caminho). Cada nivel da uma recompensa, retirada no altar do lobby, e o titulo.
 * /tasks mostra o progresso em qualquer lugar. /badge troca o titulo ao lado do nick, tambem em qualquer lugar.
 * Os chefes de evento ficam em Invasor.
 */
public final class Titulos implements ModInitializer {
    /** Etiqueta de brincadeira: vale para quem tem /tag NICK add formiga, e fica em portugues para todos. */
    static final String FORMIGA = "formiga";

    private static final Map<UUID, String> IDIOMAS = new HashMap<>();

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((comandos, registros, ambiente) -> {
            comandos.register(Commands.literal("tasks").executes(c -> {
                ServerPlayer j = c.getSource().getPlayerOrException();
                conferir(j);
                TelaTarefas.abrir(j, false);
                return 1;
            }).then(Commands.literal("merchant").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("set").executes(c -> Mercador.marcar(c.getSource().getPlayerOrException())))
                    .then(Commands.literal("unset").executes(c -> Mercador.desmarcar(c.getSource()))))
                    .then(entrega())
                    .then(nivel())
                    .then(Commands.literal("altar").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("set").executes(c -> Altar.marcar(c.getSource().getPlayerOrException())))
                    .then(Commands.literal("unset").executes(c -> Altar.desmarcar(c.getSource())))));
            comandos.register(Commands.literal("runes").executes(c -> Bolsa.abrir(c.getSource().getPlayerOrException())));
            comandos.register(Commands.literal("badge").executes(c -> {
                TelaTag.abrir(c.getSource().getPlayerOrException());
                return 1;
            }));
        });
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            Ficha.ler(s.getWorldPath(LevelResource.ROOT).resolve("titulos.json"));
            IDIOMAS.clear();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> Ficha.gravarAgora());
        ServerTickEvents.END_SERVER_TICK.register(Titulos::tique);
        Poderes.ligar();
        Altar.ligar();
        Mercador.ligar();
        Dano.ligar();
        Invasor.ligar();
        Reliquia.ligar();
        Guia.ligar();
    }

    /** /tasks give: so op, para testar uma recompensa sem ter o nivel. Nao conta como retirada. */
    private static LiteralArgumentBuilder<CommandSourceStack> entrega() {
        var tudo = Commands.literal("give").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (Caminho t : Caminho.values()) {
            tudo.then(Commands.literal(t.name().toLowerCase(Locale.ROOT)).then(Commands.argument("level", IntegerArgumentType.integer(1, Caminho.NIVEIS))
                    .executes(c -> dar(c.getSource().getPlayerOrException(), t, IntegerArgumentType.getInteger(c, "level")))
                    .then(Commands.argument("player", EntityArgument.player())
                            .executes(c -> dar(EntityArgument.getPlayer(c, "player"), t, IntegerArgumentType.getInteger(c, "level"))))));
        }
        return tudo;
    }

    /** /tasks level: so op. Define o nivel de alguem, de 0 a 5, para cima ou para baixo. */
    private static LiteralArgumentBuilder<CommandSourceStack> nivel() {
        var tudo = Commands.literal("level").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (Caminho t : Caminho.values()) {
            tudo.then(Commands.literal(t.name().toLowerCase(Locale.ROOT)).then(Commands.argument("level", IntegerArgumentType.integer(0, Caminho.NIVEIS))
                    .executes(c -> definir(c.getSource(), c.getSource().getPlayerOrException(), t, IntegerArgumentType.getInteger(c, "level")))
                    .then(Commands.argument("player", EntityArgument.player())
                            .executes(c -> definir(c.getSource(), EntityArgument.getPlayer(c, "player"), t, IntegerArgumentType.getInteger(c, "level"))))));
        }
        return tudo;
    }

    private static int definir(CommandSourceStack quem, ServerPlayer j, Caminho t, int nivel) {
        t.definir(j, Ficha.de(j.getUUID()), nivel);
        conferir(j);
        Ficha.gravar();
        quem.sendSuccess(() -> Component.translatable("titulos.nivel_definido", j.getScoreboardName(), "" + nivel, t.nome(0)), true);
        return 1;
    }

    private static int dar(ServerPlayer j, Caminho t, int nivel) {
        j.getInventory().placeItemBackInInventory(Itens.fazer(j, t, nivel), Prediction.SERVER_ONLY);
        return 1;
    }

    private static void tique(MinecraftServer s) {
        Poderes.tique(s);
        Invasor.tique(s);
        Reliquia.tique(s);
        if (s.getTickCount() % 20 == 0) {
            Altar.segundo(s);
            Mercador.segundo(s);
            Guia.segundo(s);
        }
        if (s.getTickCount() % 100 == 0) {
            for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers())) {
                conferir(j);
            }
        }
        if (s.getTickCount() % 20 == 0) {
            for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers())) conferirIdioma(j);
        }
        if (s.getTickCount() % 600 == 0) Ficha.gravar();
    }

    /** Sobe os niveis alcancados e deixa o nick com o titulo escolhido. */
    static void conferir(ServerPlayer j) {
        Ficha f = Ficha.de(j.getUUID());
        f.nick = j.getScoreboardName();
        for (Caminho c : Caminho.values()) {
            double feito = c.feito(j, f);
            if (!Double.valueOf(feito).equals(f.feito.put(c.name(), feito))) Ficha.mudou();
            int antes = f.nivel(c), nivel = antes;
            while (nivel < Caminho.NIVEIS && feito >= c.metas[nivel]) nivel++;
            if (nivel == antes) continue;
            f.niveis.put(c.name(), nivel);
            if (f.tag == null) f.tag = c.name();
            Ficha.mudou();
            j.level().getServer().getPlayerList().broadcastSystemMessage(
                    Component.translatable("titulos.subiu", j.getScoreboardName(), c.etiqueta(nivel)), false);
            j.sendSystemMessage(Component.translatable("titulos.va_ao_altar").withStyle(ChatFormatting.GRAY));
            j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
        }
        mostrar(j);
    }

    /** O titulo escolhido, ou null. "" quer dizer que a pessoa preferiu ficar sem. */
    static MutableComponent etiqueta(ServerPlayer j, String tag) {
        if (FORMIGA.equals(tag)) return j.entityTags().contains(FORMIGA) ? Component.literal("[Formiga]").withStyle(ChatFormatting.DARK_RED) : null;
        for (Caminho c : Caminho.values()) {
            int nivel = Ficha.de(j.getUUID()).nivel(c);
            if (c.name().equals(tag) && nivel > 0) return c.etiqueta(nivel);
        }
        return null;
    }

    /** O jogo mostra o prefixo do time em cima da cabeca, no chat e no tab. Cada jogador tem o seu time. */
    static void mostrar(ServerPlayer j) {
        Scoreboard placar = j.level().getServer().getScoreboard();
        String nick = j.getScoreboardName();
        MutableComponent etiqueta = etiqueta(j, Ficha.de(j.getUUID()).tag);
        PlayerTeam time = placar.getPlayerTeam("titulo_" + nick);
        if (etiqueta == null) {
            if (time != null) placar.removePlayerTeam(time);
            return;
        }
        if (time == null) {
            time = placar.addPlayerTeam("titulo_" + nick);
            time.setSeeFriendlyInvisibles(false);
        }
        Component prefixo = etiqueta.append(" ");
        if (!prefixo.equals(time.getPlayerPrefix())) time.setPlayerPrefix(prefixo);
        if (placar.getPlayersTeam(nick) != time) placar.addPlayerToTeam(nick, time);
    }

    /** Quem troca o idioma no meio do jogo recebe de novo, ja traduzido, tudo o que o jogo dele guarda: titulos, itens, nomes e a barra do chefe. */
    private static void conferirIdioma(ServerPlayer j) {
        String idioma = j.clientInformation().language(), antes = IDIOMAS.put(j.getUUID(), idioma);
        if (idioma.equals(antes)) return;
        for (PlayerTeam time : j.level().getServer().getScoreboard().getPlayerTeams()) {
            if (time.getName().startsWith("titulo_")) j.connection.send(ClientboundSetPlayerTeamPacket.createAddOrModifyPacket(time, false));
        }
        if (antes == null) return;      // acabou de entrar: o resto ja foi no idioma certo
        j.containerMenu.sendAllDataToRemote();
        for (Entity e : j.level().getEntities(j, j.getBoundingBox().inflate(160), e -> e.hasCustomName() || e instanceof Display || e instanceof ItemEntity)) {
            var dados = e.getEntityData().getNonDefaultValues();
            if (dados != null) j.connection.send(new ClientboundSetEntityDataPacket(e.getId(), dados));
        }
        Invasor.traduzir(j);
    }
}
