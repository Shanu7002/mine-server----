package minhaserver.mercador;

import java.util.List;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/** O que o servidor manda para a tela: tudo pronto para desenhar, ja com os textos e o que cada um pode comprar. */
public record Loja(List<Setor> setores, Component saldo, Component nivel, Component proximo, float progresso)
        implements CustomPacketPayload {
    public static final Type<Loja> TIPO = new Type<>(Identifier.fromNamespaceAndPath("mercador", "loja"));

    public record Setor(Component nome, Item icone, List<Oferta> ofertas) {
        static final StreamCodec<RegistryFriendlyByteBuf, Setor> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, Setor::nome,
                ByteBufCodecs.registry(Registries.ITEM), Setor::icone,
                Oferta.CODEC.apply(ByteBufCodecs.list()), Setor::ofertas,
                Setor::new);
    }

    public record Oferta(ItemStack custo, ItemStack produto, boolean aberta, List<Component> avisos) {
        static final StreamCodec<RegistryFriendlyByteBuf, Oferta> CODEC = StreamCodec.composite(
                ItemStack.STREAM_CODEC, Oferta::custo,
                ItemStack.OPTIONAL_STREAM_CODEC, Oferta::produto,
                ByteBufCodecs.BOOL, Oferta::aberta,
                ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list()), Oferta::avisos,
                Oferta::new);
    }

    private static final StreamCodec<RegistryFriendlyByteBuf, Loja> CODEC = StreamCodec.composite(
            Setor.CODEC.apply(ByteBufCodecs.list()), Loja::setores,
            ComponentSerialization.STREAM_CODEC, Loja::saldo,
            ComponentSerialization.STREAM_CODEC, Loja::nivel,
            ComponentSerialization.STREAM_CODEC, Loja::proximo,
            ByteBufCodecs.FLOAT, Loja::progresso,
            Loja::new);

    @Override
    public Type<Loja> type() {
        return TIPO;
    }

    /** O clique numa troca. */
    public record Compra(int setor, int oferta) implements CustomPacketPayload {
        public static final Type<Compra> TIPO = new Type<>(Identifier.fromNamespaceAndPath("mercador", "compra"));
        private static final StreamCodec<RegistryFriendlyByteBuf, Compra> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Compra::setor,
                ByteBufCodecs.VAR_INT, Compra::oferta,
                Compra::new);

        @Override
        public Type<Compra> type() {
            return TIPO;
        }
    }

    public static final class Registro implements ModInitializer {
        @Override
        public void onInitialize() {
            PayloadTypeRegistry.clientboundPlay().register(TIPO, CODEC);
            PayloadTypeRegistry.serverboundPlay().register(Compra.TIPO, Compra.CODEC);
        }
    }
}
