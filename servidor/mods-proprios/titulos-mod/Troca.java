package minhaserver.titulos;

import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;

/**
 * Uma troca do Mercador, com o preco em esmeraldas. Acima de 64 ele cobra em blocos, entao o preco e multiplo de 9.
 * O item "@nome nivel" e um livro encantado.
 */
record Troca(int nivel, String item, int quantos, int preco) {
    private static final int[] POR_DIA = {16, 12, 8, 4, 2};

    /** Uma pagina da loja, em ordem de nivel. Na tela cabem 18 trocas. */
    record Setor(String nome, Item icone, List<Troca> trocas) {}

    static final List<Setor> SETORES = List.of(
            new Setor("encantamento", Items.ENCHANTED_BOOK, List.of(
                    new Troca(1, "experience_bottle", 8, 12),
                    new Troca(1, "lapis_block", 2, 12),
                    new Troca(1, "@aqua_affinity 1", 1, 16),
                    new Troca(1, "@respiration 3", 1, 20),
                    new Troca(2, "@soul_speed 1", 1, 24),
                    new Troca(2, "@unbreaking 3", 1, 28),
                    new Troca(2, "@feather_falling 4", 1, 32),
                    new Troca(2, "@depth_strider 3", 1, 32),
                    new Troca(3, "@silk_touch 1", 1, 44),
                    new Troca(3, "@mending 1", 1, 56),
                    new Troca(3, "@fortune 3", 1, 60),
                    new Troca(3, "@looting 3", 1, 60),
                    new Troca(3, "@soul_speed 3", 1, 60),
                    new Troca(4, "@protection 4", 1, 81),
                    new Troca(4, "@efficiency 5", 1, 81),
                    new Troca(4, "@sharpness 5", 1, 81),
                    new Troca(4, "@swift_sneak 3", 1, 90),
                    new Troca(5, "@wind_burst 3", 1, 216))),
            new Setor("mobilidade", Items.ELYTRA, List.of(
                    new Troca(1, "firework_rocket", 16, 8),
                    new Troca(1, "saddle", 1, 10),
                    new Troca(1, "wind_charge", 8, 12),
                    new Troca(1, "ender_pearl", 4, 16),
                    new Troca(2, "phantom_membrane", 4, 20),
                    new Troca(2, "breeze_rod", 2, 20),
                    new Troca(2, "lodestone", 1, 24),
                    new Troca(2, "recovery_compass", 1, 32),
                    new Troca(3, "dried_ghast", 1, 48),
                    new Troca(4, "@riptide 3", 1, 81),
                    new Troca(5, "elytra", 1, 270))),
            new Setor("minerios", Items.DIAMOND, List.of(
                    new Troca(1, "redstone_block", 2, 8),
                    new Troca(1, "iron_block", 2, 12),
                    new Troca(1, "gold_block", 1, 12),
                    new Troca(1, "quartz_block", 8, 12),
                    new Troca(2, "diamond", 4, 24),
                    new Troca(2, "crying_obsidian", 8, 24),
                    new Troca(3, "netherite_scrap", 1, 48),
                    new Troca(3, "diamond_block", 1, 50),
                    new Troca(4, "netherite_upgrade_smithing_template", 1, 108),
                    new Troca(4, "netherite_ingot", 1, 162),
                    new Troca(4, "advancednetherite:netherite_iron_ingot", 1, 198),
                    new Troca(5, "advancednetherite:netherite_emerald_ingot", 1, 288),
                    new Troca(5, "advancednetherite:netherite_diamond_ingot", 1, 360))),
            new Setor("comida", Items.GOLDEN_CARROT, List.of(
                    new Troca(1, "cake", 1, 6),
                    new Troca(1, "honey_bottle", 4, 6),
                    new Troca(1, "cooked_beef", 16, 10),
                    new Troca(1, "golden_carrot", 16, 16),
                    new Troca(2, "chorus_fruit", 8, 24),
                    new Troca(3, "golden_apple", 4, 40),
                    new Troca(5, "enchanted_golden_apple", 1, 180))),
            new Setor("armas", Items.NETHERITE_CHESTPLATE, List.of(
                    new Troca(1, "turtle_scute", 2, 12),
                    new Troca(1, "spectral_arrow", 16, 12),
                    new Troca(1, "golden_horse_armor", 1, 14),
                    new Troca(2, "wolf_armor", 1, 24),
                    new Troca(2, "diamond_horse_armor", 1, 28),
                    new Troca(3, "friendsandfoes:wildfire_crown_fragment", 1, 48),
                    new Troca(3, "friendsandfoes:totem_of_freezing", 1, 48),
                    new Troca(3, "friendsandfoes:totem_of_illusion", 1, 48),
                    new Troca(4, "totem_of_undying", 1, 90),
                    new Troca(4, "trident", 1, 108),
                    new Troca(4, "netherite_horse_armor", 1, 144),
                    new Troca(5, "heavy_core", 1, 270))),
            new Setor("raridades", Items.NETHER_STAR, List.of(
                    new Troca(1, "cobweb", 8, 8),
                    new Troca(1, "nautilus_shell", 2, 12),
                    new Troca(1, "sponge", 2, 16),
                    new Troca(1, "trial_key", 1, 16),
                    new Troca(2, "ghast_tear", 2, 20),
                    new Troca(2, "echo_shard", 2, 28),
                    new Troca(2, "sniffer_egg", 1, 32),
                    new Troca(3, "heart_of_the_sea", 1, 40),
                    new Troca(3, "ominous_trial_key", 1, 40),
                    new Troca(3, "shulker_shell", 2, 48),
                    new Troca(3, "wither_skeleton_skull", 1, 56),
                    new Troca(4, "dragon_breath", 8, 72),
                    new Troca(5, "nether_star", 1, 288))),
            new Setor("colecao", Items.JUKEBOX, List.of(
                    new Troca(1, "music_disc_13", 1, 16),
                    new Troca(1, "music_disc_cat", 1, 16),
                    new Troca(1, "friendsandfoes:music_disc_around_the_corner", 1, 24),
                    new Troca(1, "music_disc_otherside", 1, 40),
                    new Troca(1, "music_disc_relic", 1, 40),
                    new Troca(1, "music_disc_tears", 1, 40),
                    new Troca(1, "music_disc_pigstep", 1, 48),
                    new Troca(1, "music_disc_creator", 1, 64),
                    new Troca(1, "bell", 1, 16),
                    new Troca(1, "creeper_head", 1, 32),
                    new Troca(1, "dragon_head", 1, 90),
                    new Troca(1, "wayfinder_armor_trim_smithing_template", 1, 36),
                    new Troca(1, "eye_armor_trim_smithing_template", 1, 48),
                    new Troca(1, "ward_armor_trim_smithing_template", 1, 90),
                    new Troca(1, "spire_armor_trim_smithing_template", 1, 90),
                    new Troca(1, "silence_armor_trim_smithing_template", 1, 180))));

    int porDia() {
        return POR_DIA[nivel - 1];
    }
}
