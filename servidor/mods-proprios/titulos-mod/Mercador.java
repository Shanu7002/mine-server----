package minhaserver.titulos;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Prediction;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

final class Mercador {
    private static final String MARCA = "titulos_mercador";
    private static final int COLUNAS = 9, POR_TELA = 12, BARRA = 9, SALDO = 45, ABAS = 47;

    private static final int[] MINIMO_NAS_TAREFAS = {0, 1, 2, 3, 4};

    /** Preco em esmeraldas. Acima de 64, multiplo de 9, porque a tela mostra em blocos. O item "@nome nivel" e livro encantado. */
    private record Oferta(String item, int quantos, int preco, int porDia) {}

    private static final List<List<Oferta>> OFERTAS = List.of(
            List.of(new Oferta("experience_bottle", 8, 12, 4),
                    new Oferta("cobweb", 8, 8, 2),
                    new Oferta("nautilus_shell", 2, 12, 2),
                    new Oferta("phantom_membrane", 4, 10, 2),
                    new Oferta("turtle_scute", 2, 12, 2),
                    new Oferta("sponge", 2, 16, 2),
                    new Oferta("bell", 1, 16, 1),
                    new Oferta("golden_horse_armor", 1, 14, 1),
                    new Oferta("trial_key", 1, 16, 2),
                    new Oferta("music_disc_13", 1, 16, 1),
                    new Oferta("music_disc_cat", 1, 16, 1)),
            List.of(new Oferta("breeze_rod", 2, 20, 2),
                    new Oferta("ghast_tear", 2, 20, 2),
                    new Oferta("diamond", 4, 24, 2),
                    new Oferta("echo_shard", 2, 28, 2),
                    new Oferta("diamond_horse_armor", 1, 28, 1),
                    new Oferta("heart_of_the_sea", 1, 40, 1),
                    new Oferta("sniffer_egg", 1, 32, 1),
                    new Oferta("creeper_head", 1, 32, 1),
                    new Oferta("wayfinder_armor_trim_smithing_template", 1, 36, 1),
                    new Oferta("friendsandfoes:music_disc_around_the_corner", 1, 24, 1),
                    new Oferta("@soul_speed 2", 1, 36, 1)),
            List.of(new Oferta("shulker_shell", 2, 48, 2),
                    new Oferta("ominous_trial_key", 1, 40, 2),
                    new Oferta("wither_skeleton_skull", 1, 56, 1),
                    new Oferta("netherite_scrap", 1, 48, 2),
                    new Oferta("friendsandfoes:wildfire_crown_fragment", 1, 48, 1),
                    new Oferta("friendsandfoes:totem_of_freezing", 1, 48, 1),
                    new Oferta("friendsandfoes:totem_of_illusion", 1, 48, 1),
                    new Oferta("eye_armor_trim_smithing_template", 1, 48, 1),
                    new Oferta("music_disc_otherside", 1, 40, 1),
                    new Oferta("music_disc_pigstep", 1, 48, 1),
                    new Oferta("@mending 1", 1, 56, 1),
                    new Oferta("@soul_speed 3", 1, 60, 1)),
            List.of(new Oferta("totem_of_undying", 1, 90, 1),
                    new Oferta("netherite_ingot", 1, 162, 1),
                    new Oferta("netherite_upgrade_smithing_template", 1, 108, 1),
                    new Oferta("diamond_block", 2, 90, 2),
                    new Oferta("trident", 1, 108, 1),
                    new Oferta("dragon_head", 1, 90, 1),
                    new Oferta("netherite_horse_armor", 1, 144, 1),
                    new Oferta("ward_armor_trim_smithing_template", 1, 90, 1),
                    new Oferta("spire_armor_trim_smithing_template", 1, 90, 1),
                    new Oferta("@swift_sneak 3", 1, 90, 1),
                    new Oferta("advancednetherite:netherite_iron_ingot", 1, 198, 1)),
            List.of(new Oferta("enchanted_golden_apple", 1, 180, 1),
                    new Oferta("elytra", 1, 270, 1),
                    new Oferta("nether_star", 1, 288, 1),
                    new Oferta("heavy_core", 1, 270, 1),
                    new Oferta("silence_armor_trim_smithing_template", 1, 180, 1),
                    new Oferta("music_disc_creator", 1, 108, 1),
                    new Oferta("@wind_burst 3", 1, 216, 1),
                    new Oferta("advancednetherite:netherite_emerald_ingot", 1, 288, 1),
                    new Oferta("advancednetherite:netherite_diamond_ingot", 1, 360, 1)));

