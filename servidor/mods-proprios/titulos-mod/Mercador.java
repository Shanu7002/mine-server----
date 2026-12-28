package minhaserver.titulos;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import minhaserver.mercador.Loja;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.block.Blocks;

final class Mercador {
    private static final Ponto PONTO = new Ponto("titulos_mercador", Ficha::mercador, Ficha::mercador, Blocks.AIR,
            1, Mercador::montar);
    private static final int[] MINIMO_NAS_TAREFAS = {0, 1, 2, 3, 4};

    static void ligar() {
        ServerPlayNetworking.registerGlobalReceiver(Loja.Compra.TIPO, (compra, contexto) ->
                comprar(contexto.player(), compra.setor(), compra.oferta()));
        PONTO.ligar(Mercador::abrir);
    }

    private static List<Caminho> faltam(ServerPlayer j, int nivel) {
        Ficha f = Ficha.de(j.getUUID());
        return Arrays.stream(Caminho.values()).filter(c -> f.nivel(c) < MINIMO_NAS_TAREFAS[nivel - 1]).toList();
    }

    private static int liberado(ServerPlayer j) {
        int nivel = Itens.runa(j, Caminho.MERCHANT);
        while (nivel > 1 && !faltam(j, nivel).isEmpty()) nivel--;
        return nivel;
    }

    private static void abrir(ServerPlayer j) {
        if (Itens.runa(j, Caminho.MERCHANT) == 0) {
            j.sendSystemMessage(Component.translatable("titulos.mercador_nao").withStyle(ChatFormatting.RED));
            return;
        }
        if (!ServerPlayNetworking.canSend(j, Loja.TIPO)) {
            j.sendSystemMessage(Component.translatable("titulos.mercador_sem_mod").withStyle(ChatFormatting.RED));
            return;
        }
        Titulos.conferir(j);
        mostrar(j);
    }

    private static void mostrar(ServerPlayer j) {
        int nivel = liberado(j);
        boolean ultimo = nivel == Caminho.NIVEIS;
        int todas = Caminho.values().length;
        float progresso = ultimo ? 1 : (todas - faltam(j, nivel + 1).size()) / (float) todas;
        List<Loja.Setor> setores = new ArrayList<>();
        for (Troca.Setor s : Troca.SETORES) {
            List<Loja.Oferta> ofertas = new ArrayList<>();
            for (Troca t : s.trocas()) ofertas.add(oferta(j, t));
            Component nome = Component.translatable("titulos.mercador_setor." + s.nome());
            setores.add(new Loja.Setor(nome, s.icone(), ofertas));
        }
        ServerPlayNetworking.send(j, new Loja(setores, Component.translatable("titulos.mercador_saldo", saldo(j)),
                Component.translatable("titulos.mercador_nivel", Caminho.romano(nivel)),
                ultimo ? Component.translatable("titulos.mercador_completo") : proximo(j, nivel + 1), progresso));
    }

    private static Loja.Oferta oferta(ServerPlayer j, Troca t) {
        ItemStack custo = new ItemStack(Items.EMERALD, t.preco());
        if (t.preco() > 64) custo = new ItemStack(Items.EMERALD_BLOCK, t.preco() / 9);
        int hoje = compras(j).getOrDefault(t.item(), 0);
        Component impede = impede(j, t);
        return new Loja.Oferta(custo, fazer(t, j.registryAccess()), impede == null, List.of(
                Component.empty(),
                Tela.texto("titulos.mercador_preco", ChatFormatting.GREEN, t.preco()),
                Tela.texto("titulos.mercador_hoje", ChatFormatting.GRAY, hoje, t.porDia()),
                impede == null ? Tela.texto("titulos.mercador_comprar", ChatFormatting.YELLOW) : impede));
    }

    private static Component impede(ServerPlayer j, Troca t) {
        // Item de um mod que saiu do servidor.
        if (fazer(t, j.registryAccess()).isEmpty()) return Tela.texto("titulos.mercador_acabou", ChatFormatting.GOLD);
        if (t.nivel() > liberado(j)) {
            return Tela.texto("titulos.mercador_fechada", ChatFormatting.RED, Caminho.romano(t.nivel()));
        }
        if (compras(j).getOrDefault(t.item(), 0) >= t.porDia()) {
            return Tela.texto("titulos.mercador_acabou", ChatFormatting.GOLD);
        }
        int falta = t.preco() - saldo(j);
        return falta > 0 ? Tela.texto("titulos.mercador_sem", ChatFormatting.YELLOW, falta) : null;
    }

