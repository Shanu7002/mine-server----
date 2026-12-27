package minhaserver.titulos;

import java.util.Locale;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.ServerStatsCounter;
import net.minecraft.stats.Stats;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Unit;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;

/**
 * Os caminhos de evolucao: a meta de cada nivel, de onde vem o progresso e o item de recompensa.
 * O poder que nao cabe num item (coracoes, regeneracao, colheita) fica em Poderes. Os textos, em data/titulos/lang.
 */
enum Caminho {
    WANDERER(ChatFormatting.GREEN, 1_000, 10_000, 50_000, 200_000, 500_000),
    SWIMMER(ChatFormatting.BLUE, 1_000, 5_000, 20_000, 60_000, 150_000),
    AVIATOR(ChatFormatting.WHITE, 10_000, 100_000, 500_000, 1_500_000, 3_000_000),
    MINER(ChatFormatting.AQUA, 1_000, 10_000, 30_000, 60_000, 100_000),
    EXTERMINATOR(ChatFormatting.RED, 100, 1_000, 5_000, 15_000, 50_000),
    BOSS_HUNTER(ChatFormatting.LIGHT_PURPLE, 1, 3, 10, 25, 50),
    FARMER(ChatFormatting.YELLOW, 200, 2_000, 10_000, 30_000, 100_000),
    IMMORTAL(ChatFormatting.GOLD, 2, 5, 10, 20, 40),
    FISHER(ChatFormatting.DARK_AQUA, 10, 50, 200, 500, 1_000),
    LUMBERJACK(ChatFormatting.DARK_GREEN, 100, 1_000, 5_000, 15_000, 40_000),
    ARCHER(ChatFormatting.YELLOW, 50, 300, 1_500, 5_000, 15_000),
    BUILDER(ChatFormatting.GOLD, 500, 5_000, 20_000, 50_000, 100_000),
    EXPLORER(ChatFormatting.GREEN, 10, 50, 100, 200, 300),
    RIDER(ChatFormatting.WHITE, 1_000, 10_000, 50_000, 150_000, 400_000),
    MERCHANT(ChatFormatting.GREEN, 10, 50, 150, 300, 600),
    ENCHANTER(ChatFormatting.LIGHT_PURPLE, 5, 20, 60, 150, 300),
    GOURMET(ChatFormatting.RED, 50, 250, 1_000, 3_000, 8_000),
    CHALLENGER(ChatFormatting.DARK_RED, 1, 10, 30, 75, 150);

    static final int NIVEIS = 5;
    private static final String[] ROMANO = {"", "I", "II", "III", "IV", "V"};

    final ChatFormatting cor;
    final int[] metas;

    Caminho(ChatFormatting cor, int... metas) {
        this.cor = cor;
        this.metas = metas;
    }

    String chave() {
        return "titulos." + name().toLowerCase(Locale.ROOT);
    }

    MutableComponent nome(int nivel) {
        MutableComponent n = Component.translatable(chave());
        return nivel > 0 ? n.append(" " + ROMANO[nivel]) : n;
    }

    /** O titulo como aparece do lado do nick: [Miner III] */
    MutableComponent etiqueta(int nivel) {
        return Component.literal("[").append(nome(nivel)).append("]").withStyle(cor);
    }

    static String romano(int nivel) {
        return ROMANO[nivel];
    }

    /** O progresso da pessoa, ja com o que um op mudou no /tasks level. */
    double feito(ServerPlayer j, Ficha f) {
        double conta = contado(j, f);
        double[] a = f.ajustes.get(name());
        if (a == null) return conta;
        // A contagem do jogo recomecou do zero, como a do Imortal quando a pessoa morre: o ajuste nao vale mais.
        if (conta < a[1]) {
            f.ajustes.remove(name());
            Ficha.mudou();
            return conta;
        }
        return Math.max(0, conta + a[0]);
    }

    /** Poe a pessoa no comeco deste nivel, para cima ou para baixo. O progresso segue contando dali. */
    void definir(ServerPlayer j, Ficha f, int nivel) {
        double conta = contado(j, f), quer = nivel == 0 ? 0 : metas[nivel - 1];
        f.ajustes.put(name(), new double[] {quer - conta, conta});
        f.niveis.put(name(), nivel);
        // O que ficou acima pode ser conquistado e retirado de novo.
        if (f.pego(this) > nivel) f.pegos.put(name(), nivel);
        Ficha.mudou();
    }

