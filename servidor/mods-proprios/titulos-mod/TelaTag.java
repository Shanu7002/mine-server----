package minhaserver.titulos;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** /badge: escolhe o titulo ao lado do nick, a qualquer hora. So aparecem os conquistados, no nivel atual. */
final class TelaTag extends Tela {
    private final List<String> tags;

    private TelaTag(int id, Inventory inventario, ServerPlayer dono, List<String> tags) {
        super(id, inventario, tags.size(), dono);
        this.tags = tags;
        desenhar();
    }

    static void abrir(ServerPlayer j) {
        List<String> tags = new ArrayList<>();
        for (Caminho c : Caminho.values()) if (Titulos.etiqueta(j, c.name()) != null) tags.add(c.name());
        if (Titulos.etiqueta(j, Titulos.FORMIGA) != null) tags.add(Titulos.FORMIGA);
        tags.add("");
        j.openMenu(new SimpleMenuProvider((id, inventario, quem) -> new TelaTag(id, inventario, j, tags), Component.translatable("titulos.tag")));
    }

    @Override
    boolean clicou(int lugar) {
        if (lugar >= tags.size()) return false;
        Ficha.de(dono.getUUID()).tag = tags.get(lugar);
        Ficha.mudou();
        Titulos.mostrar(dono);
        return true;
    }

    @Override
    void desenhar() {
        for (int i = 0; i < tags.size(); i++) itens.setItem(i, item(tags.get(i)));
    }

    private ItemStack item(String tag) {
        Ficha f = Ficha.de(dono.getUUID());
        boolean esta = tag.equals(f.tag);
        List<Component> uso = List.of(esta ? texto("titulos.em_uso", ChatFormatting.GREEN) : texto("titulos.usar", ChatFormatting.YELLOW));
        for (Caminho c : Caminho.values()) {
            if (c.name().equals(tag)) return item(c.icone(f.nivel(c)), pinta(c.etiqueta(f.nivel(c)), c.cor), uso, esta);
        }
        return tag.isEmpty() ? item(Items.BARRIER, texto("titulos.sem_tag", ChatFormatting.WHITE), uso, false)
                : item(Items.SPIDER_EYE, puro("[Formiga]", ChatFormatting.DARK_RED), uso, esta);
    }
}
