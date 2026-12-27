package minhaserver.titulos;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DeathProtection;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ClearAllStatusEffectsConsumeEffect;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

/**
 * O que cada chefe de evento deixa: sempre o item dele, no primeiro lugar, e alguns sorteados. Cada pessoa tem os seus.
 * Os sorteados vem de tres listas: COMUM (sempre 2), BOM (dificil de achar, garantido do nivel 3 em diante) e RARO
 * (no maximo um, quase tudo sem outra forma de conseguir).
 */
final class Recompensas {
    /** "item quantos-ate". Os que comecam com @ sao montados em especial(). Item de mod que nao estiver instalado e pulado. */
    private static final List<List<String>> COMUM = List.of(
            List.of("iron_ingot 4-10", "arrow 8-16", "gold_ingot 2-5", "emerald 1-3", "experience_bottle 2-4", "cooked_beef 4-8"),
            List.of("iron_ingot 8-16", "gold_ingot 4-8", "emerald 2-6", "experience_bottle 4-8", "obsidian 2-4", "ender_pearl 1-2"),
            List.of("diamond 2-4", "emerald 6-12", "experience_bottle 8-16", "obsidian 6-12", "golden_apple 1-2", "ender_pearl 2-4"),
            List.of("diamond 4-8", "emerald_block 1-3", "experience_bottle 16-24", "crying_obsidian 6-12", "golden_apple 2-3"),
            List.of("diamond 8-14", "emerald_block 3-6", "experience_bottle 24-48", "golden_apple 3-6"));
    private static final List<List<String>> BOM = List.of(
            List.of("trial_key 1", "name_tag 1", "@livro 1", "golden_apple 1", "@cabeca 1"),
            List.of("trial_key 1-2", "@livro 1", "@enfeite 1", "golden_apple 1-2", "@cabeca 1", "nautilus_shell 1-2"),
            List.of("@livro 1", "@enfeite 1", "ominous_trial_key 1", "heart_of_the_sea 1", "sponge 2-4", "netherite_scrap 1", "shulker_shell 1",
                    "@cabeca 1", "ironchest:diamond_chest 1", "waystones:warp_stone 1", "diamond_horse_armor 1"),
            List.of("@livro 1", "@enfeite 1", "ominous_trial_key 1-2", "netherite_upgrade_smithing_template 1", "netherite_scrap 1-2", "shulker_shell 1-2",
                    "echo_shard 2-4", "netherite_horse_armor 1", "waystones:warp_stone 1", "music_disc_pigstep 1"),
            List.of("@livro 1", "netherite_ingot 1", "enchanted_golden_apple 1", "totem_of_undying 1", "shulker_shell 2-3", "ominous_trial_key 2-3",
                    "netherite_upgrade_smithing_template 1-2", "@enfeite 2", "advancednetherite:netherite_iron_ingot 1", "dragon_head 1"));
    private static final List<List<String>> RARO = List.of(List.of(), List.of(),
            List.of("@tridente 1", "@cavalo 1"),
            List.of("@tridente 1", "@cavalo 1", "@lanca 1", "@totem 1", "heavy_core 1"),
            List.of("@tridente 1", "@lanca 1", "@totem 1", "@maca 1", "@cavalo 1", "heavy_core 1", "nether_star 1"));
    private static final int[] SO_UM_BOM = {20, 45, 100, 100, 100}, MAIS_UM_BOM = {0, 0, 0, 40, 100}, CHANCE_RARO = {0, 0, 8, 20, 40};      // %

    private static final List<String> ENFEITES = List.of("sentry", "dune", "coast", "wild", "ward", "eye", "vex", "tide", "snout", "rib", "spire", "wayfinder",
            "shaper", "silence", "raiser", "host", "flow", "bolt");
    private static final List<ResourceKey<Enchantment>> LIVROS = List.of(Enchantments.PROTECTION, Enchantments.SHARPNESS, Enchantments.EFFICIENCY,
            Enchantments.UNBREAKING, Enchantments.FORTUNE, Enchantments.LOOTING, Enchantments.FEATHER_FALLING, Enchantments.POWER, Enchantments.SOUL_SPEED,
            Enchantments.SWIFT_SNEAK, Enchantments.DEPTH_STRIDER, Enchantments.RESPIRATION, Enchantments.THORNS, Enchantments.LUNGE, Enchantments.BREACH);
    private static final Random SORTE = new Random();

