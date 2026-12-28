package minhaserver.mercador;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/** Os setores no alto e, embaixo, tres trocas por linha: custo, seta e produto, como na tela do aldeao. */
public final class TelaMercador extends Screen {
    private static final int LARGURA = 296, ALTURA = 220, MARGEM = 12;
    private static final int ABA = 24;
    private static final int COLUNAS = 3, LARGURA_TROCA = 88, ALTURA_TROCA = 20, ESPACO = 4;
    private static final int NOME = 40, TROCAS = 52, RODAPE = 202;
    private static final int LARGURA_BARRA = 102, ALTURA_BARRA = 5;
    private static final int CINZA = 0xFF404040;
    private static final Identifier SETA = sprite("trade_arrow");
    private static final Identifier SEM_SETA = sprite("trade_arrow_out_of_stock");
    private static final Identifier BARRA_VAZIA = sprite("experience_bar_background");
    private static final Identifier BARRA_CHEIA = sprite("experience_bar_current");

    private final List<Button> trocas = new ArrayList<>();
    private Loja loja;
    private int setor;
    private int esquerda;
    private int topo;

    private TelaMercador(Loja loja) {
        super(Component.empty());
        this.loja = loja;
    }

    private static Identifier sprite(String nome) {
        return Identifier.withDefaultNamespace("container/villager/" + nome);
    }

    @Override
    protected void init() {
        esquerda = (width - LARGURA) / 2;
        topo = (height - ALTURA) / 2;
        for (int i = 0; i < loja.setores().size(); i++) {
            int este = i;
            Component nome = loja.setores().get(i).nome();
            Button aba = Button.builder(Component.empty(), b -> abrir(este))
                    .bounds(xDaAba(i), topo + MARGEM, ABA, ABA).tooltip(Tooltip.create(nome)).build();
            aba.active = i != setor;
            addRenderableWidget(aba);
        }
        trocas.clear();
        List<Loja.Oferta> ofertas = ofertas();
        for (int i = 0; i < ofertas.size(); i++) {
            int esta = i;
            Button.OnPress comprar = b -> ClientPlayNetworking.send(new Loja.Compra(setor, esta));
            Button troca = Button.builder(Component.empty(), comprar)
                    .bounds(xDaTroca(i), yDaTroca(i), LARGURA_TROCA, ALTURA_TROCA).build();
            troca.active = ofertas.get(i).aberta();
            trocas.add(addRenderableWidget(troca));
        }
    }

    private void abrir(int novo) {
        setor = novo;
        rebuildWidgets();
    }

    private List<Loja.Oferta> ofertas() {
        return loja.setores().get(setor).ofertas();
    }

    private int xDaAba(int i) {
        int livre = LARGURA - 2 * MARGEM - ABA;
        return esquerda + MARGEM + livre * i / (loja.setores().size() - 1);
    }

    private int xDaTroca(int i) {
        return esquerda + MARGEM + i % COLUNAS * (LARGURA_TROCA + ESPACO);
    }

    private int yDaTroca(int i) {
        return topo + TROCAS + i / COLUNAS * (ALTURA_TROCA + ESPACO);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor desenho, int x, int y, float parte) {
        super.extractBackground(desenho, x, y, parte);
        int direita = esquerda + LARGURA, base = topo + ALTURA;
        desenho.fill(esquerda, topo, direita, base, 0xFF000000);
        desenho.fill(esquerda + 1, topo + 1, direita - 1, base - 1, 0xFFFFFFFF);
        desenho.fill(esquerda + 3, topo + 3, direita - 1, base - 1, 0xFF555555);
        desenho.fill(esquerda + 3, topo + 3, direita - 3, base - 3, 0xFFC6C6C6);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor desenho, int x, int y, float parte) {
        super.extractRenderState(desenho, x, y, parte);
        for (int i = 0; i < loja.setores().size(); i++) {
            desenho.fakeItem(new ItemStack(loja.setores().get(i).icone()), xDaAba(i) + 4, topo + MARGEM + 4);
        }
        desenho.text(font, loja.setores().get(setor).nome(), esquerda + MARGEM, topo + NOME, CINZA, false);
        int xSaldo = esquerda + LARGURA - MARGEM - font.width(loja.saldo());
        desenho.text(font, loja.saldo(), xSaldo, topo + NOME, CINZA, false);
        for (int i = 0; i < trocas.size(); i++) desenharTroca(desenho, i, x, y);
        desenharRodape(desenho, x, y);
    }

    private void desenharTroca(GuiGraphicsExtractor desenho, int i, int x, int y) {
        Loja.Oferta oferta = ofertas().get(i);
        int xTroca = xDaTroca(i), yItem = yDaTroca(i) + 2;
        desenho.fakeItem(oferta.custo(), xTroca + 6, yItem);
        desenho.itemDecorations(font, oferta.custo(), xTroca + 6, yItem);
        Identifier seta = oferta.aberta() ? SETA : SEM_SETA;
        desenho.blitSprite(RenderPipelines.GUI_TEXTURED, seta, xTroca + 39, yItem + 3, 10, 9);
        desenho.fakeItem(oferta.produto(), xTroca + 66, yItem);
        desenho.itemDecorations(font, oferta.produto(), xTroca + 66, yItem);
        if (!trocas.get(i).isHoveredOrFocused()) return;
        List<Component> linhas = new ArrayList<>(getTooltipFromItem(minecraft, oferta.produto()));
        linhas.addAll(oferta.avisos());
        desenho.setComponentTooltipForNextFrame(font, linhas, x, y);
    }

    private void desenharRodape(GuiGraphicsExtractor desenho, int x, int y) {
        int xBarra = esquerda + LARGURA - MARGEM - LARGURA_BARRA, yBarra = topo + RODAPE + 2;
        desenho.text(font, loja.nivel(), xBarra - 6 - font.width(loja.nivel()), topo + RODAPE, CINZA, false);
        desenho.blitSprite(RenderPipelines.GUI_TEXTURED, BARRA_VAZIA, xBarra, yBarra, LARGURA_BARRA, ALTURA_BARRA);
        int cheia = (int) (LARGURA_BARRA * loja.progresso());
        if (cheia > 0) {
            desenho.blitSprite(RenderPipelines.GUI_TEXTURED, BARRA_CHEIA, LARGURA_BARRA, ALTURA_BARRA, 0, 0,
                    xBarra, yBarra, cheia, ALTURA_BARRA);
        }
        boolean emCima = x >= xBarra && x < xBarra + LARGURA_BARRA && y >= yBarra - 3 && y < yBarra + ALTURA_BARRA + 3;
        if (emCima) desenho.setTooltipForNextFrame(font, font.split(loja.proximo(), 220), x, y);
    }

    @Override
    public boolean keyPressed(KeyEvent tecla) {
        if (!minecraft.options.keyInventory.matches(tecla)) return super.keyPressed(tecla);
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    public static final class Registro implements ClientModInitializer {
        @Override
        public void onInitializeClient() {
            ClientPlayNetworking.registerGlobalReceiver(Loja.TIPO, (loja, contexto) -> {
                if (contexto.client().gui.screen() instanceof TelaMercador tela) {
                    tela.loja = loja;
                    tela.rebuildWidgets();
                } else {
                    contexto.client().gui.setScreen(new TelaMercador(loja));
                }
            });
        }
    }
}
