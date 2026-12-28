package minhaserver.titulos;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.AtlasSprite;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.network.protocol.common.ClientboundShowDialogPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;

/**
 * O guia do servidor: telas do proprio jogo, com imagem, texto e botoes que levam de uma pagina a outra.
 * Abre com /guide, no atril do lobby e no livro que cada um ganha ao entrar pela primeira vez.
 * Os textos ficam em data/titulos/lang, com chaves que comecam com titulos.guia.
 */
final class Guia {
    private static final String MARCA = "titulos_guia";
    private static final Ponto ATRIL = new Ponto(MARCA, Ficha::guiaDoLobby, Ficha::guiaDoLobby, Blocks.LECTERN,
            2, Guia::montar);
    private static final int LARGURA = 310;

    private record Assunto(String id, Item imagem) {}

    private static final List<Assunto> ASSUNTOS = List.of(new Assunto("start", Items.COMPASS), new Assunto("tasks", Items.NETHER_STAR),
            new Assunto("runes", Items.AMETHYST_SHARD), new Assunto("bosses", Items.WITHER_SKELETON_SKULL), new Assunto("rewards", Items.CHEST),
            new Assunto("lobby", Items.LODESTONE), new Assunto("badge", Items.NAME_TAG), new Assunto("death", Items.SKELETON_SKULL), new Assunto("commands", Items.COMMAND_BLOCK));

