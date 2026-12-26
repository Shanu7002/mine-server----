package minhaserver.titulos;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.entity.event.v1.ServerEntityCombatEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.food.FoodData;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;

/** O que cada runa faz para quem carrega, e os poderes que nao cabem no proprio item. */
final class Poderes {
    static final Set<EntityType<?>> CHEFES = Set.of(EntityTypes.WITHER, EntityTypes.ENDER_DRAGON, EntityTypes.WARDEN, EntityTypes.ELDER_GUARDIAN);
    private static final int[] CURA = {10, 5, 4, 3, 2};      // Imortal: segundos para recuperar meio coracao
    private static final int[] TOTEM = {0, 0, 24, 12, 6};    // Imortal: horas entre um totem e outro

    private static final class Vida {
        float antes;
        long dano;
        int xp = -1;
        double comidas = -1;
        float fome = -1;
        LivingEntity montaria;
    }

    private static final Map<UUID, Vida> VIDAS = new HashMap<>();

    static void ligar() {
        // Pela saida do mundo, e nao pela morte: o dragao morre de um jeito diferente dos outros.
        ServerEntityEvents.ENTITY_UNLOAD.register((e, mundo) -> {
            if (e.getRemovalReason() != Entity.RemovalReason.KILLED || !CHEFES.contains(e.getType())) return;
            for (UUID quem : Dano.merecem(e)) Ficha.de(quem).chefes++;
            Ficha.mudou();
        });
        ServerEntityCombatEvents.AFTER_KILLED_OTHER_ENTITY.register((mundo, quem, morto, golpe) -> {
            if (quem instanceof ServerPlayer j && Itens.nivel(j.getMainHandItem(), Caminho.EXTERMINATOR) >= 5) j.heal(2);
            if (quem instanceof ServerPlayer j && golpe.getDirectEntity() instanceof AbstractArrow && morto.getType().getCategory() == MobCategory.MONSTER) {
                Ficha.de(j.getUUID()).flechadas++;
                Ficha.mudou();
            }
        });
        ServerPlayerEvents.LEAVE.register(Poderes::sair);
        ServerPlayerEvents.ALLOW_DEATH.register((j, golpe, dano) -> golpe.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || !salvar(j));
        // O RightClickHarvest tambem passa por aqui, uma vez por planta.
        PlayerBlockBreakEvents.AFTER.register((mundo, quem, pos, estado, bloco) -> {
            if (quem instanceof ServerPlayer j && madura(estado)) colheu(j, 1);
        });
        // Antes dos outros mods, para a enxada colher a area no lugar do RightClickHarvest.
        Identifier cedo = Identifier.fromNamespaceAndPath("titulos", "cedo");
        UseBlockCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(cedo, (quem, mundo, mao, alvo) -> {
            if (!(quem instanceof ServerPlayer j) || !(mundo instanceof ServerLevel m) || mao != InteractionHand.MAIN_HAND || j.isSpectator()) return InteractionResult.PASS;
            BlockState estado = m.getBlockState(alvo.getBlockPos());
            if (!madura(estado)) return InteractionResult.PASS;
            int nivel = Itens.nivel(j.getMainHandItem(), Caminho.FARMER);
            if (nivel == 0) return InteractionResult.PASS;
            colherArea(j, m, alvo.getBlockPos(), nivel >= 4 ? 3 : nivel >= 3 ? 2 : 1);
            return InteractionResult.SUCCESS_SERVER;
        });
    }

