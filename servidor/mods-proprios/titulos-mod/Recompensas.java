package minhaserver.titulos;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.HolderLookup;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** O que cada chefe de evento deixa: sempre o item dele, no primeiro lugar, e alguns sorteados. Cada pessoa tem os seus. */
final class Recompensas {
    private record Chance(Item item, int porcento, int de, int ate) {}

    private static final int MINIMO = 2;       // sorteados, alem do item do chefe
    private static final List<List<Chance>> SORTEIO = List.of(
            List.of(new Chance(Items.IRON_INGOT, 80, 8, 24), new Chance(Items.EMERALD, 60, 3, 10), new Chance(Items.GOLD_INGOT, 50, 4, 12),
                    new Chance(Items.DIAMOND, 40, 1, 3), new Chance(Items.GOLDEN_APPLE, 20, 1, 1)),
            List.of(new Chance(Items.EMERALD, 70, 6, 16), new Chance(Items.DIAMOND, 60, 2, 5), new Chance(Items.GOLDEN_APPLE, 45, 1, 2),
                    new Chance(Items.ENDER_PEARL, 40, 2, 6), new Chance(Items.EXPERIENCE_BOTTLE, 40, 8, 16)),
            List.of(new Chance(Items.DIAMOND, 80, 4, 10), new Chance(Items.EMERALD_BLOCK, 50, 1, 3), new Chance(Items.GOLDEN_APPLE, 60, 2, 4),
                    new Chance(Items.NETHERITE_SCRAP, 35, 1, 2), new Chance(Items.SHULKER_SHELL, 25, 1, 2)),
            List.of(new Chance(Items.DIAMOND, 90, 8, 18), new Chance(Items.EMERALD_BLOCK, 60, 2, 6), new Chance(Items.NETHERITE_SCRAP, 70, 2, 4),
                    new Chance(Items.SHULKER_SHELL, 35, 1, 3), new Chance(Items.ENCHANTED_GOLDEN_APPLE, 35, 1, 1), new Chance(Items.WITHER_SKELETON_SKULL, 25, 1, 1)),
            List.of(new Chance(Items.DIAMOND_BLOCK, 80, 2, 5), new Chance(Items.EMERALD_BLOCK, 70, 5, 12), new Chance(Items.NETHERITE_INGOT, 70, 1, 3),
                    new Chance(Items.ENCHANTED_GOLDEN_APPLE, 60, 1, 3), new Chance(Items.TOTEM_OF_UNDYING, 45, 1, 1), new Chance(Items.NETHER_STAR, 25, 1, 1)));
    private static final Random SORTE = new Random();

    /** Guarda o premio na ficha. A janela abre no proximo segundo em que a pessoa estiver viva e sem outra tela. */
    static void sortear(MinecraftServer s, UUID quem, Invasor.Tipo chefe, int nivel) {
        List<Chance> todas = new ArrayList<>(SORTEIO.get(nivel - 1));
        Collections.shuffle(todas, SORTE);
        List<ItemStack> itens = new ArrayList<>();
        itens.add(Reliquia.fazer(chefe, nivel, s.registryAccess()));
        for (int n = 0; n < todas.size(); n++) {
            Chance c = todas.get(n);
            boolean precisa = itens.size() - 1 + todas.size() - n <= MINIMO;
            if (precisa || SORTE.nextInt(100) < c.porcento) itens.add(new ItemStack(c.item, c.de + SORTE.nextInt(c.ate - c.de + 1)));
        }
        Ficha.de(quem).premios.add(new Ficha.Premio(chefe.name(), nivel, escrever(itens, s.registryAccess())));
        Ficha.mudou();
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