    /** Guarda o premio na ficha. A janela abre no proximo segundo em que a pessoa estiver viva e sem outra tela. */
    static void sortear(MinecraftServer s, UUID quem, Invasor.Tipo chefe, int nivel) {
        int n = nivel - 1;
        List<ItemStack> itens = new ArrayList<>();
        itens.add(Reliquia.fazer(chefe, nivel, s.registryAccess()));
        tirar(itens, RARO.get(n), SORTE.nextInt(100) < CHANCE_RARO[n] ? 1 : 0, chefe, nivel, s.registryAccess());
        tirar(itens, BOM.get(n), (SORTE.nextInt(100) < SO_UM_BOM[n] ? 1 : 0) + (SORTE.nextInt(100) < MAIS_UM_BOM[n] ? 1 : 0), chefe, nivel, s.registryAccess());
        tirar(itens, COMUM.get(n), 2, chefe, nivel, s.registryAccess());
        Ficha.de(quem).premios.add(new Ficha.Premio(chefe.name(), nivel, escrever(itens, s.registryAccess())));
        Ficha.mudou();
    }

    /** Tira da lista esta quantidade, sem repetir. */
    private static void tirar(List<ItemStack> itens, List<String> lista, int quantos, Invasor.Tipo chefe, int nivel, HolderLookup.Provider jogo) {
        List<String> fila = new ArrayList<>(lista);
        Collections.shuffle(fila, SORTE);
        for (String linha : fila) {
            if (quantos == 0) return;
            String[] p = linha.split(" "), faixa = p[1].split("-");
            int de = Integer.parseInt(faixa[0]), ate = Integer.parseInt(faixa[faixa.length - 1]);
            ItemStack i = p[0].startsWith("@") ? especial(p[0], chefe, nivel, jogo)
                    : BuiltInRegistries.ITEM.getOptional(Identifier.parse(p[0])).map(ItemStack::new).orElse(ItemStack.EMPTY);
            if (i.isEmpty()) continue;
            i.setCount(de + SORTE.nextInt(ate - de + 1));
            itens.add(i);
            quantos--;
        }
    }