    /** Vem das estatisticas do proprio jogo. O que ele nao conta como a gente quer fica na Ficha. */
    private double contado(ServerPlayer j, Ficha f) {
        ServerStatsCounter e = j.getStats();
        return switch (this) {
            case WANDERER -> blocos(e, Stats.WALK_ONE_CM, Stats.SPRINT_ONE_CM, Stats.CROUCH_ONE_CM);
            case SWIMMER -> blocos(e, Stats.SWIM_ONE_CM, Stats.WALK_UNDER_WATER_ONE_CM, Stats.WALK_ON_WATER_ONE_CM);
            case AVIATOR -> blocos(e, Stats.AVIATE_ONE_CM);
            case MINER -> minerados(e, BlockTags.BASE_STONE_OVERWORLD) + minerados(e, BlockTags.BASE_STONE_NETHER);
            case EXTERMINATOR -> monstros(e);
            case BOSS_HUNTER -> f.chefes;
            case FARMER -> f.colheitas;
            case IMMORTAL -> e.getValue(Stats.CUSTOM.get(Stats.TIME_SINCE_DEATH)) / 72_000.0;
            case FISHER -> e.getValue(Stats.CUSTOM.get(Stats.FISH_CAUGHT));
            case LUMBERJACK -> minerados(e, BlockTags.LOGS);
            case ARCHER -> f.flechadas;
            case BUILDER -> usados(e, i -> i instanceof BlockItem);
            case EXPLORER -> f.estruturas.size();
            case RIDER -> blocos(e, Stats.HORSE_ONE_CM, Stats.PIG_ONE_CM, Stats.STRIDER_ONE_CM, Stats.HAPPY_GHAST_ONE_CM, Stats.NAUTILUS_ONE_CM);
            case MERCHANT -> e.getValue(Stats.CUSTOM.get(Stats.TRADED_WITH_VILLAGER));
            case ENCHANTER -> e.getValue(Stats.CUSTOM.get(Stats.ENCHANT_ITEM));
            case GOURMET -> comidas(e);
            case CHALLENGER -> f.desafios;
        };
    }

    private static double blocos(ServerStatsCounter e, Identifier... quais) {
        double cm = 0;
        for (Identifier i : quais) cm += e.getValue(Stats.CUSTOM.get(i));
        return cm / 100;
    }

    private static double minerados(ServerStatsCounter e, TagKey<Block> quais) {
        double n = 0;
        for (Holder<Block> b : BuiltInRegistries.BLOCK.getTagOrEmpty(quais)) n += e.getValue(Stats.BLOCK_MINED, b.value());
        return n;
    }

    static double comidas(ServerStatsCounter e) {
        return usados(e, i -> i.components().has(DataComponents.FOOD) && !(i instanceof BlockItem));
    }

    private static double usados(ServerStatsCounter e, Predicate<Item> quais) {
        double n = 0;
        for (Item i : BuiltInRegistries.ITEM) if (quais.test(i)) n += e.getValue(Stats.ITEM_USED, i);
        return n;
    }

    /** O "mob kills" do jogo conta vaca e galinha. Aqui so vale monstro. */
    private static double monstros(ServerStatsCounter e) {
        double n = 0;
        for (EntityType<?> b : BuiltInRegistries.ENTITY_TYPE) {
            if (b.getCategory() == MobCategory.MONSTER) n += e.getValue(Stats.ENTITY_KILLED, b);
        }
        return n;
    }

    boolean temItem() {
        return switch (this) {
            case WANDERER, SWIMMER, AVIATOR, MINER, EXTERMINATOR, FARMER, FISHER, LUMBERJACK, ARCHER -> true;
            default -> false;
        };
    }

    /** So a aparencia, para as telas. */
    Item icone(int nivel) {
        int n = Math.max(1, nivel);
        return switch (this) {
            case WANDERER -> n < 3 ? Items.IRON_BOOTS : n < 4 ? Items.DIAMOND_BOOTS : Items.NETHERITE_BOOTS;
            case SWIMMER -> n < 3 ? Items.IRON_HELMET : n < 4 ? Items.DIAMOND_HELMET : Items.NETHERITE_HELMET;
            case AVIATOR -> Items.ELYTRA;
            case MINER -> n < 2 ? Items.IRON_PICKAXE : n < 4 ? Items.DIAMOND_PICKAXE : Items.NETHERITE_PICKAXE;
            case EXTERMINATOR -> n < 2 ? Items.IRON_SWORD : n < 4 ? Items.DIAMOND_SWORD : Items.NETHERITE_SWORD;
            case BOSS_HUNTER -> Items.NETHER_STAR;
            case FARMER -> n < 2 ? Items.IRON_HOE : n < 4 ? Items.DIAMOND_HOE : Items.NETHERITE_HOE;
            case IMMORTAL -> Items.TOTEM_OF_UNDYING;
            case FISHER -> Items.FISHING_ROD;
            case LUMBERJACK -> n < 2 ? Items.IRON_AXE : n < 4 ? Items.DIAMOND_AXE : Items.NETHERITE_AXE;
            case ARCHER -> Items.BOW;
            case BUILDER -> Items.BRICKS;
            case EXPLORER -> Items.SPYGLASS;
            case RIDER -> Items.SADDLE;
            case MERCHANT -> Items.EMERALD;
            case ENCHANTER -> Items.ENCHANTED_BOOK;
            case GOURMET -> Items.GOLDEN_CARROT;
            case CHALLENGER -> Items.WITHER_SKELETON_SKULL;
        };
    }

