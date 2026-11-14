package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/** Estilos de nome animados para FOUNDER e ADMIN. */
public final class NameStyle {

    public record Style(String id, String nome, Material material, String desc) {}

    public static final List<Style> STYLES = List.of(
            new Style("ouro", "Ouro Brilhante", Material.GOLD_INGOT, "Dourado com um brilho a varrer o nome."),
            new Style("matrix", "Matrix", Material.GREEN_CONCRETE, "Verde matrix a deslizar pelo nome."),
            new Style("glitch", "Glitch Hacker", Material.COMPARATOR, "Letras a falhar e a tremer."),
            new Style("terminal", "Terminal", Material.COMMAND_BLOCK, "O nome e escrito como num terminal."),
            new Style("decode", "Decifrar", Material.STRUCTURE_BLOCK, "Letras baralhadas que se decifram."),
            new Style("arcoiris", "Arco-iris", Material.FIREWORK_STAR, "Cores do arco-iris em movimento."),
            new Style("fogo", "Fogo", Material.BLAZE_POWDER, "Vermelho, laranja e amarelo a arder."),
            new Style("gelo", "Gelo", Material.PACKED_ICE, "Azul gelado com brilho."),
            new Style("neon", "Neon", Material.SEA_LANTERN, "Rosa e ciano neon a pulsar."),
            new Style("normal", "Normal", Material.WHITE_WOOL, "Nome branco, sem efeitos.")
    );

    private static final int[] GOLD   = {0xFFF3A0, 0xFFC61A, 0xFF8C00, 0xFFC61A};
    private static final int[] MATRIX = {0x00FF41, 0x00B32C, 0x007A1E, 0x00B32C};
    private static final int[] FIRE   = {0xFF2B00, 0xFF8C00, 0xFFD000, 0xFF8C00};
    private static final int[] ICE    = {0xFFFFFF, 0x9FE8FF, 0x3FA9F5, 0x9FE8FF};
    private static final int[] NEON   = {0xFF2BD6, 0x2BE8FF};
    private static final String GLITCH = "01#$%&@*<>/\\|=+";
    private static final String POOL = "01#$%&@*<>/\\|=+XZ";

    private NameStyle() {}

    public static Style find(String id) {
        for (Style s : STYLES) if (s.id().equals(id)) return s;
        return null;
    }

    // ---------- utilitarios de cor ----------

    private static int mix(int a, int b, double k) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    /** Gradiente ciclico: t repete-se de 0 a 1. */
    private static int at(int[] stops, double t) {
        t = t - Math.floor(t);
        double scaled = t * stops.length;
        int i = ((int) Math.floor(scaled)) % stops.length;
        int j = (i + 1) % stops.length;
        return mix(stops[i], stops[j], scaled - Math.floor(scaled));
    }

    private static int hsv(double h) {
        h = h - Math.floor(h);
        double s = 0.75, v = 1.0;
        int i = (int) (h * 6);
        double f = h * 6 - i;
        double p = v * (1 - s), q = v * (1 - f * s), t = v * (1 - (1 - f) * s);
        double r, g, b;
        switch (i % 6) {
            case 0: r = v; g = t; b = p; break;
            case 1: r = q; g = v; b = p; break;
            case 2: r = p; g = v; b = t; break;
            case 3: r = p; g = q; b = v; break;
            case 4: r = t; g = p; b = v; break;
            default: r = v; g = p; b = q;
        }
        return ((int) Math.round(r * 255) << 16) | ((int) Math.round(g * 255) << 8) | (int) Math.round(b * 255);
    }

    private static Component ch(String s, int color, boolean bold) {
        Component c = Component.text(s, TextColor.color(color));
        return bold ? c.decoration(TextDecoration.BOLD, true) : c;
    }

    /** Gradiente com brilho opcional a varrer o nome (shine = posicao em letras). */
    private static Component grad(String name, int[] stops, double phase, boolean bold, double shine) {
        Component out = Component.empty();
        int n = Math.max(1, name.length());
        for (int i = 0; i < name.length(); i++) {
            int c = at(stops, (double) i / n + phase);
            double d = Math.abs(i - shine);
            if (d < 2.0) c = mix(c, 0xFFFFFF, (1 - d / 2.0) * 0.85);
            out = out.append(ch(String.valueOf(name.charAt(i)), c, bold));
        }
        return out;
    }

