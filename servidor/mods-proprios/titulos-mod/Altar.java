package minhaserver.titulos;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * O ponto do lobby onde se pega recompensa: uma magnetita com uma estrela girando em cima,
 * o nome flutuando e particulas de encantamento. /tasks altar set poe onde o op estiver.
 */
final class Altar {
    private static final String MARCA = "titulos_altar";
    private static final double PERTO = 8;

    static void ligar() {
        // Antes da protecao do lobby, para o clique funcionar com tudo bloqueado em volta.
        Identifier cedo = Identifier.fromNamespaceAndPath("titulos", "cedo");
        UseBlockCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(cedo, (quem, mundo, mao, alvo) ->
                quem instanceof ServerPlayer j && aqui(j.level(), alvo.getBlockPos(), 0) ? tocar(j, mao) : InteractionResult.PASS);
        UseEntityCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(cedo, (quem, mundo, mao, alvo, onde) ->
                quem instanceof ServerPlayer j && alvo.entityTags().contains(MARCA) ? tocar(j, mao) : InteractionResult.PASS);
        // Sobra de um altar que mudou de lugar com aquele pedaco do mapa fechado.
        ServerEntityEvents.ENTITY_LOAD.register((e, mundo) -> {
            if (e.entityTags().contains(MARCA) && !aqui(mundo, e.blockPosition(), 3)) mundo.getServer().execute(e::discard);
        });
    }

    private static InteractionResult tocar(ServerPlayer j, InteractionHand mao) {
        if (mao == InteractionHand.MAIN_HAND && !j.isSpectator() && perto(j)) {
            Titulos.conferir(j);
            TelaTarefas.abrir(j, true);
            j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
        }
        return InteractionResult.SUCCESS_SERVER;
    }

    /** Se o ponto esta no altar, com uma folga: 0 para o bloco, 3 para as pecas flutuando em cima. */
    private static boolean aqui(ServerLevel mundo, BlockPos p, int folga) {
        Ficha.Lugar l = Ficha.altar();
        return l != null && l.mundo().equals(mundo.dimension().identifier().toString())
                && l.x() == p.getX() && l.z() == p.getZ() && Math.abs(p.getY() - l.y()) <= folga;
    }

    static boolean perto(ServerPlayer j) {
        Ficha.Lugar l = Ficha.altar();
        return l != null && l.mundo().equals(j.level().dimension().identifier().toString())
                && j.distanceToSqr(l.x() + 0.5, l.y() + 0.5, l.z() + 0.5) <= PERTO * PERTO;
    }

    static int marcar(ServerPlayer j) {
        BlockPos p = j.blockPosition();
        tirar(j.level().getServer());
        Ficha.altar(new Ficha.Lugar(j.level().dimension().identifier().toString(), p.getX(), p.getY(), p.getZ()));
        Ficha.gravar();
        j.level().setBlockAndUpdate(p, Blocks.LODESTONE.defaultBlockState());
        j.teleportTo(j.getX(), p.getY() + 1, j.getZ());
        j.sendSystemMessage(Component.translatable("titulos.altar_posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    static int desmarcar(CommandSourceStack c) {
        if (Ficha.altar() == null) {
            c.sendFailure(Component.translatable("titulos.sem_altar"));
            return 0;
        }
        tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.altar_tirado"), false);
        return 1;
    }

    private static ServerLevel mundo(MinecraftServer s) {
        Ficha.Lugar l = Ficha.altar();
        if (l != null) for (ServerLevel m : s.getAllLevels()) if (m.dimension().identifier().toString().equals(l.mundo())) return m;
        return null;
    }

    private static void tirar(MinecraftServer s) {
        ServerLevel m = mundo(s);
        Ficha.Lugar l = Ficha.altar();
        Ficha.altar(null);
        Ficha.gravar();
        if (m == null) return;
        BlockPos p = new BlockPos(l.x(), l.y(), l.z());
        if (m.getBlockState(p).is(Blocks.LODESTONE)) m.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        pecas(m, p).forEach(Entity::discard);
    }

    private static List<Entity> pecas(ServerLevel m, BlockPos p) {
        return new ArrayList<>(m.getEntities((Entity) null, new AABB(p).inflate(3), e -> e.entityTags().contains(MARCA)));
    }

    static void segundo(MinecraftServer s) {
        ServerLevel m = mundo(s);
        if (m == null) return;
        Ficha.Lugar l = Ficha.altar();
        BlockPos p = new BlockPos(l.x(), l.y(), l.z());
        if (!m.isPositionEntityTicking(p) || !m.areEntitiesLoaded(ChunkPos.pack(p))) return;
        List<Entity> pecas = pecas(m, p);
        if (pecas.size() != 3) {
            pecas.forEach(Entity::discard);
            montar(m, p);
            return;
        }
        for (Entity e : pecas) if (e.getType() == EntityTypes.ITEM_DISPLAY) e.setYRot(e.getYRot() + 60);
        m.sendParticles(ParticleTypes.ENCHANT, p.getX() + 0.5, p.getY() + 2.2, p.getZ() + 0.5, 12, 0.6, 0.4, 0.6, 0.4);
    }

    /** Pecas do proprio jogo: ninguem precisa instalar nada para ver. */
    private static void montar(ServerLevel m, BlockPos p) {
        criar(m, p, 1.75, "item_display", "item:{id:\"minecraft:nether_star\"},teleport_duration:20,brightness:{sky:15,block:15},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.9f,0.9f,0.9f]}");
        criar(m, p, 2.4, "text_display", "billboard:\"center\",text:[{translate:\"titulos.tarefas\",color:\"gold\",bold:true},\"\\n\",{translate:\"titulos.altar_dica\",color:\"gray\"}]");
        criar(m, p, -0.05, "interaction", "width:1.15f,height:2.3f,response:true");
    }

    private static void criar(ServerLevel m, BlockPos p, double altura, String peca, String dados) {
        MinecraftServer s = m.getServer();
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(m).withSuppressedOutput(),
                String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {Tags:[\"%s\"],%s}", peca, p.getX() + 0.5, p.getY() + altura, p.getZ() + 0.5, MARCA, dados));
    }
}
