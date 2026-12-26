package minhaserver;

import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.storage.LevelResource;

/**
 * Desenha o mapa do painel: a cor de cima de cada bloco, a mesma dos mapas do jogo, e o bioma, so por onde
 * alguem passou. Uma folha por regiao de 512 por 512 blocos, em painel-mapa, dentro do mundo.
 * Faz um pedaco por tique, e grava fora da linha principal, para nao pesar no jogo.
 */
final class Mapa {
    private static final int RAIO = 8, DE_NOVO = 20 * 60 * 10;     // chunks em volta, e tiques para redesenhar o mesmo
    private static final int LADO = 512, BIOMAS = 128;

    private record Pedaco(ServerLevel mundo, int x, int z) {
        String chave() {
            return dimensao(mundo) + "/" + x + "," + z;
        }
    }

    private static final class Folha {
        final byte[] cores = new byte[LADO * LADO], bioma = new byte[BIOMAS * BIOMAS];
        final List<String> nomes = new ArrayList<>();
        boolean mudou;
        int uso;
    }

    private static final Map<String, Folha> FOLHAS = new HashMap<>();
    private static final Map<String, Integer> FEITOS = new HashMap<>();
    private static final ArrayDeque<Pedaco> FILA = new ArrayDeque<>();
    private static final Set<String> NA_FILA = new HashSet<>();
    private static ExecutorService escreve;
    private static Path pasta;

