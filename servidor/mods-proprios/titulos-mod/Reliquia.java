package minhaserver.titulos;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.loot.v3.LootTableEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.UseCooldown;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

/** O item de cada chefe de evento, em 5 niveis. So sai matando aquele chefe naquele nivel. Vale para quem estiver usando. */
final class Reliquia {
    private static final String MARCA = "titulos_chefe";
    private static final int[] RAIO = {3, 5, 7, 10, 14}, RAIO_AREA = {0, 0, 3, 4, 5};      // Arco: dano a mais, e blocos em volta
    private static final int[] PULO = {5, 6, 8, 10, 12}, PULO_ESPERA = {12, 10, 8, 6, 4};  // Adaga: blocos, e segundos entre um e outro
    private static final int[] TRAICAO = {0, 0, 6, 9, 12};            // Adaga: dano a mais no primeiro golpe depois do pulo
    private static final int[] VIAGEM = {8, 11, 14, 17, 20};           // Varinha: blocos
    private static final int VIAGEM_FOME = 6;                         // com esta fome ou menos, nao funciona
    private static final int[] EXECUTA = {10, 14, 18, 22, 25};        // Foice: % da vida
    private static final int[] GRITO = {8, 10, 12, 14, 16};           // Machado: segundos de forca
    private static final int GRITO_ESPERA = 45, GRITO_LONGE = 12;
    private static final int[] REBATE = {2, 3, 4, 6, 8};              // Escudo: dano em quem bateu nele
    private static final int[] CURA = {4, 6, 8, 10, 12}, CURA_ESPERA = {60, 55, 50, 45, 40};      // Cajado: meios coracoes, e segundos
    private static final int[] FURIA = {4, 5, 6, 8, 10};              // Couro: segundos
    private static final int FURIA_ESPERA = 60;
    private static final int[] GELO = {2, 3, 4, 5, 6};                // Lanca: segundos de lentidao
    private static final int[] BOMBA = {3, 5, 7, 9, 12};              // Besta: dano da explosao
    private static final double[] BOMBA_RAIO = {2, 2.5, 3, 3.5, 4};
    private static final int[] ESQUIVA = {6, 8, 10, 12, 15};          // Calca: % dos golpes
    private static final int[] ESCUDO_DO_SOL = {2, 2, 3, 3, 4}, SOL_ESPERA = {120, 105, 90, 75, 60};      // Amuleto: segundos
    private static final int[] FUNDE_DOBRO = {0, 0, 10, 10, 25};      // Picareta: % de vir em dobro
    private static final Map<UUID, Long> TRAIR = new HashMap<>(), FURIOSO = new HashMap<>(), PROTEGIDO = new HashMap<>(), CUROU = new HashMap<>();
    private static boolean batendo;       // o raio e a foice tambem causam dano: nao podem se chamar de novo