    static void tique(MinecraftServer s) {
        if (s.getTickCount() % 20 != 0) return;
        for (ServerPlayer j : s.getPlayerList().getPlayers()) {
            int[] tem = Itens.runas(j);
            passivo(j, Attributes.MAX_HEALTH, "hearts", tem[Caminho.BOSS_HUNTER.ordinal()] * 2, AttributeModifier.Operation.ADD_VALUE);
            if (j.getHealth() > j.getMaxHealth()) j.setHealth(j.getMaxHealth());
            passivo(j, Attributes.BLOCK_INTERACTION_RANGE, "reach", tem[Caminho.BUILDER.ordinal()], AttributeModifier.Operation.ADD_VALUE);
            passivo(j, Attributes.ATTACK_DAMAGE, "challenger", tem[Caminho.CHALLENGER.ordinal()] * 0.1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            explorar(j, tem[Caminho.EXPLORER.ordinal()]);
            montar(j, tem[Caminho.RIDER.ordinal()]);
            aprender(j, tem[Caminho.ENCHANTER.ordinal()]);
            comer(j, tem[Caminho.GOURMET.ordinal()]);
            curar(j, tem[Caminho.IMMORTAL.ordinal()]);
            if (Itens.nivel(j.getMainHandItem(), Caminho.FARMER) >= 5) crescer(j);
        }
    }

    // ---- Cacador de Chefes e Imortal

    private static void passivo(LivingEntity quem, Holder<Attribute> qual, String nome, double quanto, AttributeModifier.Operation conta) {
        AttributeInstance a = quem.getAttribute(qual);
        if (a == null) return;
        Identifier id = Identifier.fromNamespaceAndPath("titulos", nome);
        AttributeModifier m = a.getModifier(id);
        if ((m == null ? 0 : m.amount()) == quanto) return;
        if (quanto == 0) a.removeModifier(id);
        else a.addOrReplacePermanentModifier(new AttributeModifier(id, quanto, conta));
    }

    /** Renovado a cada segundo e sem particulas. Acaba sozinho pouco depois de ficar sem a runa. */
    private static void efeito(ServerPlayer j, Holder<MobEffect> qual, int forca) {
        j.addEffect(new MobEffectInstance(qual, 260, forca, true, false, true));
    }

    private static void curar(ServerPlayer j, int nivel) {
        Vida v = VIDAS.computeIfAbsent(j.getUUID(), x -> new Vida());
        int segundo = j.level().getServer().getTickCount() / 20;
        if (j.getHealth() < v.antes) v.dano = segundo;
        if (nivel > 0 && j.isAlive() && j.getHealth() < j.getMaxHealth() && segundo - v.dano >= 8 && segundo % CURA[nivel - 1] == 0) j.heal(1);
        v.antes = j.getHealth();
    }

    private static boolean salvar(ServerPlayer j) {
        Ficha f = Ficha.de(j.getUUID());
        // Descansam a pessoa e a runa: passar a runa adiante nao salva outro na mesma hora, nem juntar varias.
        long agora = System.currentTimeMillis();
        if (agora < f.salvou) return false;
        int horas = Itens.gastarImortal(j, TOTEM);
        if (horas == 0) return false;
        f.salvou = agora + horas * 3_600_000L;
        Ficha.mudou();
        Ficha.gravar();
        // O mesmo que o totem do jogo faz.
        j.setHealth(1);
        j.removeAllEffects();
        j.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
        j.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
        j.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
        j.level().broadcastEntityEvent(j, (byte) 35);
        j.sendSystemMessage(Component.translatable("titulos.salvo", "" + horas).withStyle(ChatFormatting.GOLD));
        return true;
    }

    // ---- Explorador, Cavaleiro, Encantador e Gourmet

    private static void explorar(ServerPlayer j, int nivel) {
        Ficha f = Ficha.de(j.getUUID());
        int segundo = j.level().getServer().getTickCount() / 20;
        if (segundo % 5 == 0) {
            var nomes = j.registryAccess().lookupOrThrow(Registries.STRUCTURE);
            j.level().structureManager().getAllStructuresAt(j.blockPosition()).forEach((estrutura, onde) -> {
                for (long pedaco : onde) if (f.estruturas.add(nomes.getKey(estrutura) + "@" + pedaco)) Ficha.mudou();
            });
        }
        Vida v = VIDAS.computeIfAbsent(j.getUUID(), x -> new Vida());
        if (nivel == 0) {
            v.fome = -1;
            return;
        }
        if (nivel >= 3) efeito(j, MobEffects.NIGHT_VISION, 0);
        // A fome cai 10% mais devagar por nivel: devolve essa parte do que gastou no ultimo segundo.
        FoodData fome = j.getFoodData();
        float agora = fome.getFoodLevel() + fome.getSaturationLevel(), gastou = v.fome - agora;
        if (v.fome >= 0 && gastou > 0) fome.setSaturation(Math.min(fome.getFoodLevel(), fome.getSaturationLevel() + gastou * nivel * 0.1f));
        v.fome = fome.getFoodLevel() + fome.getSaturationLevel();
    }

    private static void montar(ServerPlayer j, int nivel) {
        Vida v = VIDAS.computeIfAbsent(j.getUUID(), x -> new Vida());
        LivingEntity agora = nivel > 0 && j.getVehicle() instanceof LivingEntity m && m.getControllingPassenger() == j ? m : null;
        if (v.montaria != null && v.montaria != agora) {
            passivo(v.montaria, Attributes.MOVEMENT_SPEED, "rider", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            passivo(v.montaria, Attributes.FLYING_SPEED, "rider", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            passivo(v.montaria, Attributes.JUMP_STRENGTH, "rider", 0, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        }
        v.montaria = agora;
        if (agora == null) return;
        passivo(agora, Attributes.MOVEMENT_SPEED, "rider", nivel * 0.12, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        passivo(agora, Attributes.FLYING_SPEED, "rider", nivel * 0.12, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        passivo(agora, Attributes.JUMP_STRENGTH, "rider", nivel * 0.06, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private static void aprender(ServerPlayer j, int nivel) {
        Vida v = VIDAS.computeIfAbsent(j.getUUID(), x -> new Vida());
        int ganhou = j.totalExperience - v.xp;
        if (v.xp >= 0 && nivel > 0 && ganhou > 0) j.giveExperiencePoints(Math.max(1, ganhou * nivel / 5));
        v.xp = j.totalExperience;
    }

    private static void comer(ServerPlayer j, int nivel) {
        Vida v = VIDAS.computeIfAbsent(j.getUUID(), x -> new Vida());
        if (nivel == 0) {
            v.comidas = -1;
            return;
        }
        double comidas = Caminho.comidas(j.getStats());
        if (v.comidas >= 0 && comidas > v.comidas) j.heal(nivel * 2);
        v.comidas = comidas;
    }

    static void sair(ServerPlayer j) {
        Bolsa.sair(j);
        montar(j, 0);
        VIDAS.remove(j.getUUID());
    }

    // ---- Fazendeiro

    private static boolean madura(BlockState e) {
        return e.getBlock() instanceof CropBlock p ? p.isMaxAge(e)
                : e.getBlock() instanceof NetherWartBlock && e.getValue(NetherWartBlock.AGE) == NetherWartBlock.MAX_AGE;
    }

    private static void colheu(ServerPlayer j, int quantas) {
        Ficha.de(j.getUUID()).colheitas += quantas;
        Ficha.mudou();
    }

    /** Colhe e replanta tudo que estiver maduro em volta. A muda replantada sai do que caiu. */
    private static void colherArea(ServerPlayer j, ServerLevel m, BlockPos meio, int raio) {
        int quantas = 0;
        for (BlockPos p : BlockPos.betweenClosed(meio.offset(-raio, 0, -raio), meio.offset(raio, 0, raio))) {
            BlockState e = m.getBlockState(p);
            if (!madura(e) || !m.mayInteract(j, p)) continue;
            Item muda = e.getBlock() instanceof CropBlock ? e.getCloneItemStack(m, p, false).getItem() : Items.NETHER_WART;
            boolean replantou = false;
            for (ItemStack cai : Block.getDrops(e, m, p, null, j, j.getMainHandItem())) {
                if (!replantou && cai.is(muda)) {
                    cai.shrink(1);
                    replantou = true;
                }
                if (!cai.isEmpty()) Block.popResource(m, p, cai);
            }
            BlockState nova = e.getBlock() instanceof CropBlock planta ? planta.getStateForAge(0) : e.setValue(NetherWartBlock.AGE, 0);
            m.setBlockAndUpdate(p.immutable(), nova);
            quantas++;
        }
        m.playSound(null, meio, SoundEvents.CROP_BREAK, SoundSource.BLOCKS, 1, 1);
        colheu(j, quantas);
    }

    /** Com a enxada V na mao, as plantas em volta crescem mais rapido. */
    private static void crescer(ServerPlayer j) {
        ServerLevel m = j.level();
        for (BlockPos p : BlockPos.betweenClosed(j.blockPosition().offset(-5, -1, -5), j.blockPosition().offset(5, 1, 5))) {
            BlockState e = m.getBlockState(p);
            if ((e.getBlock() instanceof CropBlock || e.getBlock() instanceof NetherWartBlock) && m.getRandom().nextInt(10) == 0) {
                e.randomTick(m, p.immutable(), m.getRandom());
            }
        }
    }
}