    static void ligar() {
        CommandRegistrationCallback.EVENT.register((comandos, registros, ambiente) -> comandos.register(Commands.literal("guide")
                .executes(c -> abrir(c.getSource().getPlayerOrException(), "home"))
                .then(Commands.literal("set").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> marcar(c.getSource().getPlayerOrException())))
                .then(Commands.literal("unset").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS)).executes(c -> desmarcar(c.getSource())))
                .then(Commands.literal("book").executes(c -> livro(c.getSource().getPlayerOrException())))
                .then(Commands.argument("page", StringArgumentType.word()).executes(c -> abrir(c.getSource().getPlayerOrException(), StringArgumentType.getString(c, "page"))))));
        ServerPlayConnectionEvents.JOIN.register((conexao, envia, s) -> {
            conexao.player.sendSystemMessage(Component.translatable("titulos.boas_vindas", conexao.player.getName(),
                Component.literal("/guide").withStyle(ChatFormatting.AQUA), Component.literal("/tasks").withStyle(ChatFormatting.AQUA),
                Component.literal("/runes").withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GOLD));
            Ficha f = Ficha.de(conexao.player.getUUID());
            if (f.guia) return;
            f.guia = true;
            Ficha.mudou();
            conexao.player.getInventory().placeItemBackInInventory(fazer(), Prediction.SERVER_ONLY);
        });
        UseItemCallback.EVENT.register((quem, mundo, mao) -> {
            if (!(quem instanceof ServerPlayer j) || !ehLivro(j.getItemInHand(mao))) return InteractionResult.PASS;
            abrir(j, "home");
            return InteractionResult.SUCCESS_SERVER;
        });
        ATRIL.ligar(jogador -> abrir(jogador, "home"));
    }

    // ---- paginas

    private static int abrir(ServerPlayer j, String pagina) {
        List<DialogBody> corpo = new ArrayList<>();
        List<ActionButton> botoes = new ArrayList<>();
        MutableComponent titulo;
        int colunas = 2;
        Chefe chefe = achar(Chefe.values(), pagina, "boss_");
        Caminho tarefa = achar(Caminho.values(), pagina, "task_");
        if (pagina.equals("close")) {
            j.connection.send(ClientboundClearDialogPacket.INSTANCE);
            return 1;
        } else if (chefe != null) {
            titulo = chefe.nome();
            imagem(corpo, cabeca(j, chefe), chefe.nome().withStyle(ChatFormatting.RED, ChatFormatting.BOLD));
            texto(corpo, Component.translatable("titulos.guia.vida", Invasor.vidas()).withStyle(ChatFormatting.GOLD));
            texto(corpo, Component.translatable("titulos.guia.chefe." + baixo(chefe)));
            texto(corpo, Component.translatable("titulos.guia.vencer", Component.translatable("titulos.guia.chefe." + baixo(chefe) + ".dica").withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.GREEN));
            vizinhos(botoes, Chefe.values(), chefe, "boss_");
            botoes.add(botao(Component.translatable("titulos.guia.todos_chefes"), "bosses"));
        } else if (tarefa != null) {
            titulo = Component.translatable(tarefa.chave());
            imagem(corpo, Itens.fazer(j, tarefa, 1), Component.translatable(tarefa.chave()).withStyle(tarefa.cor, ChatFormatting.BOLD));
            texto(corpo, Component.translatable(tarefa.chave() + ".tarefa"));
            Locale idioma = Locale.forLanguageTag(j.clientInformation().language().replace('_', '-'));
            MutableComponent metas = Component.empty();
            for (int n = 1; n <= Caminho.NIVEIS; n++) {
                metas.append(n > 1 ? "\n" : "").append(Component.literal(Caminho.romano(n) + "  ").withStyle(ChatFormatting.GOLD))
                        .append(Component.translatable(tarefa.chave() + ".meta", String.format(idioma, "%,d", tarefa.metas[n - 1])));
            }
            texto(corpo, metas);
            vizinhos(botoes, Caminho.values(), tarefa, "task_");
            botoes.add(botao(Component.translatable("titulos.guia.todas_tarefas"), "tasks"));
        } else {
            Assunto a = ASSUNTOS.stream().filter(x -> x.id.equals(pagina)).findFirst().orElse(null);
            String chave = "titulos.guia." + (a == null ? "home" : a.id);
            titulo = Component.translatable(chave);
            imagem(corpo, a == null ? new ItemStack(Items.WRITTEN_BOOK) : new ItemStack(a.imagem), Component.translatable(chave).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
            texto(corpo, Component.translatable(chave + ".texto"));
            if (a == null) {
                for (Assunto x : ASSUNTOS) botoes.add(botao(icone(x.imagem).append(" ").append(Component.translatable("titulos.guia." + x.id)), x.id));
            } else if (a.id.equals("bosses")) {
                for (Chefe t : Chefe.values()) botoes.add(botao(icone(t.ovo()).append(" ").append(t.nome()), "boss_" + baixo(t)));
            } else if (a.id.equals("tasks")) {
                colunas = 3;
                for (Caminho c : Caminho.values()) botoes.add(botao(Component.translatable(c.chave()).withStyle(c.cor), "task_" + baixo(c), 100));
            }
        }
        if (!pagina.equals("home")) botoes.add(botao(Component.translatable("titulos.guia.inicio"), "home"));
        CommonDialogData dados = new CommonDialogData(titulo, Optional.empty(), true, false, DialogAction.NONE, corpo, List.of());
        ActionButton sair = botao(Component.translatable("titulos.guia.fechar"), "close");
        j.connection.send(new ClientboundShowDialogPacket(Holder.direct(new MultiActionDialog(dados, botoes, Optional.of(sair), colunas))));
        j.level().playSound(null, j.getX(), j.getY(), j.getZ(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 0.6f, 1);
        return 1;
    }

    private static String baixo(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    private static <T extends Enum<T>> T achar(T[] todos, String pagina, String comeco) {
        for (T t : todos) if (pagina.equals(comeco + baixo(t))) return t;
        return null;
    }

    private static <T extends Enum<T>> void vizinhos(List<ActionButton> botoes, T[] todos, T este, String comeco) {
        int n = todos.length, i = este.ordinal();
        botoes.add(botao(Component.literal("« ").append(Component.translatable("titulos.guia.anterior")), comeco + baixo(todos[(i + n - 1) % n])));
        botoes.add(botao(Component.translatable("titulos.guia.proximo").append(" »"), comeco + baixo(todos[(i + 1) % n])));
    }

    private static ActionButton botao(Component nome, String pagina) {
        return botao(nome, pagina, 150);
    }

    private static ActionButton botao(Component nome, String pagina, int largura) {
        return new ActionButton(new CommonButtonData(nome, largura), Optional.of(new StaticAction(new ClickEvent.RunCommand("/guide " + pagina))));
    }

    private static void texto(List<DialogBody> corpo, Component t) {
        corpo.add(new PlainMessage(t, LARGURA));
    }

    private static void imagem(List<DialogBody> corpo, ItemStack i, Component nome) {
        corpo.add(new ItemBody(ItemStackTemplate.fromNonEmptyStack(i), Optional.of(new PlainMessage(nome, 200)), false, false, 16, 16));
    }

    /** O desenho do item no meio do texto. */
    private static MutableComponent icone(Item i) {
        String nome = BuiltInRegistries.ITEM.getKey(i).getPath();
        // Estes nao tem desenho chapado: vai um parecido.
        if (i == Items.COMPASS) nome = "compass_00";
        else if (i == Items.WITHER_SKELETON_SKULL) nome = "wither_skeleton_spawn_egg";
        else if (i == Items.SKELETON_SKULL) nome = "bone";
        else if (i == Items.CHEST) nome = "chest_minecart";
        else if (i == Items.LODESTONE) nome = "ender_eye";
        else if (i == Items.COMMAND_BLOCK) nome = "writable_book";
        return Component.object(new AtlasSprite(Identifier.withDefaultNamespace("items"), Identifier.withDefaultNamespace("item/" + nome)));
    }

    /** A cabeca do bicho. O jogo so tem algumas prontas: outras usam o rosto dele numa cabeca de jogador, e o resto vai no ovo. */
    private static ItemStack cabeca(ServerPlayer j, Chefe t) {
        if (t.cabeca != Items.AIR) return new ItemStack(t.cabeca);
        if (t.rosto == null) return new ItemStack(t.ovo());
        ItemStack i = new ItemStack(Items.PLAYER_HEAD);
        JsonObject o = new JsonObject();
        o.addProperty("texture", "minecraft:entity/" + t.rosto);
        ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, o).ifSuccess(p -> i.set(DataComponents.PROFILE, p));
        return i.has(DataComponents.PROFILE) ? i : new ItemStack(t.ovo());
    }

    // ---- livro

    private static ItemStack fazer() {
        ItemStack i = new ItemStack(Items.POISONOUS_POTATO);
        Itens.disfarcar(i, Items.WRITTEN_BOOK);
        i.set(DataComponents.CUSTOM_NAME, Component.translatable("titulos.guia.home").withStyle(e -> e.withColor(ChatFormatting.GOLD).withItalic(false)));
        i.set(DataComponents.LORE, new ItemLore(List.of(Tela.texto("titulos.guia.livro", ChatFormatting.GRAY))));
        CompoundTag c = new CompoundTag();
        c.putBoolean(MARCA, true);
        i.set(DataComponents.CUSTOM_DATA, CustomData.of(c));
        return i;
    }

    private static boolean ehLivro(ItemStack i) {
        CustomData d = i.isEmpty() ? null : i.get(DataComponents.CUSTOM_DATA);
        return d != null && d.copyTag().contains(MARCA);
    }

    /** Quem perdeu pega outro. Quem ja tem um nao ganha mais. */
    private static int livro(ServerPlayer j) {
        if (!j.getInventory().contains(Guia::ehLivro)) j.getInventory().placeItemBackInInventory(fazer(), Prediction.SERVER_ONLY);
        return 1;
    }

    // ---- atril do lobby

    private static int marcar(ServerPlayer j) {
        // Virado para quem marcou.
        ATRIL.marcar(j, Blocks.LECTERN.defaultBlockState().setValue(LecternBlock.FACING, j.getDirection().getOpposite()));
        j.sendSystemMessage(Component.translatable("titulos.guia.posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private static int desmarcar(CommandSourceStack c) {
        if (Ficha.guiaDoLobby() == null) {
            c.sendFailure(Component.translatable("titulos.guia.sem_atril"));
            return 0;
        }
        ATRIL.tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.guia.tirado"), false);
        return 1;
    }

    static void segundo(MinecraftServer s) {
        ATRIL.segundo(s);
    }

    private static void montar(ServerLevel mundo, BlockPos onde) {
        ATRIL.criar(mundo, onde, 1.7, "text_display", "billboard:\"center\",text:[{translate:\"titulos.guia.home\","
                + "color:\"gold\",bold:true},\"\\n\",{translate:\"titulos.altar_dica\",color:\"gray\"}]");
        ATRIL.criar(mundo, onde, -0.05, "interaction", "width:1.15f,height:1.5f,response:true");
    }
}
