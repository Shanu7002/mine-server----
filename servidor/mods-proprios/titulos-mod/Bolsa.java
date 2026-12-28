package minhaserver.titulos;

import com.google.gson.JsonElement;
import com.mojang.serialization.JsonOps;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * O espaco de runas: /runes, ou o botao do mod botao-de-runas no inventario. Um lugar para cada tipo de runa, e todas
 * valem ao mesmo tempo. Fica na Ficha, fora do inventario: quem morre nao perde o que esta aqui.
 */
final class Bolsa {
    private static final int LUGARES = 9;
    private static final Map<UUID, SimpleContainer> ABERTAS = new HashMap<>();

    static SimpleContainer de(ServerPlayer j) {
        return ABERTAS.computeIfAbsent(j.getUUID(), id -> {
            Map<String, JsonElement> guardadas = Ficha.de(id).runas;
            var jogo = RegistryOps.create(JsonOps.INSTANCE, j.registryAccess());
            SimpleContainer c = new SimpleContainer(LUGARES) {
                @Override
                public void setChanged() {
                    super.setChanged();
                    guardadas.clear();
                    for (int n = 0; n < LUGARES; n++) {
                        String lugar = "" + n;
                        if (!getItem(n).isEmpty()) ItemStack.CODEC.encodeStart(jogo, getItem(n)).result().ifPresent(e -> guardadas.put(lugar, e));
                    }
                    Ficha.mudou();
                }
            };
            Map<String, JsonElement> antes = Map.copyOf(guardadas);
            for (int n = 0; n < LUGARES; n++) {
                JsonElement e = antes.get("" + n);
                if (e != null) c.getItems().set(n, ItemStack.CODEC.parse(jogo, e).result().orElse(ItemStack.EMPTY));
            }
            return c;
        });
    }

    static int abrir(ServerPlayer j) {
        j.openMenu(new SimpleMenuProvider((id, bolsa, quem) -> new Tela(id, bolsa, de(j)), Component.translatable("titulos.runas")));
        return 1;
    }

    static void sair(ServerPlayer j) {
        ABERTAS.remove(j.getUUID());
    }

    /** Uma linha de bau que so aceita runa, e so uma de cada tipo. */
    private static final class Tela extends AbstractContainerMenu {
        private final SimpleContainer runas;

        Tela(int id, Inventory bolsa, SimpleContainer runas) {
            super(MenuType.GENERIC_9x1, id);
            this.runas = runas;
            for (int n = 0; n < LUGARES; n++) addSlot(new Slot(runas, n, 8 + n * 18, 18) {
                @Override
                public boolean mayPlace(ItemStack i) {
                    Caminho c = Itens.runa(i);
                    if (c == null) return false;
                    for (int o = 0; o < LUGARES; o++) if (o != getContainerSlot() && Itens.runa(container.getItem(o)) == c) return false;
                    return true;
                }

                @Override
                public int getMaxStackSize() {
                    return 1;
                }
            });
            addStandardInventorySlots(bolsa, 8, 50);
        }

        @Override
        public ItemStack quickMoveStack(Player quem, int lugar) {
            Slot s = slots.get(lugar);
            if (!s.hasItem()) return ItemStack.EMPTY;
            ItemStack i = s.getItem(), antes = i.copy();
            if (lugar < LUGARES ? !moveItemStackTo(i, LUGARES, slots.size(), true) : !moveItemStackTo(i, 0, LUGARES, false)) return ItemStack.EMPTY;
            if (i.isEmpty()) s.setByPlayer(ItemStack.EMPTY);
            else s.setChanged();
            return antes;
        }

        @Override
        public boolean stillValid(Player quem) {
            return true;
        }

        /** O inventario e a Ficha sao gravados juntos, para uma queda do servidor nao duplicar nem sumir com nada. */
        @Override
        public void removed(Player quem) {
            super.removed(quem);
            runas.setChanged();
            Ficha.gravarAgora();
            if (quem instanceof ServerPlayer j) j.level().getServer().getPlayerList().saveAll();
        }
    }
}
