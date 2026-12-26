package minhaserver.titulos;

import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;

/** O item de cada chefe de evento, em 5 niveis. So sai matando aquele chefe naquele nivel. Vale para quem estiver usando. */
final class Reliquia {
    private static final String MARCA = "titulos_chefe";
    private static final int[] RAIO = {3, 5, 7, 10, 14};              // Arco: dano a mais por flecha
    private static final int[] PULO = {5, 6, 8, 10, 12};              // Adaga: blocos
    private static final int[] PULO_ESPERA = {12, 10, 8, 6, 4};       // e segundos entre um e outro
    private static final int[] EXECUTA = {10, 14, 18, 22, 25};        // Foice: % da vida
    private static final int[] GRITO = {8, 10, 12, 14, 16};           // Machado: segundos de forca
    private static final int GRITO_ESPERA = 45, GRITO_LONGE = 12;
    private static boolean batendo;       // o raio e a foice tambem causam dano: nao podem se chamar de novo

    static ItemStack fazer(Invasor.Tipo t, int n, HolderLookup.Provider jogo) {
        ItemStack i = new ItemStack(base(t, n));
        i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        String chave = "titulos.reliquia." + t.name().toLowerCase(Locale.ROOT);
        MutableComponent efeito = switch (t) {
            case ROTTEN_KING -> {
                Caminho.atributo(i, "crown", Attributes.ARMOR, n >= 3 ? 1 : 0.5, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                Caminho.atributo(i, "crown_toughness", Attributes.ARMOR_TOUGHNESS, n * 0.6, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                Caminho.encantar(i, jogo, Enchantments.PROTECTION, Math.min(4, n));
                yield Component.translatable(chave + ".efeito." + n);
            }
            case STORM_ARCHER -> {
                Caminho.encantar(i, jogo, Enchantments.POWER, n);
                yield Component.translatable(chave + ".efeito", "" + RAIO[n - 1]);
            }
            case PHANTOM_SPIDER -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n);
                espera(i, "dagger", PULO_ESPERA[n - 1]);
                yield Component.translatable(chave + ".efeito", "" + PULO[n - 1], "" + PULO_ESPERA[n - 1]);
            }
            case EXECUTIONER -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n);
                i.set(DataComponents.ITEM_MODEL, (n < 3 ? Items.IRON_HOE : n < 5 ? Items.DIAMOND_HOE : Items.NETHERITE_HOE).components().get(DataComponents.ITEM_MODEL));
                yield Component.translatable(chave + ".efeito", "" + EXECUTA[n - 1]);
            }
            case WARLORD -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n);
                espera(i, "war_axe", GRITO_ESPERA);
                yield Component.translatable(chave + ".efeito." + (n < 3 ? 1 : n < 5 ? 2 : 3), "" + GRITO[n - 1], "" + GRITO_LONGE);
            }
        };
        i.set(DataComponents.CUSTOM_NAME, Component.literal("✦ ").append(Component.translatable(chave)).append(" " + Caminho.romano(n) + " ✦")
                .withStyle(e -> e.withColor(ChatFormatting.RED).withItalic(false)));
        i.set(DataComponents.LORE, new ItemLore(List.of(Tela.pinta(efeito, ChatFormatting.WHITE), Tela.texto("titulos.reliquia_de", ChatFormatting.GRAY, t.nome(), "" + n))));
        CompoundTag c = new CompoundTag(), dentro = new CompoundTag();
        dentro.putString("chefe", t.name());
        dentro.putInt("nivel", n);
        c.put(MARCA, dentro);
        i.set(DataComponents.CUSTOM_DATA, CustomData.of(c));
        return i;
    }

    private static Item base(Invasor.Tipo t, int n) {
        return switch (t) {
            case ROTTEN_KING -> Items.GOLDEN_HELMET;
            case STORM_ARCHER -> Items.BOW;
            case PHANTOM_SPIDER, EXECUTIONER -> n < 3 ? Items.IRON_SWORD : n < 5 ? Items.DIAMOND_SWORD : Items.NETHERITE_SWORD;
            case WARLORD -> n < 3 ? Items.IRON_AXE : n < 5 ? Items.DIAMOND_AXE : Items.NETHERITE_AXE;
        };
    }

    /** Grupo proprio: a espera aparece neste item, e nao em toda espada ou machado. */
    private static void espera(ItemStack i, String grupo, int segundos) {
        i.set(DataComponents.USE_COOLDOWN, new UseCooldown(segundos, Optional.of(Identifier.fromNamespaceAndPath("titulos", grupo))));
    }

    static int nivel(ItemStack i, Invasor.Tipo t) {
        CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
        CompoundTag c = d == null ? null : d.copyTag().getCompound(MARCA).orElse(null);
        return c != null && t.name().equals(c.getStringOr("chefe", "")) ? Math.clamp(c.getIntOr("nivel", 0), 0, 5) : 0;
    }

    // ---- efeitos

    static void ligar() {
        // Um mob ignorado ainda acertaria o primeiro golpe, no mesmo instante em que ve a pessoa.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, golpe, dano) -> !(e instanceof ServerPlayer j && golpe.getEntity() instanceof Mob b
                && b.getLastHurtByMob() != j && ignora(b, nivel(j.getItemBySlot(EquipmentSlot.HEAD), Invasor.Tipo.ROTTEN_KING))));
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, golpe, bruto, tirou, bloqueou) -> {
            if (batendo || bloqueou || e instanceof Player || !(golpe.getEntity() instanceof ServerPlayer j) || !(e.level() instanceof ServerLevel m)) return;
            batendo = true;
            try {
                if (golpe.getDirectEntity() instanceof AbstractArrow a) {
                    int n = a.getWeaponItem() == null ? 0 : nivel(a.getWeaponItem(), Invasor.Tipo.STORM_ARCHER);
                    if (n > 0) relampago(m, j, a, e, RAIO[n - 1]);
                } else if (golpe.getDirectEntity() == j && e.isAlive() && !Poderes.CHEFES.contains(e.getType()) && !Invasor.ehEle(e)) {
                    int n = nivel(j.getMainHandItem(), Invasor.Tipo.EXECUTIONER);
                    if (n > 0 && e.getHealth() <= e.getMaxHealth() * EXECUTA[n - 1] / 100) {
                        m.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
                        e.setInvulnerableTime(0);
                        e.hurtServer(m, m.damageSources().playerAttack(j), 10_000);
                    }
                }
            } finally {
                batendo = false;
            }
        });
        UseItemCallback.EVENT.register((quem, mundo, mao) -> {
            if (!(quem instanceof ServerPlayer j) || j.isSpectator()) return InteractionResult.PASS;
            ItemStack i = j.getItemInHand(mao);
            int adaga = nivel(i, Invasor.Tipo.PHANTOM_SPIDER), machado = nivel(i, Invasor.Tipo.WARLORD);
            if (adaga + machado == 0) return InteractionResult.PASS;
            if (j.getCooldowns().isOnCooldown(i) || adaga > 0 && !pular(j, PULO[adaga - 1])) return InteractionResult.FAIL;
            if (machado > 0) gritar(j, machado);
            j.getCooldowns().addCooldown(i, 20 * (adaga > 0 ? PULO_ESPERA[adaga - 1] : GRITO_ESPERA));
            return InteractionResult.SUCCESS_SERVER;
        });
    }

    /** O raio e so visual: nao bota fogo nem machuca quem estiver perto. */
    private static void relampago(ServerLevel m, ServerPlayer j, AbstractArrow a, LivingEntity e, int dano) {
        LightningBolt l = EntityTypes.LIGHTNING_BOLT.create(m, EntitySpawnReason.TRIGGERED);
        if (l != null) {
            l.setVisualOnly(true);
            l.snapTo(e.position());
            m.addFreshEntity(l);
        }
        if (!e.isAlive()) return;
        e.setInvulnerableTime(0);      // senao o jogo ignora, por vir logo depois da flecha
        e.hurtServer(m, m.damageSources().arrow(a, j), dano);
    }

    /** Vai para a frente ate onde couber em linha reta, sem atravessar parede. */
    private static boolean pular(ServerPlayer j, int longe) {
        ServerLevel m = j.level();
        Vec3 olha = j.getLookAngle(), antes = j.position(), ate = null;
        for (double d = 0.5; d <= longe; d += 0.5) {
            Vec3 p = antes.add(olha.scale(d));
            if (!m.hasChunk((int) Math.floor(p.x) >> 4, (int) Math.floor(p.z) >> 4)) break;
            var caixa = j.getBoundingBox().move(p.subtract(antes));
            if (!m.noCollision(j, caixa)) {
                // No chao, olhando um pouco para baixo, segue rente a ele.
                p = new Vec3(p.x, antes.y, p.z);
                if (olha.y > 0 || !m.noCollision(j, j.getBoundingBox().move(p.subtract(antes)))) break;
            }
            ate = p;
        }
        if (ate == null || ate.distanceToSqr(antes) < 1) return false;
        m.sendParticles(ParticleTypes.PORTAL, antes.x, antes.y + 1, antes.z, 40, 0.4, 0.8, 0.4, 0.3);
        j.stopRiding();
        j.teleportTo(ate.x, ate.y, ate.z);
        j.resetFallDistance();
        m.sendParticles(ParticleTypes.PORTAL, ate.x, ate.y + 1, ate.z, 40, 0.4, 0.8, 0.4, 0.3);
        m.playSound(null, ate.x, ate.y, ate.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 1.2f);
        return true;
    }

    private static void gritar(ServerPlayer j, int n) {
        for (ServerPlayer o : j.level().players()) {
            if (!o.isAlive() || o.isSpectator() || o.distanceTo(j) > GRITO_LONGE) continue;
            o.addEffect(new MobEffectInstance(MobEffects.STRENGTH, 20 * GRITO[n - 1], n >= 5 ? 1 : 0));
            if (n >= 3) o.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 20 * GRITO[n - 1], 0));
        }
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1, 0.9f);
    }

    static void tique(MinecraftServer s) {
        if (s.getTickCount() % 20 == 0) Recompensas.segundo(s);
        for (ServerPlayer j : s.getPlayerList().getPlayers()) {
            int n = nivel(j.getItemBySlot(EquipmentSlot.HEAD), Invasor.Tipo.ROTTEN_KING);
            if (n == 0) continue;
            for (Mob b : j.level().getEntitiesOfClass(Mob.class, j.getBoundingBox().inflate(40), b -> b.getTarget() == j && ignora(b, n) && b.getLastHurtByMob() != j)) b.setTarget(null);
        }
    }

    private static boolean ignora(Mob b, int n) {
        if (n == 0 || Invasor.ehEle(b) || b.entityTags().contains(Invasor.LACAIO)) return false;
        return b.is(EntityTypeTags.ZOMBIES) || n >= 2 && b.is(EntityTypeTags.SKELETONS) || n >= 3 && b.getType() == EntityTypes.PHANTOM
                || n >= 4 && (b.getType() == EntityTypes.SPIDER || b.getType() == EntityTypes.CAVE_SPIDER) || n >= 5 && b.getType() == EntityTypes.CREEPER;
    }
}
