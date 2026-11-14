package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Estilos da tag do cla: cor unica, gradiente de 2 cores ou animacao. */
public final class ClanStyle {

    public static final Map<String, Integer> COLORS = new LinkedHashMap<>();
    static {
        COLORS.put("vermelho", 0xFF5555);
        COLORS.put("laranja", 0xFFAA00);
        COLORS.put("amarelo", 0xFFFF55);
        COLORS.put("lima", 0x55FF55);
        COLORS.put("verde", 0x00AA00);
        COLORS.put("ciano", 0x55FFFF);
        COLORS.put("azul", 0x5555FF);
        COLORS.put("roxo", 0xAA00AA);
        COLORS.put("rosa", 0xFF55FF);
        COLORS.put("branco", 0xFFFFFF);
        COLORS.put("cinza", 0xAAAAAA);
    }

    public static final List<String> ANIMATED = List.of("ouro", "matrix", "glitch", "arcoiris", "fogo", "gelo", "neon");

    private ClanStyle() {}

    public static boolean isHex(String s) { return s != null && s.matches("#[0-9a-fA-F]{6}"); }

    public static String hex(int rgb) { return String.format("#%06X", rgb); }

    public static boolean valid(String style) {
        if (style == null) return false;
        if (style.startsWith("solid:")) return isHex(style.substring(6));
        if (style.startsWith("grad:")) {
            String[] p = style.substring(5).split(":");
            return p.length == 2 && isHex(p[0]) && isHex(p[1]);
        }
        return ANIMATED.contains(style);
    }

    /** Converte os argumentos de /clanestilo num estilo (ou null se invalido). */
    public static String parse(String[] args) {
        if (args.length == 0) return null;
        if (args.length >= 2 && isHex(args[0]) && isHex(args[1]))
            return "grad:" + args[0].toUpperCase() + ":" + args[1].toUpperCase();
        if (isHex(args[0])) return "solid:" + args[0].toUpperCase();
        String a = args[0].toLowerCase();
        Integer c = COLORS.get(a);
        if (c != null) return "solid:" + hex(c);
        if (ANIMATED.contains(a)) return a;
        return null;
    }

    private static int mix(int a, int b, double k) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - k) + ((b >> 16) & 255) * k);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - k) + ((b >> 8) & 255) * k);
        int bl = (int) Math.round((a & 255) * (1 - k) + (b & 255) * k);
        return (r << 16) | (g << 8) | bl;
    }

    /** t = passo da animacao (so conta nos estilos animados). */
    public static Component render(String style, String tag, int t) {
        if (style.startsWith("solid:")) {
            return Component.text(tag, TextColor.color(Integer.parseInt(style.substring(7), 16)));
        }
        if (style.startsWith("grad:")) {
            String[] p = style.substring(5).split(":");
            int a = Integer.parseInt(p[0].substring(1), 16), b = Integer.parseInt(p[1].substring(1), 16);
            Component out = Component.empty();
            int n = Math.max(1, tag.length() - 1);
            for (int i = 0; i < tag.length(); i++) {
                out = out.append(Component.text(String.valueOf(tag.charAt(i)), TextColor.color(mix(a, b, (double) i / n))));
            }
            return out;
        }
        return NameStyle.renderTag(style, tag, t);
    }

    public static Component renderChat(String style, String tag) {
        return render(style, tag, 40);
    }

    public static String describe(String style) {
        if (style.startsWith("solid:")) return "Cor " + style.substring(6);
        if (style.startsWith("grad:")) return "Gradiente " + style.substring(5).replace(":", " → ");
        NameStyle.Style s = NameStyle.find(style);
        return s == null ? style : s.nome() + " (animado)";
    }
}
