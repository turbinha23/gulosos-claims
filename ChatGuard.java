package pt.gulosos.claims;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Anti-spam e filtro de palavras para o chat e para o /g. */
public class ChatGuard {

    public record Result(boolean allowed, String text, String reason) {}

    private static final Pattern LINK = Pattern.compile(
            "(?i)(https?://|www\\.)\\S+|\\b\\d{1,3}(\\.\\d{1,3}){3}\\b|\\b[a-z0-9-]+\\.(com|net|org|pt|br|gg|io|xyz|me|tk|club|fun)\\b");

    private final GulososClaims plugin;
    private final Map<UUID, Long> lastTime = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastText = new ConcurrentHashMap<>();

    public ChatGuard(GulososClaims plugin) { this.plugin = plugin; }

    public Result process(Player p, String text) {
        FileConfiguration c = plugin.getConfig();
        if (p.hasPermission("gulosos.chat.bypass") || p.hasPermission("gulosos.admin")) return new Result(true, text, null);

        long now = System.currentTimeMillis();
        UUID id = p.getUniqueId();
        String out = text;

        if (c.getBoolean("chat.antispam.ativo", true)) {
            Long last = lastTime.get(id);
            if (last != null && now - last < c.getLong("chat.antispam.intervalo-ms", 1500))
                return new Result(false, text, "Estás a escrever depressa demais. Espera um instante.");

            String norm = text.trim().toLowerCase();
            String prev = lastText.get(id);
            if (prev != null && prev.equals(norm) && last != null && now - last < c.getLong("chat.antispam.repetida-ms", 15000))
                return new Result(false, text, "Não repitas a mesma mensagem.");

            if (c.getBoolean("chat.antispam.bloquear-links", true) && LINK.matcher(text).find())
                return new Result(false, text, "Links e IPs não são permitidos no chat.");

            int letters = 0, upper = 0;
            for (char ch : text.toCharArray()) {
                if (Character.isLetter(ch)) { letters++; if (Character.isUpperCase(ch)) upper++; }
            }
            if (letters >= c.getInt("chat.antispam.caps-minimo", 8) && upper >= letters * 0.7) out = text.toLowerCase();
        }

        if (c.getBoolean("chat.filtro.ativo", true)) {
            for (String w : c.getStringList("chat.filtro.palavras")) {
                if (w == null || w.isBlank()) continue;
                // tolera espacos, pontos ou _ entre as letras (p.ex. "p a l a v r a")
                String regex = w.trim().chars()
                        .mapToObj(ch -> Pattern.quote(String.valueOf((char) ch)))
                        .collect(Collectors.joining("[\\s._-]*"));
                out = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher(out)
                        .replaceAll(m -> "*".repeat(m.group().length()));
            }
        }

        lastTime.put(id, now);
        lastText.put(id, text.trim().toLowerCase());
        return new Result(true, out, null);
    }
}
