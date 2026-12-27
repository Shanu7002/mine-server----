package minhaserver.titulos;

import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;

/** Um bau de mentira, com as linhas que precisar: nada entra nem sai dele, e cada clique vira uma acao. */
abstract class Tela extends ChestMenu {
    private static final List<MenuType<?>> TIPOS = List.of(MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3,
            MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6);

    final SimpleContainer itens;
    final ServerPlayer dono;

    /** Tem as linhas certas para essa quantidade de itens. */
    Tela(int id, Inventory inventario, int quantos, ServerPlayer dono) {
        this(id, inventario, new SimpleContainer((quantos + 8) / 9 * 9), dono);
    }

    private Tela(int id, Inventory inventario, SimpleContainer itens, ServerPlayer dono) {
        super(TIPOS.get(itens.getContainerSize() / 9 - 1), id, inventario, itens, itens.getContainerSize() / 9);
        this.itens = itens;
        this.dono = dono;
    }

    abstract void desenhar();

    /** Devolve se o clique fez alguma coisa. */
    abstract boolean clicou(int lugar);

    @Override
    public void clicked(int lugar, int botao, ContainerInput jeito, Player quem) {
        if (jeito == ContainerInput.PICKUP && lugar >= 0 && lugar < itens.getContainerSize() && clicou(lugar)) {
            dono.level().playSound(null, dono.getX(), dono.getY(), dono.getZ(), SoundEvents.UI_BUTTON_CLICK, SoundSource.PLAYERS, 0.3f, 1);
        }
        desenhar();
        // O jogo da pessoa ja mexeu nos itens por conta propria: manda tudo de volta como estava.
        sendAllDataToRemote();
        dono.inventoryMenu.sendAllDataToRemote();
    }

    @Override
    public ItemStack quickMoveStack(Player quem, int lugar) {
        return ItemStack.EMPTY;
    }

    static ItemStack item(Item qual, Component nome, List<Component> linhas, boolean brilha) {
        ItemStack i = new ItemStack(qual);
        i.set(DataComponents.CUSTOM_NAME, nome);
        i.set(DataComponents.LORE, new ItemLore(linhas));
        i.set(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        i.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, brilha);
        return i;
    }

    static MutableComponent texto(String chave, ChatFormatting cor, Object... partes) {
        return pinta(Component.translatable(chave, partes), cor);
    }

    static MutableComponent puro(String t, ChatFormatting cor) {
        return pinta(Component.literal(t), cor);
    }

    static MutableComponent pinta(MutableComponent t, ChatFormatting cor) {
        return t.withStyle(e -> e.withColor(cor).withItalic(false));
    }
}