    /** O item da recompensa neste nivel. Nunca quebra. */
    ItemStack item(int nivel, HolderLookup.Provider jogo) {
        ItemStack i = new ItemStack(icone(nivel));
        i.set(DataComponents.UNBREAKABLE, Unit.INSTANCE);
        switch (this) {
            case WANDERER -> {
                atributo(i, "speed", Attributes.MOVEMENT_SPEED, new double[] {0.2, 0.2, 0.4, 0.4, 0.6}[nivel - 1], Operation.ADD_MULTIPLIED_TOTAL, EquipmentSlotGroup.FEET);
                if (nivel >= 2) atributo(i, "step", Attributes.STEP_HEIGHT, 0.5, Operation.ADD_VALUE, EquipmentSlotGroup.FEET);
                if (nivel >= 4) atributo(i, "fall", Attributes.FALL_DAMAGE_MULTIPLIER, -1, Operation.ADD_MULTIPLIED_TOTAL, EquipmentSlotGroup.FEET);
                encantar(i, jogo, Enchantments.PROTECTION, Math.min(4, nivel));
            }
            case SWIMMER -> {
                atributo(i, "oxygen", Attributes.OXYGEN_BONUS, nivel >= 5 ? 1024 : 3, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                if (nivel >= 2) atributo(i, "swim", Attributes.WATER_MOVEMENT_EFFICIENCY, nivel >= 4 ? 1 : 0.5, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                if (nivel >= 3) atributo(i, "mine", Attributes.SUBMERGED_MINING_SPEED, 0.8, Operation.ADD_VALUE, EquipmentSlotGroup.HEAD);
                encantar(i, jogo, Enchantments.PROTECTION, Math.min(4, nivel));
            }
            case AVIATOR -> {
                if (nivel >= 2) {
                    atributo(i, "armor", Attributes.ARMOR, nivel >= 3 ? 8 : 6, Operation.ADD_VALUE, EquipmentSlotGroup.CHEST);
                    if (nivel >= 3) atributo(i, "toughness", Attributes.ARMOR_TOUGHNESS, nivel >= 5 ? 3 : 2, Operation.ADD_VALUE, EquipmentSlotGroup.CHEST);
                    if (nivel >= 5) atributo(i, "knockback", Attributes.KNOCKBACK_RESISTANCE, 0.1, Operation.ADD_VALUE, EquipmentSlotGroup.CHEST);
                }
                if (nivel >= 4) encantar(i, jogo, Enchantments.PROTECTION, 4);
            }
            case MINER -> {
                encantar(i, jogo, Enchantments.EFFICIENCY, nivel + 2);
                if (nivel >= 3) encantar(i, jogo, Enchantments.FORTUNE, nivel);
            }
            case EXTERMINATOR -> {
                encantar(i, jogo, Enchantments.SHARPNESS, nivel + 2);
                if (nivel >= 2) encantar(i, jogo, Enchantments.LOOTING, nivel);
            }
            case FARMER -> {
                encantar(i, jogo, Enchantments.EFFICIENCY, nivel);
                if (nivel >= 2) encantar(i, jogo, Enchantments.FORTUNE, nivel >= 4 ? 5 : 3);
            }
            case FISHER -> {
                encantar(i, jogo, Enchantments.LURE, Math.min(4, nivel));
                encantar(i, jogo, Enchantments.LUCK_OF_THE_SEA, new int[] {1, 2, 4, 6, 8}[nivel - 1]);
            }
            case LUMBERJACK -> {
                encantar(i, jogo, Enchantments.EFFICIENCY, nivel + 2);
                if (nivel >= 3) encantar(i, jogo, Enchantments.SHARPNESS, nivel + 1);
            }
            case ARCHER -> {
                encantar(i, jogo, Enchantments.POWER, nivel + 3);
                if (nivel >= 3) encantar(i, jogo, Enchantments.INFINITY, 1);
                if (nivel >= 4) encantar(i, jogo, Enchantments.FLAME, 1);
            }
            default -> throw new IllegalStateException(name());
        }
        return i;
    }

    /** Foguetes que vem junto na primeira vez que se pega o nivel. */
    int foguetes(int nivel) {
        return this == AVIATOR ? new int[] {32, 64, 64, 128, 192}[nivel - 1] : 0;
    }

    static void atributo(ItemStack i, String nome, Holder<Attribute> qual, double quanto, Operation conta, EquipmentSlotGroup onde) {
        ItemAttributeModifiers a = i.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        i.set(DataComponents.ATTRIBUTE_MODIFIERS, a.withModifierAdded(qual,
                new AttributeModifier(Identifier.fromNamespaceAndPath("titulos", nome), quanto, conta), onde));
    }

    static void encantar(ItemStack i, HolderLookup.Provider jogo, ResourceKey<Enchantment> qual, int nivel) {
        i.enchant(jogo.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(qual), nivel);
    }
}
