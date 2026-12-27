package minhaserver.pc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/** Le a lista de sensores do LibreHardwareMonitor. */
final class Sensores {
    private int cpu = -1, cpuCerta = -1, gpu = -1, gpuCerta = -1;

    /** {processador, placa de video}, em graus, ou -1. */
    static int[] ler(String json) {
        Sensores s = new Sensores();
        s.andar(JsonParser.parseString(json));
        return new int[] {s.cpuCerta > 0 ? s.cpuCerta : s.cpu, s.gpuCerta > 0 ? s.gpuCerta : s.gpu};
    }

    private void andar(JsonElement e) {
        if (!(e instanceof JsonObject o)) return;
        if (o.get("Children") instanceof com.google.gson.JsonArray filhos) filhos.forEach(this::andar);
        if (!o.has("SensorId") || !"Temperature".equals(texto(o, "Type"))) return;
        String id = texto(o, "SensorId"), nome = texto(o, "Text");
        int graus = graus(texto(o, "Value"));
        if (graus < 1 || graus > 125 || nome.contains("Distance")) return;      // distancia ate o limite, e nao temperatura
        if (id.startsWith("/intelcpu/") || id.startsWith("/amdcpu/")) {
            cpu = Math.max(cpu, graus);
            if (nome.equals("CPU Package") || nome.contains("Tctl") || nome.contains("Tdie")) cpuCerta = Math.max(cpuCerta, graus);
        } else if (id.startsWith("/gpu-")) {
            gpu = Math.max(gpu, graus);
            if (nome.equals("GPU Core")) gpuCerta = Math.max(gpuCerta, graus);
        }
    }

    private static String texto(JsonObject o, String chave) {
        return o.has(chave) && o.get(chave).isJsonPrimitive() ? o.get(chave).getAsString() : "";
    }

    /** "62.0 °C", "62,0 °C" ou "143.6 °F", conforme o PC. */
    private static int graus(String v) {
        var m = java.util.regex.Pattern.compile("(-?\\d+(?:[.,]\\d+)?)").matcher(v);
        if (!m.find()) return -1;
        double n = Double.parseDouble(m.group(1).replace(',', '.'));
        return (int) Math.round(v.contains("F") ? (n - 32) / 1.8 : n);
    }
}
