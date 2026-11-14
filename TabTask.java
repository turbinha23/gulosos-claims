package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Lista TAB: tag para todos e nome animado (estilo escolhido) para FOUNDER e ADMIN. */
public class TabTask extends BukkitRunnable {

    private final GulososClaims plugin;
    private final Map<UUID, Component> cache = new HashMap<>();
    private int tick = 0;

    public TabTask(GulososClaims plugin) { this.plugin = plugin; }

    @Override
    public void run() {
        tick++;
        for (Player p : Bukkit.getOnlinePlayers()) {
            int role = PlayerListener.roleIndex(p);
            String name = p.getName();
            Component styled = (role == 0 || role == 1)
                    ? NameStyle.render(plugin.styles().get(p), name, tick)
                    : Component.text(name);
            Component full = PlayerListener.rankTag(plugin, p, role, tick, false).append(Component.text(" "));
            Component clanTag = plugin.clans().tagComponent(p.getUniqueId(), tick, false);
            if (clanTag != null) full = full.append(clanTag).append(Component.text(" "));
            full = full.append(styled);
            if (!full.equals(cache.get(p.getUniqueId()))) {
                p.playerListName(full);
                cache.put(p.getUniqueId(), full);
            }
        }
        if (tick % 200 == 0) cache.keySet().removeIf(id -> Bukkit.getPlayer(id) == null);
    }
}