    private static Component matrix(String name, double glitchChance, double phase, boolean flanks) {
        ThreadLocalRandom r = ThreadLocalRandom.current();
        Component out = Component.empty();
        if (flanks) out = out.append(Component.text("0", TextColor.color(0x007A1E)).decoration(TextDecoration.OBFUSCATED, true));
        int n = Math.max(1, name.length());
        for (int i = 0; i < name.length(); i++) {
            boolean glitch = glitchChance > 0 && r.nextDouble() < glitchChance;
            String s = glitch ? String.valueOf(GLITCH.charAt(r.nextInt(GLITCH.length()))) : String.valueOf(name.charAt(i));
            int c = glitch ? 0xB8FFCC : at(MATRIX, (double) i / n + phase);
            out = out.append(ch(s, c, false));
        }
        if (flanks) out = out.append(Component.text("1", TextColor.color(0x00FF41)).decoration(TextDecoration.OBFUSCATED, true));
        return out;
    }

    // ---------- renderizacao ----------

    /** t = passo da animacao (uma unidade ~ 0,15 s na lista TAB). */
    public static Component render(String id, String name, int t) {
        int n = Math.max(1, name.length());
        switch (id) {
            case "ouro":
                return grad(name, GOLD, t * 0.015, true, (t * 0.45) % (n + 10) - 3);
            case "matrix":
                return matrix(name, 0.0, -t * 0.02, false);
            case "glitch": {
                boolean burst = (t / 5) % 6 == 0;
                return matrix(name, burst ? 0.35 : 0.04, -t * 0.02, true);
            }
            case "terminal": {
                String full = "> " + name;
                int vis = Math.min(full.length(), t % (full.length() + 10));
                Component out = Component.empty();
                for (int i = 0; i < vis; i++) {
                    out = out.append(ch(String.valueOf(full.charAt(i)), i < 2 ? 0x00B32C : 0x00FF41, false));
                }
                if (vis < full.length() || (t / 3) % 2 == 0) out = out.append(ch("_", 0x00FF41, false));
                return out;
            }
            case "decode": {
                ThreadLocalRandom r = ThreadLocalRandom.current();
                int tt = t % (n * 2 + 14);
                Component out = Component.empty();
                for (int i = 0; i < name.length(); i++) {
                    boolean ok = tt >= i * 2 + 4;
                    String s = ok ? String.valueOf(name.charAt(i)) : String.valueOf(POOL.charAt(r.nextInt(POOL.length())));
                    out = out.append(ch(s, ok ? at(MATRIX, (double) i / n - t * 0.02) : 0x7CFFA0, false));
                }
                return out;
            }
            case "arcoiris": {
                Component out = Component.empty();
                for (int i = 0; i < name.length(); i++) {
                    out = out.append(ch(String.valueOf(name.charAt(i)), hsv((double) i / n + t * 0.03), false));
                }
                return out;
            }
            case "fogo":
                return grad(name, FIRE, -t * 0.05, false, -10);
            case "gelo":
                return grad(name, ICE, t * 0.01, false, (t * 0.4) % (n + 10) - 3);
            case "neon":
                return grad(name, NEON, t * 0.04, true, -10);
            default:
                return Component.text(name, NamedTextColor.WHITE);
        }
    }

    /** Para tags curtas (cla): como render, mas o glitch nao poe caracteres nos lados. */
    public static Component renderTag(String id, String tag, int t) {
        if (id.equals("glitch")) {
            boolean burst = (t / 5) % 6 == 0;
            return matrix(tag, burst ? 0.35 : 0.04, -t * 0.02, false);
        }
        return render(id, tag, t);
    }

    /** Versao para o chat: escolhe um instante em que o nome esta completo e legivel. */
    public static Component renderChat(String id, String name) {
        int n = name.length();
        int t;
        switch (id) {
            case "terminal": t = n + 2; break;
            case "decode": t = n * 2 + 6; break;
            default: t = ThreadLocalRandom.current().nextInt(400);
        }
        return render(id, name, t);
    }
}
