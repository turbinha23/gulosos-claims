package pt.gulosos.claims;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.List;

/** Regras de um duelo: so os dois adversarios lutam, nada se constroi/parte, kit fixo, sem comandos. */
public class DuelListener implements Listener {

    private final GulososClaims plugin;

    public DuelListener(GulososClaims plugin) { this.plugin = plugin; }

    private DuelManager dm() { return plugin.duels(); }

    private Player resolve(Entity damager) {
        if (damager instanceof Player p) return p;
        if (damager instanceof Projectile pr && pr.getShooter() instanceof Player p) return p;
        return null;
    }

    // ---------- entrar / sair ----------

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline()) dm().restoreBackupIfAny(p);
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        dm().onQuit(e.getPlayer());
    }

    // ---------- contagem: ninguem se mexe ----------

    @EventHandler
    public void onMove(PlayerMoveEvent e) {
        DuelManager.Duel d = dm().of(e.getPlayer().getUniqueId());
        if (d == null || d.state != DuelManager.State.COUNTDOWN) return;
        Location f = e.getFrom(), t = e.getTo();
        if (t == null) return;
        if (f.getX() != t.getX() || f.getZ() != t.getZ()) {
            Location n = f.clone();
            n.setYaw(t.getYaw());
            n.setPitch(t.getPitch());
            e.setTo(n);
        }
    }

    // ---------- comandos e itens ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onCommand(PlayerCommandPreprocessEvent e) {
        if (dm().of(e.getPlayer().getUniqueId()) == null) return;
        String msg = e.getMessage();
        String root = msg.length() > 1 ? msg.substring(1).split(" ")[0].toLowerCase() : "";
        if (root.contains(":")) root = root.substring(root.indexOf(':') + 1);
        List<String> allowed = plugin.getConfig().getStringList("duelos.comandos-permitidos");
        if (allowed.isEmpty()) allowed = List.of("duels", "duelos", "duel");
        if (allowed.contains(root)) return;
        e.setCancelled(true);
        Msg.send(e.getPlayer(), "<red>Não podes usar comandos durante um duelo. <gray>Usa <white>/duels desistir<gray> para sair.");
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onDrop(PlayerDropItemEvent e) {
        if (dm().of(e.getPlayer().getUniqueId()) != null) e.setCancelled(true);
    }

    // ---------- construcao ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlace(BlockPlaceEvent e) {
        DuelManager.Duel d = dm().of(e.getPlayer().getUniqueId());
        if (d == null) return;
        if (d.state != DuelManager.State.FIGHTING || !d.preset.colocaveis().contains(e.getBlockPlaced().getType())) {
            e.setCancelled(true);
            return;
        }
        d.placed.putIfAbsent(e.getBlockPlaced().getLocation(), e.getBlockReplacedState().getBlockData());
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBreak(BlockBreakEvent e) {
        DuelManager.Duel d = dm().of(e.getPlayer().getUniqueId());
        if (d == null) return;
        if (d.state == DuelManager.State.FIGHTING && d.placed.containsKey(e.getBlock().getLocation())) {
            e.setDropItems(false);
            return;
        }
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onExplode(EntityExplodeEvent e) {
        if (dm().inArena(e.getLocation())) e.blockList().clear();
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBlockExplode(BlockExplodeEvent e) {
        if (dm().inArena(e.getBlock().getLocation())) e.blockList().clear();
    }

    // ---------- combate ----------

    @EventHandler(priority = EventPriority.HIGH)
    public void onHit(EntityDamageByEntityEvent e) {
        Player attacker = resolve(e.getDamager());
        Player victim = e.getEntity() instanceof Player v ? v : null;
        DuelManager.Duel da = attacker == null ? null : dm().of(attacker.getUniqueId());
        DuelManager.Duel dv = victim == null ? null : dm().of(victim.getUniqueId());
        if (da == null && dv == null) return;

        // adversarios a lutar um com o outro
        if (da != null && da == dv && !attacker.equals(victim)) {
            if (da.state != DuelManager.State.FIGHTING) e.setCancelled(true);
            return;
        }
        // dano de explosoes de cristais, TNT, etc. a quem esta no duelo
        if (attacker == null) return;
        // qualquer outra combinacao com um duelista e proibida (menos bater em cristais)
        if (da != null && victim == null && e.getEntity() instanceof EnderCrystal) return;
        e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        DuelManager.Duel d = dm().of(p.getUniqueId());
        if (d == null) return;
        if (d.state != DuelManager.State.FIGHTING) {
            e.setCancelled(true);
            return;
        }
        if (p.getHealth() - e.getFinalDamage() > 0) return;
        // golpe mortal: se tiver totem deixa o jogo tratar; senao termina o duelo sem morrer
        Material main = p.getInventory().getItemInMainHand().getType();
        Material off = p.getInventory().getItemInOffHand().getType();
        if (main == Material.TOTEM_OF_UNDYING || off == Material.TOTEM_OF_UNDYING) return;
        e.setCancelled(true);
        dm().finish(d, d.other(p.getUniqueId()), p.getUniqueId(), "morte");
    }

    /** Rede de seguranca: se mesmo assim morrer (ex.: /kill), nao perde o inventario. */
    @EventHandler(priority = EventPriority.HIGH)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        DuelManager.Duel d = dm().of(p.getUniqueId());
        if (d == null) return;
        e.setKeepInventory(true);
        e.setKeepLevel(true);
        e.getDrops().clear();
        e.setDroppedExp(0);
        e.deathMessage(null);
        dm().finish(d, d.other(p.getUniqueId()), p.getUniqueId(), "morte");
    }
}
