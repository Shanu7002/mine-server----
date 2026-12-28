package minhaserver.titulos;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;

/**
 * As recompensas. Toda recompensa e um item: ferramenta, armadura ou runa, que da o efeito a quem estiver com ela
 * no inventario ou no espaco de runas (Bolsa). Nenhuma tem dono: da para dar, emprestar, guardar e perder. Cada nivel e entregue uma vez so,
 * entao nao ha como tirar o mesmo item de novo. Runas iguais nao somam: vale a de maior nivel.
 */
final class Itens {
    private static final String MARCA = "titulos";

    /** O que o servidor precisa saber do item: de que caminho e, e o nivel. */
    private static CompoundTag marca(ItemStack i) {
        CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
        return d == null ? null : d.copyTag().getCompound(MARCA).orElse(null);
    }

    private static void marcar(ItemStack i, Caminho c, int nivel, long salvou) {
        CompoundTag t = new CompoundTag(), dentro = new CompoundTag();
        dentro.putString("caminho", c.name());
        dentro.putInt("nivel", nivel);
        if (salvou > 0) dentro.putLong("salvou", salvou);
        t.put(MARCA, dentro);
        i.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }

    /** Nivel deste item, se for a recompensa deste caminho. Senao, 0. */
    static int nivel(ItemStack i, Caminho c) {
        CompoundTag t = marca(i);
        return t != null && c.name().equals(t.getStringOr("caminho", "")) ? Math.clamp(t.getIntOr("nivel", 0), 0, Caminho.NIVEIS) : 0;
    }

    /** Nivel da melhor runa de cada caminho que a pessoa carrega, na ordem dos caminhos. */
    static int[] runas(ServerPlayer j) {
        int[] tem = new int[Caminho.values().length];
        for (Container onde : List.of(j.getInventory(), Bolsa.de(j))) {
            for (int n = 0; n < onde.getContainerSize(); n++) {
                Caminho c = runa(onde.getItem(n));
                if (c != null) tem[c.ordinal()] = Math.max(tem[c.ordinal()], nivel(onde.getItem(n), c));
            }
        }
        return tem;
    }

    /** De que caminho e esta runa, ou null se nao for uma. */
    static Caminho runa(ItemStack i) {
        if (marca(i) != null) for (Caminho c : Caminho.values()) if (!c.temItem() && nivel(i, c) > 0) return c;
        return null;
    }

    static int runa(ServerPlayer j, Caminho c) {
        return runas(j)[c.ordinal()];
    }

    /** Gasta a melhor runa de Imortal que ja descansou. Devolve quantas horas ela descansa agora, ou 0 se nao tinha. */
    static int gastarImortal(ServerPlayer j, int[] horas) {
        long agora = System.currentTimeMillis();
        ItemStack melhor = ItemStack.EMPTY;
        int nivel = 0;
        for (Container onde : List.of(j.getInventory(), Bolsa.de(j))) {
            for (int n = 0; n < onde.getContainerSize(); n++) {
                ItemStack i = onde.getItem(n);
                int este = nivel(i, Caminho.IMMORTAL);
                if (este <= nivel || horas[este - 1] == 0 || agora - marca(i).getLongOr("salvou", 0) < horas[este - 1] * 3_600_000L) continue;
                melhor = i;
                nivel = este;
            }
        }
        if (nivel == 0) return 0;
        marcar(melhor, Caminho.IMMORTAL, nivel, agora);
        Bolsa.de(j).setChanged();
        return horas[nivel - 1];
    }

    // ---- fazer e entregar

    static ItemStack fazer(ServerPlayer j, Caminho c, int nivel) {
        ItemStack i = c.temItem() ? c.item(nivel, j.registryAccess()) : runa(c, nivel);
        MutableComponent nome = c.temItem() ? c.nome(nivel) : Component.translatable(c.chave() + ".runa").append(" " + Caminho.romano(nivel));
        i.set(DataComponents.CUSTOM_NAME, Component.literal("✦ ").append(nome).append(" ✦").withStyle(e -> e.withColor(c.cor).withItalic(false)));
        marcar(i, c, nivel, 0);
        return i;
    }

    /** Para itens nossos feitos de batata venenosa, que nenhuma receita usa: nao se come e parece outro item. */
    static void disfarcar(ItemStack batata, Item aparencia) {
        batata.remove(DataComponents.FOOD);
        batata.remove(DataComponents.CONSUMABLE);
        batata.set(DataComponents.ITEM_MODEL, aparencia.components().get(DataComponents.ITEM_MODEL));
        batata.set(DataComponents.MAX_STACK_SIZE, 1);
    }

    private static ItemStack runa(Caminho c, int nivel) {
        ItemStack i = new ItemStack(Items.POISONOUS_POTATO);
        disfarcar(i, c.icone(nivel));
        i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
        List<Component> linhas = new ArrayList<>();
        for (int n = c == Caminho.MERCHANT ? 1 : nivel; n <= nivel; n++) linhas.add(Tela.texto(c.chave() + ".premio." + n, ChatFormatting.WHITE));
        linhas.add(Tela.texto("titulos.runa_dica", ChatFormatting.GRAY));
        i.set(DataComponents.LORE, new ItemLore(linhas));
        return i;
    }

    /** Entrega cada nivel alcancado que ainda nao foi retirado, um item por nivel. */
    static void entregar(ServerPlayer j, Caminho c) {
        Ficha f = Ficha.de(j.getUUID());
        int foguetes = 0, antes = f.pego(c), nivel = f.nivel(c);
        f.pegos.put(c.name(), nivel);
        for (int n = nivel; n > antes; n--) {
            ItemStack novo = fazer(j, c, n);
            var veste = novo.get(DataComponents.EQUIPPABLE);
            if (veste != null && veste.slot().isArmor() && j.getItemBySlot(veste.slot()).isEmpty()) j.setItemSlot(veste.slot(), novo);
            else j.getInventory().placeItemBackInInventory(novo, Prediction.SERVER_ONLY);
            foguetes += c.foguetes(n);
        }
        for (; foguetes > 0; foguetes -= 64) j.getInventory().placeItemBackInInventory(new ItemStack(Items.FIREWORK_ROCKET, Math.min(64, foguetes)), Prediction.SERVER_ONLY);
        // Os dois juntos: se o servidor cair agora, o item nao some nem sai de novo.
        Ficha.mudou();
        Ficha.gravarAgora();
        j.level().getServer().getPlayerList().saveAll();
    }
}
