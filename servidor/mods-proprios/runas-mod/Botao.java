package minhaserver.runas;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.ImageButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.WidgetSprites;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/**
 * Um botao no inventario, ao lado do livro de receitas, que abre o espaco de runas do servidor (/runes).
 * So aparece em servidor que tem esse comando. Um erro aqui nunca derruba o jogo: no pior caso, o botao nao aparece.
 */
public final class Botao implements ClientModInitializer {
    private static final WidgetSprites IMAGENS = new WidgetSprites(
            Identifier.fromNamespaceAndPath("botao-de-runas", "botao"), Identifier.fromNamespaceAndPath("botao-de-runas", "botao_em_cima"));

    @Override
    public void onInitializeClient() {
        ScreenEvents.AFTER_INIT.register((jogo, tela, largura, altura) -> {
            try {
                if (tela instanceof InventoryScreen) por(jogo, tela);
            } catch (Throwable e) {
                System.err.println("[Botao de runas] " + e);
            }
        });
    }

    private static void por(Minecraft jogo, Screen tela) {
        if (jogo.getConnection() == null || jogo.getConnection().getCommands().getRoot().getChild("runes") == null) return;
        AbstractWidget livro = Screens.getWidgets(tela).stream().filter(w -> w instanceof ImageButton).findFirst().orElse(null);
        if (livro == null) return;
        ImageButton botao = new ImageButton(livro.getX() + 22, livro.getY(), 20, 18, IMAGENS, b -> {
            // Com um item preso no mouse, ele ficaria perdido entre uma tela e outra.
            if (jogo.player != null && jogo.player.inventoryMenu.getCarried().isEmpty()) jogo.getConnection().sendCommand("runes");
        }, Component.translatable("botao-de-runas.abrir"));
        botao.setTooltip(Tooltip.create(Component.translatable("botao-de-runas.abrir")));
        Screens.getWidgets(tela).add(botao);
        // O livro anda para o lado quando as receitas abrem: o botao vai junto.
        ScreenEvents.beforeExtract(tela).register((t, desenho, x, y, parte) -> botao.setPosition(livro.getX() + 22, livro.getY()));
    }
}
