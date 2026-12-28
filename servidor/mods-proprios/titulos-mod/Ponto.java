package minhaserver.titulos;

import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Um ponto fixo do lobby, como o altar: guarda o lugar, recebe o clique e refaz as pecas que sumirem. */
final class Ponto {
    private static final double PERTO = 8;

    private final String marca;
    private final Supplier<Ficha.Lugar> lugar;
    private final Consumer<Ficha.Lugar> guardar;
    private final Block bloco;         // AIR quando nao tem
    private final int quantasPecas;
    private final BiConsumer<ServerLevel, BlockPos> montar;

    Ponto(String marca, Supplier<Ficha.Lugar> lugar, Consumer<Ficha.Lugar> guardar, Block bloco,
            int quantasPecas, BiConsumer<ServerLevel, BlockPos> montar) {
        this.marca = marca;
        this.lugar = lugar;
        this.guardar = guardar;
        this.bloco = bloco;
        this.quantasPecas = quantasPecas;
        this.montar = montar;
    }

    void ligar(Consumer<ServerPlayer> aoClicar) {
        // Antes da protecao do lobby, para o clique funcionar com tudo bloqueado em volta.
        Identifier cedo = Identifier.fromNamespaceAndPath("titulos", "cedo");
        UseBlockCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(cedo, (quem, mundo, mao, alvo) ->
                clicar(quem, mao, bloco != Blocks.AIR && aqui(mundo, alvo.getBlockPos(), 0), aoClicar));
        UseEntityCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(cedo, (quem, mundo, mao, alvo, onde) ->
                clicar(quem, mao, ehPeca(alvo), aoClicar));
        // Sobra de um ponto que mudou de lugar com aquele pedaco do mapa fechado.
        ServerEntityEvents.ENTITY_LOAD.register((peca, mundo) -> {
            if (ehPeca(peca) && !aqui(mundo, peca.blockPosition(), 3)) mundo.getServer().execute(peca::discard);
        });
    }

    private InteractionResult clicar(Player quem, InteractionHand mao, boolean acertou,
            Consumer<ServerPlayer> aoClicar) {
        if (!acertou || !(quem instanceof ServerPlayer jogador)) return InteractionResult.PASS;
        if (mao == InteractionHand.MAIN_HAND && !jogador.isSpectator()) aoClicar.accept(jogador);
        return InteractionResult.SUCCESS_SERVER;
    }

    private boolean ehPeca(Entity alguma) {
        return alguma.entityTags().contains(marca);
    }

    /** A folga e de altura: 0 para o bloco, 3 para as pecas flutuando em cima. */
    private boolean aqui(Level mundo, BlockPos onde, int folga) {
        Ficha.Lugar meu = lugar.get();
        return meu != null && meu.em(mundo) && meu.x() == onde.getX() && meu.z() == onde.getZ()
                && Math.abs(onde.getY() - meu.y()) <= folga;
    }

    boolean perto(ServerPlayer jogador) {
        Ficha.Lugar meu = lugar.get();
        return meu != null && meu.em(jogador.level())
                && jogador.distanceToSqr(Vec3.atCenterOf(meu.bloco())) <= PERTO * PERTO;
    }

    void marcar(ServerPlayer jogador) {
        tirar(jogador.level().getServer());
        guardar.accept(Ficha.Lugar.de(jogador));
        Ficha.gravar();
    }

    /** O mesmo, com um bloco no lugar. Quem marcou sai de cima. */
    void marcar(ServerPlayer jogador, BlockState virado) {
        marcar(jogador);
        BlockPos onde = lugar.get().bloco();
        jogador.level().setBlockAndUpdate(onde, virado);
        jogador.teleportTo(jogador.getX(), onde.getY() + 1, jogador.getZ());
    }

    void tirar(MinecraftServer servidor) {
        ServerLevel mundo = mundo(servidor);
        Ficha.Lugar antigo = lugar.get();
        guardar.accept(null);
        Ficha.gravar();
        if (mundo == null) return;
        BlockPos onde = antigo.bloco();
        if (mundo.getBlockState(onde).is(bloco)) mundo.setBlockAndUpdate(onde, Blocks.AIR.defaultBlockState());
        pecas(mundo, onde).forEach(Entity::discard);
    }

    /** Devolve as pecas do lugar, ou nenhuma se ele esta fechado ou se acabou de ser refeito. */
    List<Entity> segundo(MinecraftServer servidor) {
        ServerLevel mundo = mundo(servidor);
        if (mundo == null) return List.of();
        BlockPos onde = lugar.get().bloco();
        if (!mundo.isPositionEntityTicking(onde) || !mundo.areEntitiesLoaded(ChunkPos.pack(onde))) return List.of();
        List<Entity> pecas = pecas(mundo, onde);
        if (pecas.size() == quantasPecas) return pecas;
        pecas.forEach(Entity::discard);
        montar.accept(mundo, onde);
        return List.of();
    }

    /** Pecas do proprio jogo: ninguem precisa instalar nada para ver. */
    void criar(ServerLevel mundo, BlockPos onde, double altura, String peca, String dados) {
        MinecraftServer servidor = mundo.getServer();
        String comando = String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {Tags:[\"%s\"],%s}",
                peca, onde.getX() + 0.5, onde.getY() + altura, onde.getZ() + 0.5, marca, dados);
        servidor.getCommands().performPrefixedCommand(
                servidor.createCommandSourceStack().withLevel(mundo).withSuppressedOutput(), comando);
    }

    private ServerLevel mundo(MinecraftServer servidor) {
        Ficha.Lugar meu = lugar.get();
        if (meu == null) return null;
        for (ServerLevel mundo : servidor.getAllLevels()) {
            if (meu.em(mundo)) return mundo;
        }
        return null;
    }

    private List<Entity> pecas(ServerLevel mundo, BlockPos onde) {
        return List.copyOf(mundo.getEntities((Entity) null, new AABB(onde).inflate(3), this::ehPeca));
    }
}
