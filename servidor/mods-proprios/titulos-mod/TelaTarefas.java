package minhaserver.titulos;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** /tasks: os caminhos com os niveis e o progresso. Aberta pelo altar, tambem entrega as recompensas. */
final class TelaTarefas extends Tela {
    private static final int BARRA = 20;
    private final boolean noAltar;

    private TelaTarefas(int id, Inventory inventario, ServerPlayer dono, boolean noAltar) {
        super(id, inventario, Caminho.values().length, dono);
        this.noAltar = noAltar;
        desenhar();
    }

    static void abrir(ServerPlayer j, boolean noAltar) {
        j.openMenu(new SimpleMenuProvider((id, inventario, quem) -> new TelaTarefas(id, inventario, j, noAltar), Component.translatable("titulos.tarefas")));
    }

    @Override
    public boolean stillValid(Player quem) {
        return !noAltar || Altar.perto(dono);
    }

    @Override
    boolean clicou(int lugar) {
        if (lugar >= Caminho.values().length || !noAltar || !Altar.perto(dono)) return false;
        Caminho c = Caminho.values()[lugar];
        if (!falta(Ficha.de(dono.getUUID()), c)) return false;
        Itens.entregar(dono, c);
        return true;
    }

    private static boolean falta(Ficha f, Caminho c) {
        return f.nivel(c) > f.pego(c);
    }

    @Override
    void desenhar() {
        Ficha f = Ficha.de(dono.getUUID());
        for (Caminho c : Caminho.values()) itens.setItem(c.ordinal(), item(c, f));
    }

    private ItemStack item(Caminho c, Ficha f) {
        Locale idioma = Locale.forLanguageTag(dono.clientInformation().language().replace('_', '-'));
        int nivel = f.nivel(c);
        double feito = c.feito(dono, f);
        List<Component> linhas = new ArrayList<>();
        linhas.add(texto(c.chave() + ".tarefa", ChatFormatting.WHITE));
        linhas.add(Component.empty());
        for (int n = 1; n <= Caminho.NIVEIS; n++) {
            ChatFormatting cor = n <= nivel ? ChatFormatting.GREEN : n == nivel + 1 ? ChatFormatting.YELLOW : ChatFormatting.DARK_GRAY;
            linhas.add(puro((n <= nivel ? "✔ " : n == nivel + 1 ? "▶ " : "   ") + Caminho.romano(n) + "  ", cor)
                    .append(texto(c.chave() + ".meta", cor, String.format(idioma, "%,d", c.metas[n - 1])))
                    .append(": ").append(texto(c.chave() + ".premio." + n, n <= nivel + 1 ? ChatFormatting.WHITE : ChatFormatting.DARK_GRAY)));
        }
        linhas.add(Component.empty());
        if (nivel == Caminho.NIVEIS) {
            linhas.add(texto("titulos.maximo", ChatFormatting.GOLD));
        } else {
            int meta = c.metas[nivel];
            double parte = Math.min(1, feito / meta);
            int cheio = (int) (BARRA * parte);
            linhas.add(puro("|".repeat(cheio), ChatFormatting.GREEN).append(puro("|".repeat(BARRA - cheio), ChatFormatting.DARK_GRAY))
                    .append("  ").append(texto("titulos.progresso", ChatFormatting.YELLOW, "" + (int) (100 * parte), c.nome(nivel + 1))));
            // Horas com uma casa. Sempre arredonda para baixo, para nao mostrar a meta antes da hora.
            String quanto = c == Caminho.IMMORTAL ? String.format(idioma, "%.1f", Math.floor(feito * 10) / 10) : String.format(idioma, "%,d", (long) feito);
            linhas.add(puro(quanto + " / " + String.format(idioma, "%,d", meta), ChatFormatting.GRAY));
        }
        linhas.add(Component.empty());
        if (nivel > 0) linhas.add(f.pego(c) == 0 ? texto("titulos.nada_pego", ChatFormatting.GRAY)
                : texto("titulos.pego", ChatFormatting.GRAY, Caminho.romano(f.pego(c)), Caminho.romano(nivel)));
        linhas.add(estado(c, f));
        return item(c.icone(nivel), pinta(c.nome(nivel), c.cor), linhas, falta(f, c));
    }

    private Component estado(Caminho c, Ficha f) {
        if (f.nivel(c) == 0) return texto("titulos.sem_nivel", ChatFormatting.DARK_GRAY);
        if (!falta(f, c)) return texto("titulos.tudo_pego", ChatFormatting.GREEN);
        return texto(noAltar ? "titulos.pegar" : "titulos.no_altar", ChatFormatting.YELLOW);
    }
}
