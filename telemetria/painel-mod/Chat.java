package minhaserver;

import com.google.gson.JsonObject;
import com.mojang.brigadier.ParseResults;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.message.v1.ServerMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerPlayer;

public final class Chat {
    private static final long LIMITE = 5_000_000;
    private static final Pattern LONGO = Pattern.compile("(\\d\\.\\d)\\d{5}\\b");
    private static final Pattern PRIVADO = Pattern.compile("(?i)^((?:.*\\srun\\s+)?(?:\\w+:)?(?:msg|tell|w|teammsg|tm|r|reply))\\s.*", Pattern.DOTALL);
    private static final Set<String> JA_SAI_NO_CHAT = Set.of("say", "me");
    private static final ExecutorService FILA = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Chat do painel");
        t.setDaemon(true);
        return t;
    });
    private static boolean avisou;

    private Chat() {}

    static void ligar() {
        ServerMessageEvents.CHAT_MESSAGE.register((m, j, tipo) -> anotar("fala", j.getScoreboardName(), m.decoratedContent()));
        ServerMessageEvents.COMMAND_MESSAGE.register((m, quem, tipo) -> {
            if (quem.getPlayer() == null) anotar("aviso", null, m.decoratedContent());
        });
        ServerMessageEvents.GAME_MESSAGE.register((servidor, m, acimaDaBarra) -> {
            if (!acimaDaBarra) anotar(tipo(m), null, m);
        });
        ServerLifecycleEvents.SERVER_STOPPED.register(s -> {
            FILA.shutdown();
            try {
                FILA.awaitTermination(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    public static void comando(ParseResults<CommandSourceStack> lido, String texto) {
        try {
            ServerPlayer j = lido.getContext().getSource().getPlayer();
            if (j == null) return;
            String limpo = texto.startsWith("/") ? texto.substring(1) : texto;
            if (JA_SAI_NO_CHAT.contains(limpo.split(" ", 2)[0])) return;
            limpo = PRIVADO.matcher(limpo).replaceFirst("$1 (private message)");
            anotar("comando", j.getScoreboardName(), Component.literal("/" + limpo));
        } catch (Throwable e) {
            falhou(e);
        }
    }

    public static void resposta(CommandSourceStack quem, Component m) {
        try {
            anotar("info", quem.getTextName(), m);
        } catch (Throwable e) {
            falhou(e);
        }
    }

    private static String tipo(Component m) {
        if (!(m.getContents() instanceof TranslatableContents t)) return "aviso";
        String k = t.getKey();
        return k.startsWith("chat.type.advancement.") ? "conquista"
                : k.startsWith("multiplayer.player.joined") ? "entrou"
                : k.equals("multiplayer.player.left") ? "saiu"
                : k.startsWith("death.") ? "morte" : "aviso";
    }

    private static void anotar(String tipo, String nome, Component m) {
        try {
            String texto = LONGO.matcher(m.getString()).replaceAll("$1");
            if (nome == null && !tipo.equals("aviso") && m.getContents() instanceof TranslatableContents t
                    && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component quem && texto.startsWith(quem.getString() + " ")) {
                nome = quem.getString();
                texto = texto.substring(nome.length() + 1);
            }
            JsonObject o = new JsonObject();
            o.addProperty("t", System.currentTimeMillis() / 1000);
            o.addProperty("tipo", tipo);
            o.addProperty("nome", nome);
            o.addProperty("texto", texto);
            String linha = o + "\n";
            FILA.execute(() -> gravar(linha));
        } catch (Throwable e) {
            falhou(e);
        }
    }

    private static void gravar(String linha) {
        try {
            Path pasta = FabricLoader.getInstance().getGameDir(), arq = pasta.resolve("painel-chat.jsonl");
            if (Files.exists(arq) && Files.size(arq) > LIMITE) {
                Files.move(arq, pasta.resolve("painel-chat-antigo.jsonl"), StandardCopyOption.REPLACE_EXISTING);
            }
            Files.writeString(arq, linha, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (Throwable e) {
            falhou(e);
        }
    }

    private static void falhou(Throwable e) {
        if (!avisou) System.err.println("[Painel do servidor] chat: " + e);
        avisou = true;
    }
}
