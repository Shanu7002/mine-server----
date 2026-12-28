package minhaserver.titulos;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/**
 * O ponto do lobby onde se pega recompensa: uma magnetita com uma estrela girando em cima,
 * o nome flutuando e particulas de encantamento. /tasks altar set poe onde o op estiver.
 */
final class Altar {
    private static final Ponto PONTO = new Ponto("titulos_altar", Ficha::altar, Ficha::altar, Blocks.LODESTONE,
            3, Altar::montar);

    static void ligar() {
        PONTO.ligar(Altar::tocar);
    }

    private static void tocar(ServerPlayer j) {
        if (!PONTO.perto(j)) return;
        Titulos.conferir(j);
        TelaTarefas.abrir(j, true);
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 0.6f, 1.2f);
    }

    static boolean perto(ServerPlayer j) {
        return PONTO.perto(j);
    }

    static int marcar(ServerPlayer j) {
        PONTO.marcar(j, Blocks.LODESTONE.defaultBlockState());
        j.sendSystemMessage(Component.translatable("titulos.altar_posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    static int desmarcar(CommandSourceStack c) {
        if (Ficha.altar() == null) {
            c.sendFailure(Component.translatable("titulos.sem_altar"));
            return 0;
        }
        PONTO.tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.altar_tirado"), false);
        return 1;
    }

    static void segundo(MinecraftServer s) {
        List<Entity> pecas = PONTO.segundo(s);
        if (pecas.isEmpty()) return;
        for (Entity peca : pecas) {
            if (peca.getType() == EntityTypes.ITEM_DISPLAY) peca.setYRot(peca.getYRot() + 60);
        }
        ServerLevel mundo = (ServerLevel) pecas.getFirst().level();
        Vec3 meio = Vec3.atCenterOf(Ficha.altar().bloco());
        mundo.sendParticles(ParticleTypes.ENCHANT, meio.x, meio.y + 1.7, meio.z, 12, 0.6, 0.4, 0.6, 0.4);
    }

    private static void montar(ServerLevel m, BlockPos p) {
        PONTO.criar(m, p, 1.75, "item_display", "item:{id:\"minecraft:nether_star\"},teleport_duration:20,brightness:{sky:15,block:15},"
                + "transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[0.9f,0.9f,0.9f]}");
        PONTO.criar(m, p, 2.4, "text_display", "billboard:\"center\",text:[{translate:\"titulos.tarefas\",color:\"gold\",bold:true},\"\\n\",{translate:\"titulos.altar_dica\",color:\"gray\"}]");
        PONTO.criar(m, p, -0.05, "interaction", "width:1.15f,height:2.3f,response:true");
    }
}
