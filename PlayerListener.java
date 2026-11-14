package pt.gulosos.claims;

import io.papermc.paper.chat.ChatRenderer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.Location;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/** Boas-vindas, entrar/sair de terrenos e chat (tags + pedidos de texto dos menus). */
public class PlayerListener implements Listener {

    private static final String[] TAG_ORDER = {"founder", "admin", "mod", "helper", "builder", "vip"};
    private static final String[] TAG_GLYPH = {Msg.TAG_FOUNDER, Msg.TAG_ADMIN, Msg.TAG_MOD,
            Msg.TAG_HELPER, Msg.TAG_BUILDER, Msg.TAG_VIP};

    private final GulososClaims plugin;
    private final Map<UUID, Integer> lastClaim = new HashMap<>();
    private final Map<UUID, Long> lastHint = new ConcurrentHashMap<>();

    public PlayerListener(GulososClaims plugin) { this.plugin = plugin; }

    // ---------- entrada / saida do servidor ----------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.clans().touch(p);
        Claim c = plugin.claims().getAt(p.getLocation());
        lastClaim.put(p.getUniqueId(), c == null ? -1 : c.id);
        if (plugin.getConfig().getBoolean("titulos.boas-vindas", true)) {
            // pequeno atraso para o resource pack ja estar carregado
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline())
                    Fx.typewriter(plugin, p, Msg.glyph(Msg.LOGO_24), "Bem-vindo, " + p.getName() + "!", NamedTextColor.YELLOW);
            }, 80L);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        lastClaim.remove(e.getPlayer().getUniqueId());
        plugin.cancelPrompt(e.getPlayer().getUniqueId());
    }

    // ---------- entrar / sair de terrenos ----------

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        if (!e.hasChangedBlock()) return;
        update(e.getPlayer(), e.getTo());
    }

    @EventHandler
    public void onTeleport(PlayerTeleportEvent e) {
        update(e.getPlayer(), e.getTo());
    }

    private void update(Player p, Location to) {
        Claim c = plugin.claims().getAt(to);
        int id = c == null ? -1 : c.id;
        int prev = lastClaim.getOrDefault(p.getUniqueId(), -1);
        if (id == prev) return;
        lastClaim.put(p.getUniqueId(), id);

        if (c != null) {
            boolean own = c.owner.equals(p.getUniqueId());
            if (plugin.getConfig().getBoolean("titulos.entrar-terreno", true)) {
                String text = own ? "O teu terreno" : "Terreno de " + c.ownerName;
                NamedTextColor col = own ? NamedTextColor.GREEN : NamedTextColor.YELLOW;
                String mode = plugin.getConfig().getString("titulos.entrar-terreno-modo", "subtitulo");
                if (mode.equalsIgnoreCase("actionbar")) {
                    p.sendActionBar(Msg.prefix().append(Component.text(text, col)));
                } else {
                    Fx.typewriterSub(plugin, p, text, col);
                }
            }
            if (own && !plugin.getConfig().getString("titulos.entrar-terreno-modo", "subtitulo").equalsIgnoreCase("actionbar")) {
                Msg.actionBar(p, "<gold><n> <dark_gray>| <gray>Blocos restantes: <white><rest>",
                        Msg.p("n", c.name), Msg.p("rest", plugin.claims().remainingBlocks(p.getUniqueId())));
            }
        } else {
            Claim old = plugin.claims().get(prev);
            if (old != null) {
                Msg.actionBar(p, "<gray>Saíste do terreno de <white><n>", Msg.p("n", old.ownerName));
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_CHIME, 0.5f, 0.7f);
            }
        }
    }

    // ---------- chat ----------

    /** Pedidos de texto feitos pelos menus (renomear, adicionar membro). */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onPrompt(AsyncChatEvent e) {
        Player p = e.getPlayer();
        Consumer<String> cb = plugin.takePrompt(p.getUniqueId());
        if (cb == null) return;
        e.setCancelled(true);
        String text = PlainTextComponentSerializer.plainText().serialize(e.message());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (text.equalsIgnoreCase("cancelar")) Msg.send(p, "<yellow>Cancelado.");
            else cb.accept(text);
        });
    }

    /** Chat: privado do cla, local (so quem esta perto) e formato com tags. */
    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onChat(AsyncChatEvent e) {
        Player src = e.getPlayer();

        // anti-spam e filtro de palavras
        String plain = PlainTextComponentSerializer.plainText().serialize(e.message());
        ChatGuard.Result guard = plugin.chatGuard().process(src, plain);
        if (!guard.allowed()) {
            e.setCancelled(true);
            Bukkit.getScheduler().runTask(plugin, () -> Msg.send(src, "<red><m>", Msg.p("m", guard.reason())));
            return;
        }
        if (!guard.text().equals(plain)) e.message(Component.text(guard.text()));

        Clan clan = plugin.clans().of(src.getUniqueId());

        // chat privado do cla
        if (clan != null && plugin.clans().inChatMode(src.getUniqueId())) {
            e.viewers().removeIf(a -> !(a instanceof Player v) || plugin.clans().of(v.getUniqueId()) != clan);
            e.renderer(ChatRenderer.viewerUnaware((source, name, message) ->
                    ClanCommand.clanLine(plugin.clans(), source, clan, message)));
            return;
        }

        // chat local: so ouve quem estiver perto (usa /g para todos)
        if (plugin.getConfig().getBoolean("chat.local.ativo", true)) {
            double r = plugin.getConfig().getDouble("chat.local.raio", 100);
            boolean adminSee = plugin.getConfig().getBoolean("chat.local.admin-ve-tudo", true);
            e.viewers().removeIf(a -> a instanceof Player v && !v.equals(src) && !canHear(src, v, r, adminSee));
            boolean heard = false;
            for (Audience a : e.viewers()) {
                if (a instanceof Player v && !v.equals(src)) { heard = true; break; }
            }
            if (!heard && Bukkit.getOnlinePlayers().size() > 1) hint(src);
        }

        if (!plugin.getConfig().getBoolean("chat.tags", true)) return;
        e.renderer(ChatRenderer.viewerUnaware((source, name, message) ->
                head(plugin, source, name).append(Component.text(": ", NamedTextColor.GRAY)).append(message)));
    }

    private boolean canHear(Player src, Player v, double r, boolean adminSee) {
        if (adminSee && v.hasPermission("gulosos.admin")) return true;
        return v.getWorld().equals(src.getWorld()) && v.getLocation().distanceSquared(src.getLocation()) <= r * r;
    }

    private void hint(Player src) {
        long now = System.currentTimeMillis();
        Long last = lastHint.get(src.getUniqueId());
        if (last != null && now - last < 15000) return;
        lastHint.put(src.getUniqueId(), now);
        Bukkit.getScheduler().runTask(plugin, () -> Msg.actionBar(src,
                "<gray>Ninguém por perto te ouviu. Usa <white>/g [mensagem]<gray> para falar com todos."));
    }

    /** Cabecalho de uma mensagem: tag do cargo + [CLA] + nome (com estilo para FOUNDER/ADMIN). */
    public static Component head(GulososClaims plugin, Player p, Component displayName) {
        int role = roleIndex(p);
        Component shown = displayName;
        if (plugin.getConfig().getBoolean("chat.nomes-especiais", true) && (role == 0 || role == 1)) {
            String plain = PlainTextComponentSerializer.plainText().serialize(displayName);
            shown = NameStyle.renderChat(plugin.styles().get(p), plain);
        }
        Component out = rankTag(plugin, p, role, 0, true).append(Component.text(" "));
        Component clanTag = plugin.clans().tagComponent(p.getUniqueId(), 0, true);
        if (clanTag != null) out = out.append(clanTag).append(Component.text(" "));
        return out.append(shown);
    }

    /** 0=founder 1=admin 2=mod 3=helper 4=builder 5=vip, -1=membro */
    public static int roleIndex(Player p) {
        for (int i = 0; i < TAG_ORDER.length; i++) {
            if (p.hasPermission("gulosos.tag." + TAG_ORDER[i])) return i;
        }
        return -1;
    }

    /** Tag do cargo: a placa da textura, ou (FOUNDER/ADMIN com estilo escolhido) texto com cor/animacao. */
    public static Component rankTag(GulososClaims plugin, Player p, int role, int t, boolean chat) {
        if (role == 0 || role == 1) {
            String st = plugin.styles().getTag(p);
            if (!st.equals("padrao")) {
                String label = role == 0 ? "FOUNDER" : "ADMIN";
                Component styled = chat ? ClanStyle.renderChat(st, label) : ClanStyle.render(st, label, t);
                return styled.decoration(TextDecoration.BOLD, true);
            }
        }
        return tagComponent(role);
    }

    public static Component tagComponent(int role) {
        return Msg.glyph(role >= 0 ? TAG_GLYPH[role] : Msg.TAG_MEMBRO);
    }
}