    static void ligar() {
        ServerLifecycleEvents.SERVER_STARTED.register(s -> {
            pasta = s.getWorldPath(LevelResource.ROOT).resolve("painel-mapa");
            escreve = Executors.newSingleThreadExecutor(r -> {
                Thread t = new Thread(r, "Mapa do painel");
                t.setDaemon(true);
                return t;
            });
            cores();
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            gravar(0);
            if (escreve != null) escreve.close();
        });
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            try {
                tique(s);
            } catch (RuntimeException e) {
                System.err.println("[Mapa do painel] " + e);
            }
        });
    }

    private static String dimensao(ServerLevel m) {
        return m.dimension().identifier().getPath();
    }

    /** A tabela de cores do jogo, para a pagina pintar igual. */
    private static void cores() {
        StringBuilder s = new StringBuilder("[");
        for (int i = 0; i < 256; i++) s.append(i > 0 ? "," : "").append(MapColor.getColorFromPackedId(i) & 0xffffff);
        try {
            Files.createDirectories(pasta);
            Files.writeString(pasta.resolve("cores.json"), s.append(']'));
        } catch (IOException e) {
            System.err.println("[Mapa do painel] " + e);
        }
    }

    private static void tique(MinecraftServer s) {
        int agora = s.getTickCount();
        if (agora % 40 == 0) {
            for (ServerPlayer j : s.getPlayerList().getPlayers()) procurar(j, agora);
        }
        Pedaco p = FILA.poll();
        if (p != null) {
            NA_FILA.remove(p.chave());
            LevelChunk c = p.mundo.getChunkSource().getChunkNow(p.x, p.z);
            if (c != null) {
                desenhar(p, c, agora);
                FEITOS.put(p.chave(), agora);
            }
        }
        if (agora % 200 == 0) gravar(agora);
        if (agora % 12000 == 0) FEITOS.values().removeIf(t -> agora - t > DE_NOVO);
    }

    private static void procurar(ServerPlayer j, int agora) {
        int x = j.getBlockX() >> 4, z = j.getBlockZ() >> 4;
        for (int r = 0; r <= RAIO; r++) {
            for (int a = -r; a <= r; a++) {
                for (int b = -r; b <= r; b++) {
                    if (Math.max(Math.abs(a), Math.abs(b)) != r || a * a + b * b > RAIO * RAIO + 4) continue;
                    Pedaco p = new Pedaco(j.level(), x + a, z + b);
                    Integer fez = FEITOS.get(p.chave());
                    if (fez != null && agora - fez < DE_NOVO || p.mundo.getChunkSource().getChunkNow(p.x, p.z) == null) continue;
                    if (NA_FILA.add(p.chave())) FILA.add(p);
                }
            }
        }
    }

    private static void desenhar(Pedaco p, LevelChunk c, int agora) {
        Folha f = folha(dimensao(p.mundo) + "/" + (p.x >> 5) + "." + (p.z >> 5));
        f.uso = agora;
        f.mudou = true;
        boolean teto = p.mundo.dimensionType().hasCeiling();
        BlockPos.MutableBlockPos q = new BlockPos.MutableBlockPos();
        LevelChunk norte = p.mundo.getChunkSource().getChunkNow(p.x, p.z - 1);
        int bx = (p.x & 31) * 16, bz = (p.z & 31) * 16;
        for (int x = 0; x < 16; x++) {
            int antes = norte == null ? Integer.MIN_VALUE : topo(norte, x, 15, teto, q);
            for (int z = 0; z < 16; z++) {
                int y = topo(c, x, z, teto, q);
                BlockState e = c.getBlockState(q);
                MapColor cor = e.getMapColor(p.mundo, q);
                MapColor.Brightness luz;
                if (!e.getFluidState().isEmpty()) {
                    int fundo = 0;
                    while (fundo < 12 && !c.getBlockState(q.setY(y - fundo - 1)).getFluidState().isEmpty()) fundo++;
                    luz = fundo > 8 ? MapColor.Brightness.LOW : fundo > 3 ? MapColor.Brightness.NORMAL : MapColor.Brightness.HIGH;
                } else {
                    luz = antes == Integer.MIN_VALUE || y == antes ? MapColor.Brightness.NORMAL : y > antes ? MapColor.Brightness.HIGH : MapColor.Brightness.LOW;
                }
                antes = y;
                f.cores[(bz + z) * LADO + bx + x] = cor.getPackedId(luz);
                if ((x & 3) == 1 && (z & 3) == 1) {
                    String nome = c.getNoiseBiome((p.x << 2) + (x >> 2), y >> 2, (p.z << 2) + (z >> 2)).unwrapKey().map(k -> k.identifier().toString()).orElse("");
                    int n = f.nomes.indexOf(nome);
                    if (n < 0 && f.nomes.size() < 250) {
                        n = f.nomes.size();
                        f.nomes.add(nome);
                    }
                    f.bioma[(bz + z >> 2) * BIOMAS + (bx + x >> 2)] = (byte) (n + 1);
                }
            }
        }
    }

    /** O bloco que se ve de cima. No Nether, o primeiro chao abaixo do teto. Deixa a posicao dele em q. */
    private static int topo(LevelChunk c, int x, int z, boolean teto, BlockPos.MutableBlockPos q) {
        int gx = c.getPos().getMinBlockX() + x, gz = c.getPos().getMinBlockZ() + z, fim = c.getMinY();
        int y = teto ? 100 : c.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
        q.set(gx, y, gz);
        if (teto) while (y > fim && !c.getBlockState(q.setY(y)).isAir()) y--;
        while (y > fim && !aparece(c, c.getBlockState(q.setY(y)), q)) y--;
        return y;
    }

    /** Mato e flor cobririam a planicie de pontinhos. */
    private static boolean aparece(LevelChunk c, BlockState e, BlockPos p) {
        MapColor cor = e.getMapColor(c, p);
        return cor != MapColor.NONE && (cor != MapColor.PLANT || !e.getFluidState().isEmpty() || !e.getCollisionShape(c, p).isEmpty());
    }

    // ---- arquivos

    private static Folha folha(String chave) {
        return FOLHAS.computeIfAbsent(chave, k -> {
            Folha f = new Folha();
            Path arq = pasta.resolve(k + ".gz");
            if (Files.exists(arq)) {
                try (DataInputStream d = new DataInputStream(new GZIPInputStream(Files.newInputStream(arq)))) {
                    int n = d.readUnsignedByte();
                    for (int i = 0; i < n; i++) f.nomes.add(d.readUTF());
                    d.readFully(f.bioma);
                    d.readFully(f.cores);
                } catch (IOException e) {
                    System.err.println("[Mapa do painel] " + k + ": " + e);
                }
            }
            return f;
        });
    }

    private static void gravar(int agora) {
        FOLHAS.entrySet().removeIf(e -> {
            Folha f = e.getValue();
            if (f.mudou) {
                f.mudou = false;
                List<String> nomes = List.copyOf(f.nomes);
                byte[] bioma = f.bioma.clone(), cores = f.cores.clone();
                Path arq = pasta.resolve(e.getKey() + ".gz");
                escreve.execute(() -> salvar(arq, nomes, bioma, cores));
                return false;
            }
            return agora - f.uso > 1200;      // um minuto sem ninguem naquela regiao
        });
    }

    private static void salvar(Path arq, List<String> nomes, byte[] bioma, byte[] cores) {
        try {
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (DataOutputStream d = new DataOutputStream(new GZIPOutputStream(b))) {
                d.writeByte(nomes.size());
                for (String n : nomes) d.writeUTF(n);
                d.write(bioma);
                d.write(cores);
            }
            Files.createDirectories(arq.getParent());
            Path novo = arq.resolveSibling(arq.getFileName() + ".novo");
            Files.write(novo, b.toByteArray());
            Files.move(novo, arq, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            System.err.println("[Mapa do painel] " + e);
        }
    }
}
