package minhaserver.pc;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** O que o PC de quem aceitou manda ao servidor. Isto e tudo: nada alem destes campos sai do PC. -1 = nao deu para medir. */
public record Dados(int tempCpu, int tempGpu, int usoCpu, int usoGpu, int memUsada, int memTotal, int fps,
        int discoUsado, int discoTotal, int tomada, int bateria, String cpu)
        implements CustomPacketPayload {
    public static final Type<Dados> TIPO = new Type<>(Identifier.fromNamespaceAndPath("pc-do-jogador", "dados2"));
    public static final StreamCodec<FriendlyByteBuf, Dados> CODEC = StreamCodec.of((b, d) -> {
        for (int v : new int[] {d.tempCpu, d.tempGpu, d.usoCpu, d.usoGpu, d.memUsada, d.memTotal, d.fps,
                d.discoUsado, d.discoTotal, d.tomada, d.bateria}) b.writeVarInt(v);
        b.writeUtf(d.cpu, 80);
    }, b -> new Dados(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(),
            b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readUtf(80)));

    @Override
    public Type<Dados> type() {
        return TIPO;
    }

    /** Ponto de entrada comum aos dois lados: so registra o formato da mensagem. */
    public static final class Registro implements ModInitializer {
        @Override
        public void onInitialize() {
            PayloadTypeRegistry.serverboundPlay().register(TIPO, CODEC);
        }
    }
}
