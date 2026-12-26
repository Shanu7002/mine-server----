package minhaserver.pc;

import com.sun.jna.Function;
import com.sun.jna.Memory;
import com.sun.jna.platform.win32.COM.WbemcliUtil.WmiQuery;
import com.sun.jna.platform.win32.COM.WbemcliUtil.WmiResult;
import java.io.File;
import java.util.concurrent.TimeUnit;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import oshi.SystemInfo;
import oshi.hardware.CentralProcessor;
import oshi.hardware.GlobalMemory;
import oshi.util.platform.windows.WmiQueryHandler;

/**
 * Mede o PC a cada 5 segundos, so enquanto a pessoa esta num servidor que tem este mod. Em outros
 * servidores e no mundo sozinho nao mede nem manda nada. Um erro aqui nunca derruba o jogo.
 */
public final class Cliente implements ClientModInitializer {
    public enum Zona { TEMPERATURE }

    private static volatile boolean ligado;
    private static volatile int fps;
    private static boolean semNvidia, semZona;
    private static int[] nvidia = {-1, -1};

    @Override
    public void onInitializeClient() {
        Thread t = new Thread(Cliente::laco, "PC do jogador");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private static void laco() {
        CentralProcessor cpu = null;
        GlobalMemory mem = null;
        String nome = "";
        long[] antes = null;
        int erros = 0;
        for (long volta = 0; erros < 5; volta++) {
            try {
                Thread.sleep(5000);
                Minecraft jogo = Minecraft.getInstance();
                if (jogo == null) continue;
                jogo.execute(Cliente::olhar);
                if (!ligado) {
                    antes = null;
                    continue;
                }
                if (cpu == null) {
                    var pc = new SystemInfo().getHardware();
                    mem = pc.getMemory();
                    nome = pc.getProcessor().getProcessorIdentifier().getName().replaceAll("[^A-Za-z0-9 .()@+-]", "").trim();
                    if (nome.length() > 80) nome = nome.substring(0, 80);
                    cpu = pc.getProcessor();
                }
                if (antes == null) {
                    antes = cpu.getSystemCpuLoadTicks();
                    continue;
                }
                double uso = cpu.getSystemCpuLoadBetweenTicks(antes);
                antes = cpu.getSystemCpuLoadTicks();
                if (volta % 3 == 0) nvidia = nvidia();
                int[] energia = energia();
                File disco = FabricLoader.getInstance().getGameDir().toAbsolutePath().toFile();
                long total = mem.getTotal(), livre = mem.getAvailable();
                Dados d = new Dados(tempCpu(), nvidia[0], uso >= 0 ? (int) Math.round(uso * 100) : -1, nvidia[1],
                        (int) ((total - livre) >> 20), (int) (total >> 20), fps,
                        (int) ((disco.getTotalSpace() - disco.getUsableSpace()) >> 30), (int) (disco.getTotalSpace() >> 30),
                        energia[0], energia[1], nome);
                jogo.execute(() -> mandar(d));
                erros = 0;
            } catch (InterruptedException e) {
                return;
            } catch (Throwable e) {
                erros++;
                System.err.println("[PC do jogador] " + e);
            }
        }
    }

    // Estes dois rodam na linha principal do jogo.
    private static void olhar() {
        try {
            Minecraft jogo = Minecraft.getInstance();
            ligado = jogo.getConnection() != null && ClientPlayNetworking.canSend(Dados.TIPO);
            fps = jogo.getFps();
        } catch (Throwable e) {
            ligado = false;
        }
    }

    private static void mandar(Dados d) {
        try {
            if (Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(Dados.TIPO)) ClientPlayNetworking.send(d);
        } catch (Throwable e) {
            System.err.println("[PC do jogador] " + e);
        }
    }

    /** Zona de temperatura mais quente que o Windows mostra sem ser administrador. Muitos PCs nao mostram nenhuma. */
    private static int tempCpu() {
        if (semZona || !System.getProperty("os.name", "").startsWith("Windows")) return -1;
        int maior = -1;
        try {
            WmiQueryHandler wmi = WmiQueryHandler.createInstance();
            if (wmi == null) return -1;
            WmiResult<Zona> r = wmi.queryWMI(new WmiQuery<>("Win32_PerfFormattedData_Counters_ThermalZoneInformation", Zona.class));
            for (int i = 0; i < r.getResultCount(); i++) {
                if (r.getValue(Zona.TEMPERATURE, i) instanceof Number n) {
                    int c = (int) Math.round(n.doubleValue() - 273.15);
                    if (c >= 15 && c <= 115) maior = Math.max(maior, c);
                }
            }
        } catch (Throwable e) {
            System.err.println("[PC do jogador] temperatura: " + e);
        }
        if (maior < 0) semZona = true;
        return maior;
    }

    /** Se esta na tomada, e a carga da bateria. PC de mesa fica na tomada e sem bateria. */
    private static int[] energia() {
        try {
            if (!System.getProperty("os.name", "").startsWith("Windows")) return new int[] {-1, -1};
            Memory m = new Memory(12);
            if (Function.getFunction("kernel32", "GetSystemPowerStatus").invokeInt(new Object[] {m}) == 0) return new int[] {-1, -1};
            int tomada = m.getByte(0) == 0 || m.getByte(0) == 1 ? m.getByte(0) : -1, carga = m.getByte(2) & 255;
            return new int[] {tomada, (m.getByte(1) & 128) != 0 || carga > 100 ? -1 : carga};
        } catch (Throwable e) {
            return new int[] {-1, -1};
        }
    }

    /** Temperatura e uso da placa de video, pelo programa que vem com o driver da NVIDIA. */
    private static int[] nvidia() {
        int[] nada = {-1, -1};
        if (semNvidia) return nada;
        Process p = null;
        try {
            p = new ProcessBuilder("nvidia-smi", "--query-gpu=temperature.gpu,utilization.gpu", "--format=csv,noheader,nounits")
                    .redirectErrorStream(true).start();
            p.getOutputStream().close();
            if (p.waitFor(4, TimeUnit.SECONDS) && p.exitValue() == 0) {
                String[] v = new String(p.getInputStream().readAllBytes()).strip().split("\\R")[0].split(",");
                return new int[] {Integer.parseInt(v[0].strip()), Integer.parseInt(v[1].strip())};
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // Sem placa NVIDIA.
        } finally {
            if (p != null) p.destroy();
        }
        semNvidia = true;
        return nada;
    }
}