    static void ligar() {
        Identifier cedo = Identifier.fromNamespaceAndPath("titulos", "cedo");
        UseEntityCallback.EVENT.addPhaseOrdering(cedo, Event.DEFAULT_PHASE);
        UseEntityCallback.EVENT.register(cedo, (quem, mundo, mao, alvo, onde) -> {
            if (!(quem instanceof ServerPlayer j) || !alvo.entityTags().contains(MARCA)) return InteractionResult.PASS;
            if (mao == InteractionHand.MAIN_HAND && !j.isSpectator()) abrir(j, alvo);
            return InteractionResult.SUCCESS_SERVER;
        });
        ServerEntityEvents.ENTITY_LOAD.register((e, mundo) -> {
            if (e.entityTags().contains(MARCA) && !aqui(e, mundo)) mundo.getServer().execute(e::discard);
        });
    }

    private static void abrir(ServerPlayer j, Entity ele) {
        if (Itens.runa(j, Caminho.MERCHANT) == 0) {
            j.sendSystemMessage(Component.translatable("titulos.mercador_nao").withStyle(ChatFormatting.RED));
            return;
        }
        Titulos.conferir(j);
        j.openMenu(new SimpleMenuProvider((id, bolsa, quem) -> new Balcao(id, bolsa, j, ele), Component.translatable("titulos.mercador")));
    }