    private static ItemStack especial(String qual, Invasor.Tipo chefe, int nivel, HolderLookup.Provider jogo) {
        switch (qual) {
            case "@livro" -> {
                ItemStack i = new ItemStack(Items.ENCHANTED_BOOK);
                ResourceKey<Enchantment> e = nivel >= 4 && SORTE.nextInt(4) == 0 ? Enchantments.MENDING : LIVROS.get(SORTE.nextInt(LIVROS.size()));
                int maior = jogo.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(e).value().getMaxLevel();
                Caminho.encantar(i, jogo, e, Math.max(1, maior - (nivel <= 2 ? 2 : nivel <= 4 ? 1 : 0)));
                return i;
            }
            case "@enfeite" -> {
                return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(ENFEITES.get(SORTE.nextInt(ENFEITES.size())) + "_armor_trim_smithing_template")));
            }
            case "@cabeca" -> {
                return new ItemStack(switch (chefe) {
                    case ROTTEN_KING -> Items.ZOMBIE_HEAD;
                    case STORM_ARCHER -> Items.SKELETON_SKULL;
                    case PHANTOM_SPIDER -> Items.CREEPER_HEAD;
                    case EXECUTIONER -> Items.WITHER_SKELETON_SKULL;
                    case WARLORD -> Items.PIGLIN_HEAD;
                    case WALKING_BOMB -> Items.CREEPER_HEAD;
                    default -> Items.AIR;      // nao existe: sorteia outro
                });
            }
            case "@tridente" -> {
                return unico(Items.TRIDENT, "trident", jogo, Enchantments.IMPALING, 7, Enchantments.LOYALTY, 4, Enchantments.CHANNELING, 1, Enchantments.UNBREAKING, 5);
            }
            case "@lanca" -> {
                return unico(Items.NETHERITE_SPEAR, "spear", jogo, Enchantments.SHARPNESS, 6, Enchantments.LUNGE, 4, Enchantments.LOOTING, 4, Enchantments.UNBREAKING, 5);
            }
            case "@maca" -> {
                return unico(Items.MACE, "mace", jogo, Enchantments.DENSITY, 6, Enchantments.WIND_BURST, 4, Enchantments.UNBREAKING, 5);
            }
            case "@cavalo" -> {
                return unico(Items.NETHERITE_HORSE_ARMOR, "horse_armor", jogo, Enchantments.PROTECTION, 5, Enchantments.FEATHER_FALLING, 5, Enchantments.SOUL_SPEED, 3);
            }
            default -> {
                // Salva como o comum, e a pessoa volta forte por meio minuto.
                ItemStack i = unico(Items.TOTEM_OF_UNDYING, "totem", jogo);
                i.set(DataComponents.DEATH_PROTECTION, new DeathProtection(List.of(new ClearAllStatusEffectsConsumeEffect(), new ApplyStatusEffectsConsumeEffect(List.of(
                        new MobEffectInstance(MobEffects.REGENERATION, 900, 2), new MobEffectInstance(MobEffects.ABSORPTION, 600, 3),
                        new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 1200, 0), new MobEffectInstance(MobEffects.STRENGTH, 600, 1),
                        new MobEffectInstance(MobEffects.RESISTANCE, 600, 1), new MobEffectInstance(MobEffects.SPEED, 600, 1))))));
                return i;
            }
        }
    }

    /** Encantamentos acima do que a mesa e a bigorna dao. Vem aos pares: qual, nivel. */
    @SuppressWarnings("unchecked")
    private static ItemStack unico(Item base, String nome, HolderLookup.Provider jogo, Object... encantos) {
        ItemStack i = new ItemStack(base);
        for (int n = 0; n < encantos.length; n += 2) Caminho.encantar(i, jogo, (ResourceKey<Enchantment>) encantos[n], (int) encantos[n + 1]);
        i.set(DataComponents.CUSTOM_NAME, Tela.pinta(Component.literal("✦ ").append(Component.translatable("titulos.unico." + nome)).append(" ✦"), ChatFormatting.LIGHT_PURPLE));
        i.set(DataComponents.LORE, new ItemLore(List.of(Tela.texto("titulos.unico", ChatFormatting.GRAY))));
        i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        return i;
    }

    private static List<JsonElement> escrever(List<ItemStack> itens, HolderLookup.Provider jogo) {
        List<JsonElement> escritos = new ArrayList<>();
        for (ItemStack i : itens) ItemStack.CODEC.encodeStart(RegistryOps.create(JsonOps.INSTANCE, jogo), i).result().ifPresent(escritos::add);
        return escritos;
    }

    static void segundo(MinecraftServer s) {
        for (ServerPlayer j : List.copyOf(s.getPlayerList().getPlayers())) {
            List<Ficha.Premio> meus = Ficha.de(j.getUUID()).premios;
            if (meus.isEmpty() || !j.isAlive() || j.isSpectator() || j.containerMenu != j.inventoryMenu) continue;
            Ficha.Premio p = meus.getFirst();
            var jogo = RegistryOps.create(JsonOps.INSTANCE, j.registryAccess());
            SimpleContainer caixa = new SimpleContainer(9);
            for (int n = 0; n < Math.min(9, p.itens().size()); n++) {
                caixa.setItem(n, ItemStack.CODEC.parse(jogo, p.itens().get(n)).result().orElse(ItemStack.EMPTY));
            }
            Component nome = Component.translatable("titulos.recompensas", Component.translatable("titulos.chefe." + p.chefe().toLowerCase(Locale.ROOT)), "" + p.nivel());
            if (j.openMenu(new SimpleMenuProvider((id, bolsa, quem) -> new Janela(id, bolsa, caixa, p), nome)).isEmpty()) continue;
            meus.removeFirst();
            Ficha.mudou();
            Ficha.gravar();
            j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 1, 1);
        }
    }

    /** Uma linha de bau. O que a pessoa nao pegar cai no chao quando ela fecha ou morre. */
    private static final class Janela extends ChestMenu {
        private final SimpleContainer caixa;
        private final Ficha.Premio premio;

        Janela(int id, Inventory bolsa, SimpleContainer caixa, Ficha.Premio premio) {
            super(MenuType.GENERIC_9x1, id, bolsa, caixa, 1);
            this.caixa = caixa;
            this.premio = premio;
        }

        @Override
        public void removed(Player quem) {
            super.removed(quem);
            List<ItemStack> sobrou = caixa.removeAllItems();
            if (sobrou.isEmpty()) return;
            if (quem instanceof ServerPlayer j && !j.hasDisconnected()) {
                for (ItemStack i : sobrou) j.drop(i, false, Prediction.SERVER_ONLY);
                return;
            }
            // Caiu do servidor com a janela aberta: abre de novo quando voltar.
            Ficha.de(quem.getUUID()).premios.add(new Ficha.Premio(premio.chefe(), premio.nivel(), escrever(sobrou, quem.registryAccess())));
            Ficha.mudou();
            Ficha.gravar();
        }
    }
}