    /** O pedido vem do PC do jogador: aqui se confere tudo de novo. */
    private static void comprar(ServerPlayer j, int setor, int oferta) {
        if (!PONTO.perto(j)) return;
        if (setor < 0 || setor >= Troca.SETORES.size()) return;
        List<Troca> trocas = Troca.SETORES.get(setor).trocas();
        if (oferta < 0 || oferta >= trocas.size()) return;
        Troca t = trocas.get(oferta);
        if (impede(j, t) == null) {
            pagar(j, t.preco());
            compras(j).merge(t.item(), 1, Integer::sum);
            Ficha.mudou();
            j.getInventory().placeItemBackInInventory(fazer(t, j.registryAccess()), Prediction.SERVER_ONLY);
            j.awardStat(Stats.TRADED_WITH_VILLAGER);
            j.level().playSound(null, Ficha.mercador().bloco(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 1);
        }
        mostrar(j);
    }

    /** O que falta para as trocas deste nivel. */
    private static Component proximo(ServerPlayer j, int nivel) {
        MutableComponent t = Tela.texto("titulos.mercador_proximo", ChatFormatting.GOLD, Caminho.romano(nivel));
        if (Itens.runa(j, Caminho.MERCHANT) < nivel) {
            t.append("\n").append(Tela.texto("titulos.mercador_runa", ChatFormatting.WHITE, Caminho.romano(nivel)));
        }
        List<Caminho> faltam = faltam(j, nivel);
        if (faltam.isEmpty()) return t;
        int minimo = MINIMO_NAS_TAREFAS[nivel - 1], todas = Caminho.values().length;
        int prontas = todas - faltam.size();
        t.append("\n").append(Tela.texto("titulos.mercador_tarefas", ChatFormatting.WHITE,
                Caminho.romano(minimo), prontas, todas));
        List<Component> nomes = faltam.stream().<Component>map(c -> c.nome(minimo)).toList();
        Component lista = ComponentUtils.formatList(nomes, Component.literal(", "));
        return t.append("\n").append(Tela.texto("titulos.mercador_faltam", ChatFormatting.GRAY, lista));
    }

    private static ItemStack fazer(Troca t, HolderLookup.Provider jogo) {
        if (t.item().startsWith("@")) {
            String[] p = t.item().substring(1).split(" ");
            ItemStack livro = new ItemStack(Items.ENCHANTED_BOOK);
            ResourceKey<Enchantment> qual = ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(p[0]));
            Caminho.encantar(livro, jogo, qual, Integer.parseInt(p[1]));
            return livro;
        }
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(t.item())), t.quantos());
    }

    private static Map<String, Integer> compras(ServerPlayer j) {
        Ficha f = Ficha.de(j.getUUID());
        String hoje = LocalDate.now().toString();
        if (!hoje.equals(f.diaDasCompras)) {
            f.diaDasCompras = hoje;
            f.compras.clear();
            Ficha.mudou();
        }
        return f.compras;
    }

    private static int saldo(ServerPlayer j) {
        return j.getInventory().countItem(Items.EMERALD) + 9 * j.getInventory().countItem(Items.EMERALD_BLOCK);
    }

    private static void tirar(ServerPlayer j, Item qual, int quantos) {
        for (int i = 0; i < j.getInventory().getContainerSize() && quantos > 0; i++) {
            ItemStack pilha = j.getInventory().getItem(i);
            if (!pilha.is(qual)) continue;
            int n = Math.min(quantos, pilha.getCount());
            pilha.shrink(n);
            quantos -= n;
        }
        j.getInventory().setChanged();
    }

    private static void pagar(ServerPlayer j, int preco) {
        int soltas = Math.min(preco, j.getInventory().countItem(Items.EMERALD));
        int resto = preco - soltas;
        int blocos = (resto + 8) / 9;
        int troco = blocos * 9 - resto;
        tirar(j, Items.EMERALD, soltas);
        tirar(j, Items.EMERALD_BLOCK, blocos);
        if (troco > 0) j.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, troco), Prediction.SERVER_ONLY);
    }

    // ---- o boneco

    static int marcar(ServerPlayer j) {
        PONTO.marcar(j);
        j.sendSystemMessage(Component.translatable("titulos.mercador_posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    static int desmarcar(CommandSourceStack c) {
        PONTO.tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.mercador_tirado"), false);
        return 1;
    }

    static void segundo(MinecraftServer s) {
        List<Entity> pecas = PONTO.segundo(s);
        if (pecas.isEmpty()) return;
        Entity boneco = pecas.getFirst();
        Player perto = boneco.level().getNearestPlayer(boneco, 8);
        if (perto == null) return;
        double lado = perto.getX() - boneco.getX(), frente = perto.getZ() - boneco.getZ();
        float volta = (float) Math.toDegrees(Math.atan2(frente, lado)) - 90;
        boneco.setYRot(volta);
        boneco.setYHeadRot(volta);
    }

    private static void montar(ServerLevel mundo, BlockPos onde) {
        PONTO.criar(mundo, onde, 0, "villager", "NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b,"
                + "CustomNameVisible:1b,CustomName:{translate:\"titulos.mercador\",color:\"gold\"},"
                + "VillagerData:{profession:\"cartographer\",level:5,type:\"desert\"}");
    }
}