    private static ItemStack fazer(Oferta o, HolderLookup.Provider jogo) {
        if (o.item.startsWith("@")) {
            String[] p = o.item.substring(1).split(" ");
            ItemStack livro = new ItemStack(Items.ENCHANTED_BOOK);
            Caminho.encantar(livro, jogo, ResourceKey.create(Registries.ENCHANTMENT, Identifier.parse(p[0])), Integer.parseInt(p[1]));
            return livro;
        }
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse(o.item)).map(i -> new ItemStack(i, o.quantos)).orElse(ItemStack.EMPTY);
    }

    private static int quantos(ServerPlayer j, Item qual) {
        int n = 0;
        for (int i = 0; i < j.getInventory().getContainerSize(); i++) if (j.getInventory().getItem(i).is(qual)) n += j.getInventory().getItem(i).getCount();
        return n;
    }

    private static int saldo(ServerPlayer j) {
        return quantos(j, Items.EMERALD) + 9 * quantos(j, Items.EMERALD_BLOCK);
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
        int soltas = Math.min(preco, quantos(j, Items.EMERALD)), resto = preco - soltas, blocos = (resto + 8) / 9, troco = blocos * 9 - resto;
        tirar(j, Items.EMERALD, soltas);
        tirar(j, Items.EMERALD_BLOCK, blocos);
        if (troco > 0) j.getInventory().placeItemBackInInventory(new ItemStack(Items.EMERALD, troco), Prediction.SERVER_ONLY);
    }

    private static final class Balcao extends Tela {
        private final Entity ele;
        private int nivel;

        Balcao(int id, Inventory bolsa, ServerPlayer dono, Entity ele) {
            super(id, bolsa, 54, dono);
            this.ele = ele;
            nivel = Math.max(1, Itens.runa(dono, Caminho.MERCHANT));
            while (nivel > 1 && !faltam(nivel).isEmpty()) nivel--;
            desenhar();
        }

        @Override
        public boolean stillValid(Player quem) {
            return ele.isAlive() && quem.distanceToSqr(ele) <= 64;
        }

        private List<Caminho> faltam(int nivel) {
            Ficha f = Ficha.de(dono.getUUID());
            return Arrays.stream(Caminho.values()).filter(c -> f.nivel(c) < MINIMO_NAS_TAREFAS[nivel - 1]).toList();
        }

        private Map<String, Integer> compras() {
            Ficha f = Ficha.de(dono.getUUID());
            String hoje = LocalDate.now().toString();
            if (!hoje.equals(f.diaDasCompras)) {
                f.diaDasCompras = hoje;
                f.compras.clear();
                Ficha.mudou();
            }
            return f.compras;
        }

        private List<Oferta> ofertas() {
            return OFERTAS.get(nivel - 1).stream().filter(o -> !fazer(o, dono.registryAccess()).isEmpty()).limit(POR_TELA).toList();
        }

        private Component impede(Oferta o) {
            if (Itens.runa(dono, Caminho.MERCHANT) < nivel) return texto("titulos.mercador_runa", ChatFormatting.RED, Caminho.romano(nivel));
            if (!faltam(nivel).isEmpty()) return texto("titulos.mercador_tarefas", ChatFormatting.RED, Caminho.romano(MINIMO_NAS_TAREFAS[nivel - 1]));
            if (compras().getOrDefault(o.item, 0) >= o.porDia) return texto("titulos.mercador_acabou", ChatFormatting.GOLD);
            int falta = o.preco - saldo(dono);
            return falta > 0 ? texto("titulos.mercador_sem", ChatFormatting.YELLOW, "" + falta) : null;
        }

        @Override
        boolean clicou(int lugar) {
            if (lugar >= ABAS && lugar < ABAS + Caminho.NIVEIS) {
                nivel = lugar - ABAS + 1;
                return true;
            }
            int n = (lugar - BARRA) / 3;
            List<Oferta> ofertas = ofertas();
            if (lugar < BARRA || lugar >= SALDO || n >= ofertas.size() || !stillValid(dono)) return false;
            Oferta o = ofertas.get(n);
            if (impede(o) != null) return false;
            pagar(dono, o.preco);
            compras().merge(o.item, 1, Integer::sum);
            Ficha.mudou();
            dono.getInventory().placeItemBackInInventory(fazer(o, dono.registryAccess()), Prediction.SERVER_ONLY);
            dono.awardStat(Stats.TRADED_WITH_VILLAGER);
            dono.level().playSound(null, ele.getX(), ele.getY(), ele.getZ(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 1);
            return true;
        }

        @Override
        void desenhar() {
            itens.clearContent();
            barra();
            List<Oferta> ofertas = ofertas();
            for (int n = 0; n < ofertas.size(); n++) troca(BARRA + n * 3, ofertas.get(n));
            itens.setItem(SALDO, item(Items.EMERALD, texto("titulos.mercador_saldo", ChatFormatting.GREEN, "" + saldo(dono)),
                    List.of(texto("titulos.mercador_blocos", ChatFormatting.GRAY)), false));
            int runa = Itens.runa(dono, Caminho.MERCHANT);
            for (int n = 1; n <= Caminho.NIVEIS; n++) {
                boolean aberta = runa >= n && faltam(n).isEmpty();
                List<Component> linhas = new ArrayList<>();
                if (runa < n) linhas.add(texto("titulos.mercador_runa", ChatFormatting.RED, Caminho.romano(n)));
                if (!faltam(n).isEmpty()) linhas.add(texto("titulos.mercador_tarefas", ChatFormatting.RED, Caminho.romano(MINIMO_NAS_TAREFAS[n - 1])));
                ItemStack aba = item(aberta ? Items.DYE.pick(DyeColor.LIME) : Items.DYE.pick(DyeColor.GRAY), texto("titulos.mercador_aba", aberta ? ChatFormatting.GREEN : ChatFormatting.GRAY, Caminho.romano(n)), linhas, n == nivel);
                aba.setCount(n);
                itens.setItem(ABAS + n - 1, aba);
            }
        }

        private void barra() {
            int minimo = MINIMO_NAS_TAREFAS[nivel - 1], todas = Caminho.values().length;
            List<Caminho> faltam = faltam(nivel);
            int prontas = todas - faltam.size();
            Component nome = minimo == 0 ? texto("titulos.mercador_livre", ChatFormatting.GREEN)
                    : texto("titulos.mercador_barra", faltam.isEmpty() ? ChatFormatting.GREEN : ChatFormatting.YELLOW, Caminho.romano(minimo), "" + prontas, "" + todas);
            List<Component> linhas = new ArrayList<>();
            if (!faltam.isEmpty()) linhas.add(texto("titulos.mercador_faltam", ChatFormatting.GRAY));
            for (Caminho c : faltam) linhas.add(puro("• ", ChatFormatting.RED).append(pinta(c.nome(minimo), ChatFormatting.WHITE)));
            for (int n = 0; n < COLUNAS; n++) {
                itens.setItem(n, item(n < prontas * COLUNAS / todas ? Items.STAINED_GLASS_PANE.pick(DyeColor.LIME) : Items.STAINED_GLASS_PANE.pick(DyeColor.GRAY), nome, linhas, false));
            }
        }

        private void troca(int lugar, Oferta o) {
            Component impede = impede(o);
            Component preco = texto("titulos.mercador_preco", ChatFormatting.GREEN, "" + o.preco);
            Component hoje = texto("titulos.mercador_hoje", ChatFormatting.GRAY, "" + compras().getOrDefault(o.item, 0), "" + o.porDia);
            Component estado = impede == null ? texto("titulos.mercador_comprar", ChatFormatting.YELLOW) : impede;
            ItemStack paga = item(o.preco <= 64 ? Items.EMERALD : Items.EMERALD_BLOCK, preco, List.of(hoje, estado), false);
            paga.setCount(o.preco <= 64 ? o.preco : o.preco / 9);
            itens.setItem(lugar, paga);
            itens.setItem(lugar + 1, item(impede == null ? Items.STAINED_GLASS_PANE.pick(DyeColor.LIME) : Items.STAINED_GLASS_PANE.pick(DyeColor.RED), estado, List.of(preco, hoje), false));
            ItemStack vende = fazer(o, dono.registryAccess());
            vende.set(DataComponents.LORE, new ItemLore(List.of(Component.empty(), preco, hoje, estado)));
            itens.setItem(lugar + 2, vende);
        }
    }

    // ---- o boneco

    private static boolean aqui(Entity e, ServerLevel m) {
        Ficha.Lugar l = Ficha.mercador();
        return l != null && l.mundo().equals(m.dimension().identifier().toString()) && e.distanceToSqr(l.x() + 0.5, l.y(), l.z() + 0.5) < 4;
    }

    static int marcar(ServerPlayer j) {
        tirar(j.level().getServer());
        Ficha.mercador(new Ficha.Lugar(j.level().dimension().identifier().toString(), j.getBlockX(), j.getBlockY(), j.getBlockZ()));
        Ficha.gravar();
        j.sendSystemMessage(Component.translatable("titulos.mercador_posto").withStyle(ChatFormatting.GREEN));
        return 1;
    }

    static int desmarcar(CommandSourceStack c) {
        tirar(c.getServer());
        c.sendSuccess(() -> Component.translatable("titulos.mercador_tirado"), false);
        return 1;
    }

    private static void tirar(MinecraftServer s) {
        Ficha.mercador(null);
        Ficha.gravar();
        List<Entity> eles = new ArrayList<>();
        for (ServerLevel m : s.getAllLevels()) for (Entity e : m.getAllEntities()) if (e.entityTags().contains(MARCA)) eles.add(e);
        eles.forEach(Entity::discard);
    }

    static void segundo(MinecraftServer s) {
        Ficha.Lugar l = Ficha.mercador();
        if (l == null) return;
        for (ServerLevel m : s.getAllLevels()) {
            if (!m.dimension().identifier().toString().equals(l.mundo())) continue;
            BlockPos p = new BlockPos(l.x(), l.y(), l.z());
            if (!m.isPositionEntityTicking(p) || !m.areEntitiesLoaded(ChunkPos.pack(p))) return;
            List<Entity> eles = m.getEntities((Entity) null, new AABB(p).inflate(3), e -> e.entityTags().contains(MARCA));
            if (eles.isEmpty()) {
                s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withLevel(m).withSuppressedOutput(), String.format(Locale.ROOT,
                        "summon villager %.1f %d %.1f {Tags:[\"%s\"],NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b,CustomNameVisible:1b,"
                        + "CustomName:{translate:\"titulos.mercador\",color:\"gold\"},VillagerData:{profession:\"cartographer\",level:5,type:\"desert\"}}", l.x() + 0.5, l.y(), l.z() + 0.5, MARCA));
                return;
            }
            // Vira para quem estiver mais perto.
            Entity ele = eles.getFirst();
            Player perto = m.getNearestPlayer(ele, 8);
            if (perto != null) {
                float volta = (float) Math.toDegrees(Math.atan2(perto.getZ() - ele.getZ(), perto.getX() - ele.getX())) - 90;
                ele.setYRot(volta);
                ele.setYHeadRot(volta);
            }
            return;
        }
    }
}
