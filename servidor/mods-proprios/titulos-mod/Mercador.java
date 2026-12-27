package minhaserver.titulos;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;

/**
 * O mercador do lobby: so vende para quem esta com a runa do Comerciante, e libera coisas mais raras a cada nivel.
 * Tudo caro e com limite por dia, para nao virar atalho. /tasks merchant set poe onde o op estiver.
 */
final class Mercador {
    private static final String MARCA = "titulos_mercador";

    /** Item de mod que nao estiver instalado e pulado. */
    private record Oferta(int nivel, String item, int quantos, Item paga, int custo, String maisPaga, int maisCusto, int porDia) {
        Oferta(int nivel, String item, int quantos, Item paga, int custo, int porDia) {
            this(nivel, item, quantos, paga, custo, null, 0, porDia);
        }
    }

    private static final List<Oferta> OFERTAS = List.of(
            new Oferta(1, "minecraft:golden_carrot", 16, Items.EMERALD, 12, 4),
            new Oferta(1, "minecraft:ender_pearl", 4, Items.EMERALD, 16, 4),
            new Oferta(1, "waystones:warp_scroll", 3, Items.EMERALD, 16, 2),
            new Oferta(2, "minecraft:experience_bottle", 16, Items.EMERALD_BLOCK, 3, 4),
            new Oferta(2, "minecraft:blaze_rod", 4, Items.EMERALD_BLOCK, 2, 4),
            new Oferta(2, "ironchest:gold_chest", 1, Items.EMERALD_BLOCK, 4, 2),
            new Oferta(3, "minecraft:shulker_shell", 2, Items.EMERALD_BLOCK, 16, 2),
            new Oferta(3, "waystones:warp_stone", 1, Items.EMERALD_BLOCK, 24, 1),
            new Oferta(3, "ironchest:diamond_chest", 1, Items.EMERALD_BLOCK, 10, 2),
            new Oferta(3, "minecraft:wither_skeleton_skull", 1, Items.EMERALD_BLOCK, 32, 1),
            new Oferta(4, "minecraft:totem_of_undying", 1, Items.EMERALD_BLOCK, 32, 1),
            new Oferta(4, "minecraft:netherite_scrap", 1, Items.EMERALD_BLOCK, 24, "minecraft:diamond", 4, 2),
            new Oferta(4, "advancednetherite:netherite_iron_ingot", 1, Items.EMERALD_BLOCK, 40, "minecraft:netherite_ingot", 1, 1),
            new Oferta(5, "minecraft:enchanted_golden_apple", 1, Items.EMERALD_BLOCK, 48, "minecraft:diamond_block", 4, 1),
            new Oferta(5, "advancednetherite:netherite_diamond_ingot", 1, Items.EMERALD_BLOCK, 64, "minecraft:netherite_ingot", 2, 1),
            new Oferta(5, "minecraft:nether_star", 1, Items.EMERALD_BLOCK, 64, "minecraft:diamond_block", 16, 1));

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
        int nivel = Itens.runa(j, Caminho.MERCHANT);
        if (nivel == 0) {
            j.sendSystemMessage(Component.translatable("titulos.mercador_nao").withStyle(ChatFormatting.RED));
            return;
        }
        Balcao b = new Balcao(j, ele, nivel);
        b.setTradingPlayer(j);
        var tela = j.openMenu(new SimpleMenuProvider((id, bolsa, quem) -> new Tela(id, bolsa, b), Component.translatable("titulos.mercador")));
        if (tela.isPresent()) j.sendMerchantOffers(tela.getAsInt(), b.ofertas, nivel, 0, false, false);
    }

    private static Item achar(String id) {
        return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(null);
    }

    /**
     * O jogo toca o som da troca como se todo mercador fosse um bicho. Com o shift isso daria erro no meio da
     * troca, e a pessoa levaria o item sem pagar. Por isso o som fica desligado nessa hora.
     */
    private static final class Tela extends MerchantMenu {
        private final Balcao balcao;

        Tela(int id, Inventory bolsa, Balcao balcao) {
            super(id, bolsa, balcao);
            this.balcao = balcao;
        }

        @Override
        public ItemStack quickMoveStack(Player quem, int vaga) {
            balcao.semSom = true;
            try {
                return super.quickMoveStack(quem, vaga);
            } finally {
                balcao.semSom = false;
            }
        }
    }

    /** A loja aberta para uma pessoa, com o que ela ainda pode comprar hoje. */
    private static final class Balcao implements Merchant {
        private final ServerPlayer j;
        private final Entity ele;
        private MerchantOffers ofertas = new MerchantOffers();
        private Player comprando;
        private boolean semSom;

        Balcao(ServerPlayer j, Entity ele, int nivel) {
            this.j = j;
            this.ele = ele;
            Ficha f = Ficha.de(j.getUUID());
            String hoje = LocalDate.now().toString();
            if (!hoje.equals(f.diaDasCompras)) {
                f.diaDasCompras = hoje;
                f.compras.clear();
                Ficha.mudou();
            }
            for (Oferta o : OFERTAS) {
                Item vende = achar(o.item), mais = o.maisPaga == null ? null : achar(o.maisPaga);
                if (o.nivel > nivel || vende == null || o.maisPaga != null && mais == null) continue;
                ofertas.add(new MerchantOffer(new ItemCost(o.paga, o.custo), mais == null ? Optional.empty() : Optional.of(new ItemCost(mais, o.maisCusto)),
                        new ItemStack(vende, o.quantos), Math.min(o.porDia, f.compras.getOrDefault(o.item, 0)), o.porDia, 0, 0));
            }
        }

        @Override
        public void notifyTrade(MerchantOffer o) {
            o.increaseUses();
            Ficha f = Ficha.de(j.getUUID());
            f.compras.merge(BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).toString(), 1, Integer::sum);
            Ficha.mudou();
        }

        @Override
        public boolean stillValid(Player quem) {
            return ele.isAlive() && quem.distanceToSqr(ele) <= 64;
        }

        @Override
        public void setTradingPlayer(Player quem) {
            comprando = quem;
        }

        @Override
        public Player getTradingPlayer() {
            return comprando;
        }

        @Override
        public MerchantOffers getOffers() {
            return ofertas;
        }

        @Override
        public void overrideOffers(MerchantOffers novas) {
            ofertas = novas;
        }

        @Override
        public void notifyTradeUpdated(ItemStack i) {
        }

        @Override
        public int getVillagerXp() {
            return 0;
        }

        @Override
        public void overrideXp(int xp) {
        }

        @Override
        public boolean showProgressBar() {
            return false;
        }

        @Override
        public SoundEvent getNotifyTradeSound() {
            return SoundEvents.VILLAGER_YES;
        }

        @Override
        public boolean isClientSide() {
            return semSom;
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
