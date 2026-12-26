package minhaserver.titulos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

/** Quanto cada jogador tirou de cada chefe. Vale para quem tirou pelo menos 5% da vida, nao so para o ultimo golpe. */
final class Dano {
    private static final double MINIMO = 0.05;
    private static final Map<UUID, Map<UUID, Double>> CONTA = new HashMap<>();

    static void ligar() {
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, golpe, bruto, tirou, bloqueou) -> somar(e, golpe, tirou));
        // O golpe que mata nao passa pelo de cima. Conta no maximo a vida que ainda faltava.
        ServerLivingEntityEvents.ALLOW_DEATH.register((e, golpe, dano) -> {
            double ja = CONTA.getOrDefault(e.getUUID(), Map.of()).values().stream().mapToDouble(d -> d).sum();
            somar(e, golpe, Math.min(dano, Math.max(0, e.getMaxHealth() - ja)));
            return true;
        });
    }

    private static void somar(LivingEntity e, DamageSource golpe, double quanto) {
        if (!Poderes.CHEFES.contains(e.getType()) && !Invasor.ehEle(e)) return;
        if (golpe.getEntity() instanceof ServerPlayer j) CONTA.computeIfAbsent(e.getUUID(), x -> new HashMap<>()).merge(j.getUUID(), quanto, Double::sum);
    }

    /** Quem merece a vitoria. So pode ser perguntado uma vez por chefe. */
    static List<UUID> merecem(Entity e) {
        Map<UUID, Double> conta = CONTA.remove(e.getUUID());
        List<UUID> quem = new ArrayList<>();
        if (conta != null && e instanceof LivingEntity v) conta.forEach((id, d) -> {
            if (d >= v.getMaxHealth() * MINIMO) quem.add(id);
        });
        return quem;
    }
}