    static ItemStack fazer(Invasor.Tipo t, int n, HolderLookup.Provider jogo) {
        ItemStack i = new ItemStack(base(t, n));
        i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        String chave = "titulos.reliquia." + t.name().toLowerCase(Locale.ROOT);
        switch (t) {
            case ROTTEN_KING -> {
                Caminho.atributo(i, "crown", Attributes.ARMOR, n >= 3 ? 1 : 0.5, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                Caminho.atributo(i, "crown_toughness", Attributes.ARMOR_TOUGHNESS, n * 0.6, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                if (n >= 3) Caminho.atributo(i, "crown_health", Attributes.MAX_HEALTH, n * 2 - 4, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                Caminho.encantar(i, jogo, Enchantments.PROTECTION, n);
                if (n >= 2) Caminho.encantar(i, jogo, Enchantments.THORNS, n - 1);
            }
            case STORM_ARCHER -> {
                Caminho.encantar(i, jogo, Enchantments.POWER, n < 5 ? n + 1 : 7);
                if (n >= 2) Caminho.encantar(i, jogo, Enchantments.PUNCH, n >= 4 ? 2 : 1);
                if (n >= 3) Caminho.encantar(i, jogo, Enchantments.FLAME, 1);
                if (n >= 4) Caminho.encantar(i, jogo, Enchantments.MULTISHOT, 1);
                if (n >= 5) Caminho.encantar(i, jogo, Enchantments.INFINITY, 1);
            }
            case PHANTOM_SPIDER -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n + 1);
                if (n >= 2) Caminho.encantar(i, jogo, Enchantments.LOOTING, n - 1);
                espera(i, "dagger", PULO_ESPERA[n - 1]);
            }
            case EXECUTIONER -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n + 1);
                if (n >= 2) Caminho.encantar(i, jogo, Enchantments.SWEEPING_EDGE, n - 1);
                if (n >= 4) Caminho.encantar(i, jogo, Enchantments.FIRE_ASPECT, n - 3);
                i.set(DataComponents.ITEM_MODEL, (n < 3 ? Items.IRON_HOE : n < 5 ? Items.DIAMOND_HOE : Items.NETHERITE_HOE).components().get(DataComponents.ITEM_MODEL));
            }
            case WARLORD -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n + 1);
                Caminho.encantar(i, jogo, Enchantments.EFFICIENCY, n);
                if (n >= 3) Caminho.encantar(i, jogo, Enchantments.KNOCKBACK, n - 2);
                espera(i, "war_axe", GRITO_ESPERA);
            }
            case INVOKER -> {
                // Batata, como as runas, para nao servir de ingrediente nem de combustivel.
                i.remove(DataComponents.FOOD);
                i.remove(DataComponents.CONSUMABLE);
                i.set(DataComponents.MAX_STACK_SIZE, 1);
                i.set(DataComponents.ITEM_MODEL, (n < 3 ? Items.BLAZE_ROD : Items.BREEZE_ROD).components().get(DataComponents.ITEM_MODEL));
                espera(i, "wand", 1);
            }
            case EMBER_TYRANT -> {
                Caminho.encantar(i, jogo, Enchantments.EFFICIENCY, n + 1);
                if (n >= 3) Caminho.encantar(i, jogo, Enchantments.FORTUNE, n - 2);
            }
            case IRON_COLOSSUS -> { }
            case PLAGUE_WITCH -> {
                i.remove(DataComponents.FOOD);
                i.remove(DataComponents.CONSUMABLE);
                i.set(DataComponents.MAX_STACK_SIZE, 1);
                i.set(DataComponents.ITEM_MODEL, Items.BONE.components().get(DataComponents.ITEM_MODEL));
                espera(i, "staff", CURA_ESPERA[n - 1]);
            }
            case WAR_BEAR -> Caminho.encantar(i, jogo, Enchantments.PROTECTION, n);
            case FROST_LORD -> {
                Caminho.encantar(i, jogo, Enchantments.SHARPNESS, n + 1);
                if (n >= 2) Caminho.encantar(i, jogo, Enchantments.LUNGE, Math.min(3, n - 1));
            }
            case DROWNED_CAPTAIN -> {
                Caminho.encantar(i, jogo, Enchantments.LOYALTY, Math.min(3, n));
                Caminho.encantar(i, jogo, Enchantments.IMPALING, n);
            }
            case WALKING_BOMB -> {
                Caminho.encantar(i, jogo, Enchantments.QUICK_CHARGE, Math.min(4, n));
                if (n >= 5) Caminho.encantar(i, jogo, Enchantments.MULTISHOT, 1);
            }
            case MIRROR_MASTER -> Caminho.encantar(i, jogo, Enchantments.PROTECTION, n);
            case GELATIN_KING -> {
                Caminho.encantar(i, jogo, Enchantments.PROTECTION, n);
                Caminho.atributo(i, "jelly_fall", Attributes.FALL_DAMAGE_MULTIPLIER, new double[] {-0.4, -0.6, -0.8, -1, -1}[n - 1], Operation.ADD_VALUE, EquipmentSlotGroup.FEET);
                Caminho.atributo(i, "jelly_jump", Attributes.JUMP_STRENGTH, new double[] {0.08, 0.12, 0.16, 0.2, 0.26}[n - 1], Operation.ADD_VALUE, EquipmentSlotGroup.FEET);
                if (n >= 3) Caminho.atributo(i, "jelly_step", Attributes.STEP_HEIGHT, 0.4, Operation.ADD_VALUE, EquipmentSlotGroup.FEET);
                if (n >= 4) Caminho.atributo(i, "jelly_speed", Attributes.MOVEMENT_SPEED, n >= 5 ? 0.2 : 0.1, Operation.ADD_MULTIPLIED_BASE, EquipmentSlotGroup.FEET);
            }
            case SAND_PHARAOH -> {
                i.remove(DataComponents.FOOD);
                i.remove(DataComponents.CONSUMABLE);
                i.set(DataComponents.MAX_STACK_SIZE, 1);
                i.set(DataComponents.ITEM_MODEL, Items.BELL.components().get(DataComponents.ITEM_MODEL));
                espera(i, "amulet", SOL_ESPERA[n - 1]);
            }
        }
        List<Component> linhas = new ArrayList<>();
        linhas.add(Tela.texto(chave + ".efeito." + n, ChatFormatting.WHITE));
        for (int k = 3; k <= n; k++) if (t != Invasor.Tipo.STORM_ARCHER || k != 5) linhas.add(Tela.texto(chave + ".extra." + k, ChatFormatting.WHITE));
        i.set(DataComponents.CUSTOM_NAME, Component.literal("✦ ").append(Component.translatable(chave)).append(" " + Caminho.romano(n) + " ✦")
                .withStyle(e -> e.withColor(ChatFormatting.RED).withItalic(false)));
        i.set(DataComponents.LORE, new ItemLore(linhas));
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
            case INVOKER, PLAGUE_WITCH, SAND_PHARAOH -> Items.POISONOUS_POTATO;
            case EMBER_TYRANT -> n < 3 ? Items.IRON_PICKAXE : n < 5 ? Items.DIAMOND_PICKAXE : Items.NETHERITE_PICKAXE;
            case IRON_COLOSSUS -> Items.SHIELD;
            case WAR_BEAR -> n < 3 ? Items.IRON_CHESTPLATE : n < 5 ? Items.DIAMOND_CHESTPLATE : Items.NETHERITE_CHESTPLATE;
            case FROST_LORD -> n < 3 ? Items.IRON_SPEAR : n < 5 ? Items.DIAMOND_SPEAR : Items.NETHERITE_SPEAR;
            case DROWNED_CAPTAIN -> Items.TRIDENT;
            case WALKING_BOMB -> Items.CROSSBOW;
            case MIRROR_MASTER -> n < 3 ? Items.IRON_LEGGINGS : n < 5 ? Items.DIAMOND_LEGGINGS : Items.NETHERITE_LEGGINGS;
            case GELATIN_KING -> n < 3 ? Items.IRON_BOOTS : n < 5 ? Items.DIAMOND_BOOTS : Items.NETHERITE_BOOTS;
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
        // Amuleto e Calca: o golpe nem chega. So vale para golpe de alguem, e nao para queda, fogo ou fome.
        ServerLivingEntityEvents.ALLOW_DAMAGE.register((e, golpe, dano) -> {
            if (!(e instanceof ServerPlayer j) || golpe.getEntity() == null || golpe.getEntity() == j) return true;
            if (PROTEGIDO.getOrDefault(j.getUUID(), 0L) > j.level().getGameTime()) return false;
            int n = nivel(j.getItemBySlot(EquipmentSlot.LEGS), Invasor.Tipo.MIRROR_MASTER);
            if (n == 0 || j.isInvulnerableTo(j.level(), golpe) || ThreadLocalRandom.current().nextInt(100) >= ESQUIVA[n - 1]) return true;
            j.level().sendParticles(ParticleTypes.CLOUD, j.getX(), j.getY() + 1, j.getZ(), 20, 0.4, 0.7, 0.4, 0.02);
            j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.PLAYERS, 1, 1.3f);
            if (n >= 3) j.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 40, 0));
            if (n >= 4) j.addEffect(new MobEffectInstance(MobEffects.SPEED, 60, 1));
            if (n >= 5 && golpe.getEntity() instanceof Mob b && !Invasor.ehEle(b)) b.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 3));
            return false;
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, golpe, bruto, tirou, bloqueou) -> {
            if (!(e instanceof ServerPlayer j) || !j.isAlive()) return;
            if (bloqueou) rebater(j, golpe.getEntity());
            else enfurecer(j);
        });
        // Picareta: o que sai do bloco ja vem fundido.
        LootTableEvents.MODIFY_DROPS.register((tabela, contexto, itens) -> {
            if (!(contexto.getOptional(LootContextParams.TOOL) instanceof ItemStack f) || contexto.getOptional(LootContextParams.BLOCK_STATE) == null) return;
            int n = nivel(f, Invasor.Tipo.EMBER_TYRANT);
            if (n == 0) return;
            ServerLevel m = contexto.getLevel();
            for (int k = 0; k < itens.size(); k++) {
                ItemStack i = itens.get(k);
                var entra = new SingleRecipeInput(i);
                var receita = m.recipeAccess().getRecipeFor(RecipeType.BLASTING, entra, m).orElse(null);      // so minerio, e nao toda pedra
                if (receita == null) continue;
                ItemStack sai = receita.value().assemble(entra);
                sai.setCount(sai.getCount() * i.getCount() * (ThreadLocalRandom.current().nextInt(100) < FUNDE_DOBRO[n - 1] ? 2 : 1));
                itens.set(k, sai);
            }
        });
        ServerLivingEntityEvents.AFTER_DAMAGE.register((e, golpe, bruto, tirou, bloqueou) -> {
            if (batendo || bloqueou || e instanceof Player || !(golpe.getEntity() instanceof ServerPlayer j) || !(e.level() instanceof ServerLevel m)) return;
            batendo = true;
            try {
                if (golpe.getDirectEntity() instanceof AbstractArrow a) {
                    int n = a.getWeaponItem() == null ? 0 : nivel(a.getWeaponItem(), Invasor.Tipo.STORM_ARCHER);
                    if (n > 0) {
                        relampago(m, j, a, e, RAIO[n - 1]);
                        if (RAIO_AREA[n - 1] > 0) for (LivingEntity o : monstros(m, e, RAIO_AREA[n - 1])) if (o != e) o.hurtServer(m, m.damageSources().arrow(a, j), RAIO[n - 1] / 2f);
                    }
                    int besta = a.getWeaponItem() == null ? 0 : nivel(a.getWeaponItem(), Invasor.Tipo.WALKING_BOMB);
                    if (besta > 0) estourar(m, j, a, e, besta);
                    if (a instanceof ThrownTrident) arpoar(m, j, e, nivel(a.getWeaponItem(), Invasor.Tipo.DROWNED_CAPTAIN));
                } else if (golpe.getDirectEntity() == j && e.isAlive()) {
                    apunhalar(m, j, e);
                    congelar(m, j, e);
                    int n = nivel(j.getMainHandItem(), Invasor.Tipo.EXECUTIONER);
                    if (n > 0 && e.isAlive() && !Poderes.CHEFES.contains(e.getType()) && !Invasor.ehEle(e) && e.getHealth() <= e.getMaxHealth() * EXECUTA[n - 1] / 100) {
                        m.sendParticles(ParticleTypes.SOUL, e.getX(), e.getY() + 1, e.getZ(), 20, 0.4, 0.6, 0.4, 0.05);
                        e.setInvulnerableTime(0);
                        e.hurtServer(m, m.damageSources().playerAttack(j), 10_000);
                        if (n >= 3) j.heal(n >= 4 ? 4 : 2);
                        if (n >= 5) {
                            m.sendParticles(ParticleTypes.SCULK_SOUL, e.getX(), e.getY() + 1, e.getZ(), 60, 2, 0.8, 2, 0.05);
                            for (LivingEntity o : monstros(m, e, 4)) if (o != e) o.hurtServer(m, m.damageSources().playerAttack(j), 10);
                        }
                    }
                }
            } finally {
                batendo = false;
            }
        });
        UseItemCallback.EVENT.register((quem, mundo, mao) -> {
            if (!(quem instanceof ServerPlayer j) || j.isSpectator()) return InteractionResult.PASS;
            ItemStack i = j.getItemInHand(mao);
            int adaga = nivel(i, Invasor.Tipo.PHANTOM_SPIDER), machado = nivel(i, Invasor.Tipo.WARLORD), varinha = nivel(i, Invasor.Tipo.INVOKER);
            int cajado = nivel(i, Invasor.Tipo.PLAGUE_WITCH), amuleto = nivel(i, Invasor.Tipo.SAND_PHARAOH);
            if (cajado + amuleto > 0) {
                if (j.getCooldowns().isOnCooldown(i)) return InteractionResult.FAIL;
                if (cajado > 0) curar(j, cajado);
                else proteger(j, amuleto);
                j.getCooldowns().addCooldown(i, 20 * (cajado > 0 ? CURA_ESPERA[cajado - 1] : SOL_ESPERA[amuleto - 1]));
                return InteractionResult.SUCCESS_SERVER;
            }
            if (varinha > 0) return viajar(j, i, varinha) ? InteractionResult.SUCCESS_SERVER : InteractionResult.FAIL;
            if (adaga + machado == 0) return InteractionResult.PASS;
            if (j.getCooldowns().isOnCooldown(i) || adaga > 0 && !pular(j, PULO[adaga - 1])) return InteractionResult.FAIL;
            if (machado > 0) gritar(j, machado);
            if (adaga >= 3) TRAIR.put(j.getUUID(), j.level().getGameTime() + 60);
            if (adaga >= 5) j.addEffect(new MobEffectInstance(MobEffects.INVISIBILITY, 60, 0));
            j.getCooldowns().addCooldown(i, 20 * (adaga > 0 ? PULO_ESPERA[adaga - 1] : GRITO_ESPERA));
            return InteractionResult.SUCCESS_SERVER;
        });
    }

    /** Varinha: teleporta longe, e cada vez gasta meia coxinha de fome (metade disso no V). */
    private static boolean viajar(ServerPlayer j, ItemStack i, int n) {
        if (j.getCooldowns().isOnCooldown(i)) return false;
        if (!j.isCreative() && j.getFoodData().getFoodLevel() <= VIAGEM_FOME) {
            j.sendOverlayMessage(Component.translatable("titulos.varinha_fome").withStyle(ChatFormatting.RED));
            return false;
        }
        if (!pular(j, VIAGEM[n - 1])) return false;
        j.causeFoodExhaustion(n >= 5 ? 2 : 4);
        if (n >= 3) j.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 60, 0));
        if (n >= 4) {
            for (LivingEntity e : monstros(j.level(), j, 4)) {
                Vec3 d = e.position().subtract(j.position()).multiply(1, 0, 1).normalize();
                e.push(d.x * 1.2, 0.4, d.z * 1.2);
            }
        }
        j.getCooldowns().addCooldown(i, 20);
        return true;
    }

    private static List<LivingEntity> monstros(ServerLevel m, LivingEntity meio, double raio) {
        return m.getEntitiesOfClass(LivingEntity.class, meio.getBoundingBox().inflate(raio), o -> o instanceof Enemy && o.isAlive());
    }

    /** Escudo: devolve parte do golpe. No III empurra todos em volta, no IV da Resistencia, no V cura. */
    private static void rebater(ServerPlayer j, Entity quem) {
        int n = nivel(j.getUseItem(), Invasor.Tipo.IRON_COLOSSUS);
        if (n == 0) return;
        ServerLevel m = j.level();
        if (quem instanceof LivingEntity v && !(v instanceof Player)) v.hurtServer(m, m.damageSources().thorns(j), REBATE[n - 1]);
        if (n >= 3) for (LivingEntity o : monstros(m, j, 4)) empurrar(j, o, 1);
        if (n >= 4) j.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 0));
        if (n >= 5 && CUROU.getOrDefault(j.getUUID(), 0L) <= m.getGameTime()) {
            CUROU.put(j.getUUID(), m.getGameTime() + 60);
            j.heal(2);
        }
        m.playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.5f, 1.6f);
    }

    /** Couro: com pouca vida, fica mais forte e mais rapido por uns segundos. */
    private static void enfurecer(ServerPlayer j) {
        int n = nivel(j.getItemBySlot(EquipmentSlot.CHEST), Invasor.Tipo.WAR_BEAR);
        if (n == 0 || j.getHealth() > j.getMaxHealth() * 0.35 || FURIOSO.getOrDefault(j.getUUID(), 0L) > j.level().getGameTime()) return;
        FURIOSO.put(j.getUUID(), j.level().getGameTime() + 20 * FURIA_ESPERA);
        int t = 20 * FURIA[n - 1];
        j.addEffect(new MobEffectInstance(MobEffects.STRENGTH, t, n >= 5 ? 1 : 0));
        j.addEffect(new MobEffectInstance(MobEffects.SPEED, t, 0));
        if (n >= 3) j.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, t, 0));
        if (n >= 4) j.addEffect(new MobEffectInstance(MobEffects.REGENERATION, t, 1));
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.POLAR_BEAR_WARNING, SoundSource.PLAYERS, 1.2f, 0.8f);
    }

    /** Cajado: cura quem usa e o grupo em volta. */
    private static void curar(ServerPlayer j, int n) {
        for (ServerPlayer o : j.level().players()) {
            if (!o.isAlive() || o.isSpectator() || o.distanceTo(j) > 8) continue;
            o.heal(CURA[n - 1]);
            if (n >= 3) for (var ruim : List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.BLINDNESS, MobEffects.SLOWNESS)) o.removeEffect(ruim);
            if (n >= 4) o.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 1));
            if (n >= 5) o.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 600, 0));
            j.level().sendParticles(ParticleTypes.HEART, o.getX(), o.getY() + 1.8, o.getZ(), 6, 0.4, 0.3, 0.4, 0);
        }
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.PLAYERS, 1, 1.4f);
    }

    /** Amuleto: por uns segundos, nenhum golpe pega. */
    private static void proteger(ServerPlayer j, int n) {
        int t = 20 * ESCUDO_DO_SOL[n - 1];
        PROTEGIDO.put(j.getUUID(), j.level().getGameTime() + t);
        j.addEffect(new MobEffectInstance(MobEffects.GLOWING, t, 0));
        if (n >= 3) j.clearFire();
        if (n >= 3) for (var ruim : List.of(MobEffects.POISON, MobEffects.WITHER, MobEffects.BLINDNESS, MobEffects.SLOWNESS)) j.removeEffect(ruim);
        if (n >= 4) for (LivingEntity o : monstros(j.level(), j, 6)) empurrar(j, o, 1.6);
        if (n >= 5) j.addEffect(new MobEffectInstance(MobEffects.STRENGTH, t + 100, 0));
        j.level().sendParticles(ParticleTypes.WAX_ON, j.getX(), j.getY() + 1, j.getZ(), 60, 0.8, 1, 0.8, 0.1);
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 1.5f, 0.7f);
    }

    /** Lanca: deixa lento. No III doi mais em quem ja esta lento, no IV pega em volta, no V as vezes prende. */
    private static void congelar(ServerLevel m, ServerPlayer j, LivingEntity e) {
        int n = nivel(j.getMainHandItem(), Invasor.Tipo.FROST_LORD);
        if (n == 0) return;
        if (n >= 3 && e.hasEffect(MobEffects.SLOWNESS)) {
            e.setInvulnerableTime(0);
            e.hurtServer(m, m.damageSources().playerAttack(j), n);
        }
        boolean prende = n >= 5 && !Invasor.ehEle(e) && ThreadLocalRandom.current().nextInt(100) < 15;
        for (LivingEntity o : n >= 4 ? monstros(m, e, 3) : List.of(e)) {
            o.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, prende && o == e ? 40 : 20 * GELO[n - 1], prende && o == e ? 9 : 1), j);
            m.sendParticles(ParticleTypes.SNOWFLAKE, o.getX(), o.getY() + 1, o.getZ(), 12, 0.3, 0.6, 0.3, 0.03);
        }
    }

    /** Arpao: puxa o monstro ate quem jogou. */
    private static void arpoar(ServerLevel m, ServerPlayer j, LivingEntity e, int n) {
        if (n == 0) return;
        if (n >= 4) e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 100, 0), j);
        if (n >= 5) relampago(m, j, null, e, 6);
        if (Invasor.ehEle(e) || !e.isAlive()) return;
        Vec3 d = j.position().subtract(e.position());
        double forca = Math.min(1.2 + n * 0.3, d.length() * 0.18);
        d = d.normalize();
        e.push(d.x * forca, 0.35 + d.y * 0.4, d.z * forca);
    }

    /** Besta: a explosao e so clarao, nao quebra bloco nem machuca jogador. */
    private static void estourar(ServerLevel m, ServerPlayer j, AbstractArrow a, LivingEntity e, int n) {
        m.sendParticles(ParticleTypes.EXPLOSION, e.getX(), e.getY() + 1, e.getZ(), 4, 0.8, 0.5, 0.8, 0);
        m.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 0.7f, 1.4f);
        List<LivingEntity> todos = new ArrayList<>(monstros(m, e, BOMBA_RAIO[n - 1]));
        if (!todos.contains(e)) todos.add(e);
        for (LivingEntity o : todos) {
            o.setInvulnerableTime(0);
            o.hurtServer(m, m.damageSources().arrow(a, j), BOMBA[n - 1]);
            if (n >= 3) empurrar(e, o, 0.8);
            if (n >= 4) o.igniteForSeconds(4);
        }
    }

    private static void empurrar(Entity de, LivingEntity quem, double forca) {
        if (de == quem) return;
        Vec3 d = quem.position().subtract(de.position()).multiply(1, 0, 1).normalize();
        quem.push(d.x * forca, 0.35, d.z * forca);
    }

    /** Adaga III: o primeiro golpe ate 3 segundos depois do pulo doi mais. No IV, todo golpe envenena. */
    private static void apunhalar(ServerLevel m, ServerPlayer j, LivingEntity e) {
        int n = nivel(j.getMainHandItem(), Invasor.Tipo.PHANTOM_SPIDER);
        if (n == 0) return;
        if (n >= 4) e.addEffect(new MobEffectInstance(MobEffects.POISON, 80, 1), j);
        Long ate = TRAIR.remove(j.getUUID());
        if (ate == null || ate < m.getGameTime() || TRAICAO[n - 1] == 0) return;
        m.sendParticles(ParticleTypes.CRIT, e.getX(), e.getY() + 1, e.getZ(), 30, 0.4, 0.6, 0.4, 0.3);
        e.setInvulnerableTime(0);
        e.hurtServer(m, m.damageSources().playerAttack(j), TRAICAO[n - 1]);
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
        e.hurtServer(m, a == null ? m.damageSources().playerAttack(j) : m.damageSources().arrow(a, j), dano);
    }

    /** Vai para a frente ate onde couber em linha reta, sem atravessar parede. */
    private static boolean pular(ServerPlayer j, int longe) {
        ServerLevel m = j.level();
        Vec3 olha = j.getLookAngle(), antes = j.position(), ate = null;
        double chao = antes.y;
        for (double d = 0.5; d <= longe; d += 0.5) {
            Vec3 p = antes.add(olha.scale(d));
            if (!m.hasChunk((int) Math.floor(p.x) >> 4, (int) Math.floor(p.z) >> 4)) break;
            var caixa = j.getBoundingBox().move(p.subtract(antes));
            if (!m.noCollision(j, caixa)) {
                // No chao, olhando um pouco para baixo, segue rente a ele e sobe um degrau por vez.
                if (olha.y > 0) break;
                p = new Vec3(p.x, chao, p.z);
                if (!m.noCollision(j, j.getBoundingBox().move(p.subtract(antes)))) {
                    p = p.add(0, 1, 0);
                    if (!m.noCollision(j, j.getBoundingBox().move(p.subtract(antes)))) break;
                    chao++;
                }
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
            if (n >= 4) o.addEffect(new MobEffectInstance(MobEffects.SPEED, 20 * GRITO[n - 1], 0));
        }
        if (n >= 5) {
            for (LivingEntity e : monstros(j.level(), j, 8)) {
                e.hurtServer(j.level(), j.level().damageSources().playerAttack(j), 10);
                Vec3 d = e.position().subtract(j.position()).multiply(1, 0, 1).normalize();
                e.push(d.x * 1.4, 0.5, d.z * 1.4);
            }
            j.level().sendParticles(ParticleTypes.EXPLOSION, j.getX(), j.getY() + 0.5, j.getZ(), 10, 3, 0.2, 3, 0);
        }
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1, 0.9f);
    }

    static void tique(MinecraftServer s) {
        if (s.getTickCount() % 20 == 0) Recompensas.segundo(s);
        for (ServerPlayer j : s.getPlayerList().getPlayers()) {
            if (s.getTickCount() % 20 == 0) {
                if (nivel(j.getMainHandItem(), Invasor.Tipo.EMBER_TYRANT) >= 4) j.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 60, 0, true, false));
                if (nivel(j.getMainHandItem(), Invasor.Tipo.DROWNED_CAPTAIN) >= 3) j.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 60, 0, true, false));
            }
            int n = nivel(j.getItemBySlot(EquipmentSlot.HEAD), Invasor.Tipo.ROTTEN_KING);
            if (n == 0) continue;
            for (Mob b : j.level().getEntitiesOfClass(Mob.class, j.getBoundingBox().inflate(40), b -> b.getTarget() == j && ignora(b, n) && b.getLastHurtByMob() != j)) b.setTarget(null);
            // Coroa IV: os zumbis por perto atacam quem bateu na pessoa.
            LivingEntity inimigo = j.getLastHurtByMob();
            if (n < 4 || s.getTickCount() % 20 != 0 || !(inimigo instanceof Enemy) || !inimigo.isAlive() || inimigo.is(EntityTypeTags.ZOMBIES)) continue;
            for (Mob b : j.level().getEntitiesOfClass(Mob.class, j.getBoundingBox().inflate(24), b -> b.is(EntityTypeTags.ZOMBIES) && b.getLastHurtByMob() != j && b != inimigo && ignora(b, n))) b.setTarget(inimigo);
        }
    }

    private static boolean ignora(Mob b, int n) {
        if (n == 0 || Invasor.ehEle(b) || b.entityTags().contains(Invasor.LACAIO)) return false;
        return b.is(EntityTypeTags.ZOMBIES) || n >= 2 && b.is(EntityTypeTags.SKELETONS) || n >= 3 && b.getType() == EntityTypes.PHANTOM
                || n >= 4 && (b.getType() == EntityTypes.SPIDER || b.getType() == EntityTypes.CAVE_SPIDER) || n >= 5 && b.getType() == EntityTypes.CREEPER;
    }
}
