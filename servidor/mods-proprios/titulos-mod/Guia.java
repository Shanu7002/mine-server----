package minhaserver.titulos;

import com.google.gson.JsonObject;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.serialization.JsonOps;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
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
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/**
 * O guia do servidor: telas do proprio jogo, com imagem, texto e botoes que levam de uma pagina a outra.
 * Abre com /guide, no atril do lobby e no livro que cada um ganha ao entrar pela primeira vez.
 * Os textos ficam em data/titulos/lang, com chaves que comecam com titulos.guia.
 */
final class Guia {
    private static final String MARCA = "titulos_guia";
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
        // Antes da protecao do lobby, como no altar.
        Identifier cedo = Identifier.fromNamespaceAndPath("titulos", "cedo");
        UseBlockCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseBlockCallback.EVENT.register(cedo, (quem, mundo, mao, alvo) ->
                quem instanceof ServerPlayer j && aqui(j.level(), alvo.getBlockPos(), 0) ? tocar(j, mao) : InteractionResult.PASS);
        UseEntityCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(cedo, (quem, mundo, mao, alvo, onde) ->
                quem instanceof ServerPlayer j && alvo.entityTags().contains(MARCA) ? tocar(j, mao) : InteractionResult.PASS);
        ServerEntityEvents.ENTITY_LOAD.register((e, mundo) -> {
            if (e.entityTags().contains(MARCA) && !aqui(mundo, e.blockPosition(), 3)) mundo.getServer().execute(e::discard);
        });
    }

    // ---- paginas

    private static int abrir(ServerPlayer j, String pagina) {
        List<DialogBody> corpo = new ArrayList<>();
        List<ActionButton> botoes = new ArrayList<>();
        MutableComponent titulo;
        int colunas = 2;
        Invasor.Tipo chefe = achar(Invasor.Tipo.values(), pagina, "boss_");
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
            vizinhos(botoes, Invasor.Tipo.values(), chefe, "boss_");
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
                for (Invasor.Tipo t : Invasor.Tipo.values()) botoes.add(botao(icone(ovo(t)).append(" ").append(t.nome()), "boss_" + baixo(t)));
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

    private static Item ovo(Invasor.Tipo t) {
        return switch (t) {
            case ROTTEN_KING -> Items.ZOMBIE_SPAWN_EGG;
            case STORM_ARCHER -> Items.SKELETON_SPAWN_EGG;
            case PHANTOM_SPIDER -> Items.SPIDER_SPAWN_EGG;
            case EXECUTIONER -> Items.WITHER_SKELETON_SPAWN_EGG;
            case WARLORD -> Items.VINDICATOR_SPAWN_EGG;
            case INVOKER -> Items.EVOKER_SPAWN_EGG;
            case EMBER_TYRANT -> Items.BLAZE_SPAWN_EGG;
            case IRON_COLOSSUS -> Items.IRON_GOLEM_SPAWN_EGG;
            case PLAGUE_WITCH -> Items.WITCH_SPAWN_EGG;
            case WAR_BEAR -> Items.POLAR_BEAR_SPAWN_EGG;
            case FROST_LORD -> Items.STRAY_SPAWN_EGG;
            case DROWNED_CAPTAIN -> Items.DROWNED_SPAWN_EGG;
            case WALKING_BOMB -> Items.CREEPER_SPAWN_EGG;
            case MIRROR_MASTER -> Items.ENDER_EYE;
            case GELATIN_KING -> Items.SLIME_SPAWN_EGG;
            case SAND_PHARAOH -> Items.HUSK_SPAWN_EGG;
        };
    }

    /** A cabeca do bicho. O jogo so tem algumas prontas: outras usam o rosto dele numa cabeca de jogador, e o resto vai no ovo. */
    private static ItemStack cabeca(ServerPlayer j, Invasor.Tipo t) {
        String rosto = switch (t) {
            case WARLORD -> "illager/vindicator";
            case INVOKER -> "illager/evoker";
            case MIRROR_MASTER -> "illager/illusioner";
            case DROWNED_CAPTAIN -> "zombie/drowned";
            case SAND_PHARAOH -> "zombie/husk";
            default -> null;
        };
        if (rosto == null) {
            return new ItemStack(switch (t) {
                case ROTTEN_KING -> Items.ZOMBIE_HEAD;
                case STORM_ARCHER -> Items.SKELETON_SKULL;
                case EXECUTIONER -> Items.WITHER_SKELETON_SKULL;
                case WALKING_BOMB -> Items.CREEPER_HEAD;
                default -> ovo(t);
            });
        }
        ItemStack i = new ItemStack(Items.PLAYER_HEAD);
        JsonObject o = new JsonObject();
        o.addProperty("texture", "minecraft:entity/" + rosto);
        ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, o).ifSuccess(p -> i.set(DataComponents.PROFILE, p));
        return i.has(DataComponents.PROFILE) ? i : new ItemStack(ovo(t));
    }

    // ---- livro

    private static ItemStack fazer() {
        ItemStack i = new ItemStack(Items.POISONOUS_POTATO);
        i.remove(DataComponents.FOOD);
        i.remove(DataComponents.CONSUMABLE);
        i.set(DataComponents.MAX_STACK_SIZE, 1);
        i.set(DataComponents.ITEM_MODEL, Items.WRITTEN_BOOK.components().get(DataComponents.ITEM_MODEL));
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

    private static InteractionResult tocar(ServerPlayer j, InteractionHand mao) {
        if (mao == InteractionHand.MAIN_HAND && !j.isSpectator()) abrir(j, "home");
        return InteractionResult.SUCCESS_SERVER;
    }

    private static boolean aqui(ServerLevel mundo, BlockPos p, int folga) {
        Ficha.Lugar l = Ficha.guiaDoLobby();
        return l != null && l.mundo().equals(mundo.dimension().identifier().toString())
                && l.x() == p.getX() && l.z() == p.getZ() && Math.abs(p.getY() - l.y()) <= folga;
    }

    private static int marcar(ServerPlayer j) {
        BlockPos p = j.blockPosition();
        tirar(j.level().getServer());
        Ficha.guiaDoLobby(new Ficha.Lugar(j.level().dimension().identifier().toString(), p.getX(), p.getY(), p.getZ()));
        Ficha.gravar();
        // Virado para quem marcou, que sai de cima.
        j.level().setBlockAndUpdate(p, Blocks.LECTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LecternBlock.FACING, j.getDirection().getOpposite()));
        j.teleportTo(j.getX(), p.getY() + 1, j.getZ());
        j.sendSystemMessage(Component.translatable("titulos.guia.posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    private static int desmarcar(CommandSourceStack c) {
        if (Ficha.guiaDoLobby() == null) {
            c.sendFailure(Component.translatable("titulos.guia.sem_atril"));
            return 0;
        }
        tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.guia.tirado"), false);
        return 1;
    }

    private static ServerLevel mundo(MinecraftServer s) {
        Ficha.Lugar l = Ficha.guiaDoLobby();
        if (l != null) for (ServerLevel m : s.getAllLevels()) if (m.dimension().identifier().toString().equals(l.mundo())) return m;
        return null;
    }

    private static void tirar(MinecraftServer s) {
        ServerLevel m = mundo(s);
        Ficha.Lugar l = Ficha.guiaDoLobby();
        Ficha.guiaDoLobby(null);
        Ficha.gravar();
        if (m == null) return;
        BlockPos p = new BlockPos(l.x(), l.y(), l.z());
        if (m.getBlockState(p).is(Blocks.LECTERN)) m.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
        pecas(m, p).forEach(Entity::discard);
    }

    private static List<Entity> pecas(ServerLevel m, BlockPos p) {
        return new ArrayList<>(m.getEntities((Entity) null, new AABB(p).inflate(3), e -> e.entityTags().contains(MARCA)));
    }

    static void segundo(MinecraftServer s) {
        ServerLevel m = mundo(s);
        if (m == null) return;
        Ficha.Lugar l = Ficha.guiaDoLobby();
        BlockPos p = new BlockPos(l.x(), l.y(), l.z());
        if (!m.isPositionEntityTicking(p) || !m.areEntitiesLoaded(ChunkPos.pack(p))) return;
        List<Entity> pecas = pecas(m, p);
        if (pecas.size() == 2) return;
        pecas.forEach(Entity::discard);
        criar(m, p, 1.7, "text_display", "billboard:\"center\",text:[{translate:\"titulos.guia.home\",color:\"gold\",bold:true},\"\\n\",{translate:\"titulos.altar_dica\",color:\"gray\"}]");
        criar(m, p, -0.05, "interaction", "width:1.15f,height:1.5f,response:true");
    }

    private static void criar(ServerLevel m, BlockPos p, double altura, String peca, String dados) {
        MinecraftServer s = m.getServer();
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(m).withSuppressedOutput(),
                String.format(Locale.ROOT, "summon %s %.2f %.2f %.2f {Tags:[\"%s\"],%s}", peca, p.getX() + 0.5, p.getY() + altura, p.getZ() + 0.5, MARCA, dados));
    }
}
