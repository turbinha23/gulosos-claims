package pt.gulosos.claims;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Duelos 1v1: desafios, arenas, kits, apostas (em blocos de terreno) e estatisticas. */
public class DuelManager {

    public enum State { COUNTDOWN, FIGHTING, ENDED }

    public record Challenge(UUID from, UUID to, DuelPreset preset, int bet, long expires) {}

    public static class Stat {
        public String name = "?";
        public int wins, losses, streak, best;
    }

    /** Estado do jogador antes do duelo (para o devolver exatamente como estava). */
    public static class Snapshot {
        ItemStack[] contents = new ItemStack[41];
        double health = 20;
        int food = 20, level = 0;
        float saturation = 5, exp = 0;
        GameMode mode = GameMode.SURVIVAL;
        Location loc;
        List<PotionEffect> effects = new ArrayList<>();

        static Snapshot capture(Player p) {
            Snapshot s = new Snapshot();
            ItemStack[] arr = p.getInventory().getContents();
            for (int i = 0; i < arr.length && i < 41; i++) s.contents[i] = arr[i] == null ? null : arr[i].clone();
            s.health = p.getHealth();
            s.food = p.getFoodLevel();
            s.saturation = p.getSaturation();
            s.level = p.getLevel();
            s.exp = p.getExp();
            s.mode = p.getGameMode();
            s.loc = p.getLocation().clone();
            s.effects = new ArrayList<>(p.getActivePotionEffects());
            return s;
        }

        void apply(Player p) {
            p.closeInventory();
            for (PotionEffect ef : p.getActivePotionEffects()) p.removePotionEffect(ef.getType());
            if (loc != null && loc.getWorld() != null) p.teleport(loc);
            p.getInventory().setContents(contents);
            p.setLevel(level);
            p.setExp(exp);
            p.setFoodLevel(food);
            p.setSaturation(saturation);
            p.setFireTicks(0);
            p.setFallDistance(0f);
            for (PotionEffect ef : effects) p.addPotionEffect(ef);
            p.setGameMode(mode == null ? GameMode.SURVIVAL : mode);
            p.setHealth(Math.max(1.0, Math.min(20.0, health)));
            p.updateInventory();
        }

        void save(File f) {
            YamlConfiguration y = new YamlConfiguration();
            y.set("contents", new ArrayList<>(Arrays.asList(contents)));
            y.set("health", health);
            y.set("food", food);
            y.set("saturation", (double) saturation);
            y.set("level", level);
            y.set("exp", (double) exp);
            y.set("mode", mode.name());
            y.set("loc", loc);
            try {
                f.getParentFile().mkdirs();
                y.save(f);
            } catch (IOException ignored) {}
        }

        static Snapshot load(File f) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(f);
            Snapshot s = new Snapshot();
            List<?> l = y.getList("contents");
            if (l != null) {
                for (int i = 0; i < l.size() && i < 41; i++) {
                    Object o = l.get(i);
                    s.contents[i] = o instanceof ItemStack is ? is : null;
                }
            }
            s.health = y.getDouble("health", 20);
            s.food = y.getInt("food", 20);
            s.saturation = (float) y.getDouble("saturation", 5);
            s.level = y.getInt("level", 0);
            s.exp = (float) y.getDouble("exp", 0);
            try { s.mode = GameMode.valueOf(y.getString("mode", "SURVIVAL")); } catch (IllegalArgumentException ex) { s.mode = GameMode.SURVIVAL; }
            s.loc = y.getLocation("loc");
            return s;
        }
    }

    public static class Duel {
        public final UUID a, b;
        public final DuelPreset preset;
        public final int bet;
        public final DuelArena arena;
        public volatile State state = State.COUNTDOWN;
        public final Map<UUID, Snapshot> snaps = new HashMap<>();
        public final Map<UUID, String> names = new HashMap<>();
        public final Map<Location, BlockData> placed = new HashMap<>();
        public final Set<UUID> restored = new HashSet<>();
        public BukkitTask timer;

        Duel(UUID a, UUID b, DuelPreset preset, int bet, DuelArena arena) {
            this.a = a; this.b = b; this.preset = preset; this.bet = bet; this.arena = arena;
        }

        public UUID other(UUID id) { return id.equals(a) ? b : a; }
        public String nameOf(UUID id) { return names.getOrDefault(id, "?"); }
    }

    private final GulososClaims plugin;
    private final File arenasFile, statsFile, backupDir;
    private final Map<String, DuelArena> arenas = new LinkedHashMap<>();
    private final Map<UUID, Duel> byPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, Challenge> pending = new ConcurrentHashMap<>();
    private final Map<UUID, Stat> stats = new HashMap<>();

    public DuelManager(GulososClaims plugin) {
        this.plugin = plugin;
        this.arenasFile = new File(plugin.getDataFolder(), "duelos.yml");
        this.statsFile = new File(plugin.getDataFolder(), "duelos-stats.yml");
        this.backupDir = new File(plugin.getDataFolder(), "duelos-backup");
        loadArenas();
        loadStats();
    }

    private int cfg(String path, int def) { return plugin.getConfig().getInt(path, def); }

    // ---------- consultas ----------

    public Duel of(UUID id) { return byPlayer.get(id); }
    public boolean inDuel(UUID id) { return byPlayer.containsKey(id); }
    public Collection<DuelArena> arenas() { return arenas.values(); }

    public boolean anyReadyArena() {
        for (DuelArena a : arenas.values()) if (a.ready()) return true;
        return false;
    }

    private DuelArena freeArena() {
        for (DuelArena a : arenas.values()) if (a.ready() && !a.inUse) return a;
        return null;
    }

    /** true se o local esta perto de uma arena com duelo a decorrer. */
    public boolean inArena(Location l) {
        double r = cfg("duelos.raio-arena", 60);
        for (Duel d : byPlayer.values()) {
            Location c = d.arena.center();
            if (c.getWorld() != null && c.getWorld().equals(l.getWorld()) && c.distanceSquared(l) <= r * r) return true;
        }
        return false;
    }

    private File backupFile(UUID id) { return new File(backupDir, id + ".yml"); }

    // ---------- desafios ----------

    public String challenge(Player from, Player to, DuelPreset preset, int bet) {
        if (!plugin.getConfig().getBoolean("duelos.ativo", true)) return "<red>Os duelos estão desativados.";
        if (from.equals(to)) return "<red>Não te podes desafiar a ti.";
        if (inDuel(from.getUniqueId())) return "<red>Já estás num duelo.";
        if (inDuel(to.getUniqueId())) return "<red>Esse jogador já está num duelo.";
        if (!anyReadyArena()) return "<red>Ainda não há arenas de duelo configuradas. Avisa um admin.";
        int max = cfg("duelos.aposta-max-blocos", 5000);
        if (bet < 0 || bet > max) return "<red>A aposta tem de ser entre 1 e " + max + " blocos.";
        if (bet > 0 && plugin.claims().remainingBlocks(from.getUniqueId()) < bet)
            return "<red>Não tens blocos de terreno suficientes para essa aposta.";

        long ttl = cfg("duelos.desafio-expira-segundos", 30) * 1000L;
        Challenge c = new Challenge(from.getUniqueId(), to.getUniqueId(), preset, bet, System.currentTimeMillis() + ttl);
        pending.put(to.getUniqueId(), c);

        String aposta = bet > 0 ? "apostado: " + bet + " blocos" : "sem aposta";
        Msg.send(from, "<green>Desafio enviado a <white><n></white> <gray>(<preset>, <aposta>). Expira em <seg> segundos.",
                Msg.p("n", to.getName()), Msg.p("preset", preset.nome()), Msg.p("aposta", aposta), Msg.p("seg", ttl / 1000));
        to.sendMessage(Msg.prefix().append(Msg.mm("<white><n></white> desafiou-te para um duelo <gold><preset></gold> <dark_gray>(<aposta>)",
                Msg.p("n", from.getName()), Msg.p("preset", preset.nome()), Msg.p("aposta", aposta))));
        Component yes = Component.text("[ACEITAR]", NamedTextColor.GREEN, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/duels aceitar"))
                .hoverEvent(HoverEvent.showText(Component.text("Aceitar o duelo")));
        Component no = Component.text("[RECUSAR]", NamedTextColor.RED, TextDecoration.BOLD)
                .clickEvent(ClickEvent.runCommand("/duels recusar"))
                .hoverEvent(HoverEvent.showText(Component.text("Recusar o duelo")));
        to.sendMessage(Msg.prefix().append(yes).append(Component.text("  ")).append(no));
        to.playSound(to.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (pending.get(to.getUniqueId()) == c) {
                pending.remove(to.getUniqueId());
                Player f = Bukkit.getPlayer(c.from());
                if (f != null) Msg.send(f, "<yellow>O desafio a <white><n></white> expirou.", Msg.p("n", to.getName()));
            }
        }, ttl / 50);
        return null;
    }

    public String accept(Player p) {
        Challenge c = pending.get(p.getUniqueId());
        if (c == null || c.expires() < System.currentTimeMillis()) {
            pending.remove(p.getUniqueId());
            return "<red>Não tens nenhum desafio pendente.";
        }
        Player from = Bukkit.getPlayer(c.from());
        if (from == null) {
            pending.remove(p.getUniqueId());
            return "<red>Quem te desafiou já não está online.";
        }
        if (inDuel(p.getUniqueId()) || inDuel(from.getUniqueId())) return "<red>Um de vocês já está num duelo.";
        if (c.bet() > 0) {
            if (plugin.claims().remainingBlocks(p.getUniqueId()) < c.bet())
                return "<red>Não tens blocos de terreno suficientes para a aposta (" + c.bet() + ").";
            if (plugin.claims().remainingBlocks(from.getUniqueId()) < c.bet())
                return "<red>O desafiante já não tem blocos suficientes para a aposta.";
        }
        DuelArena arena = freeArena();
        if (arena == null) return "<red>Todas as arenas estão ocupadas. Tenta daqui a um momento.";
        pending.remove(p.getUniqueId());
        start(from, p, c.preset(), c.bet(), arena);
        return null;
    }

    public void decline(Player p) {
        Challenge c = pending.remove(p.getUniqueId());
        if (c == null) { Msg.send(p, "<gray>Não tens nenhum desafio pendente."); return; }
        Msg.send(p, "<yellow>Desafio recusado.");
        Player f = Bukkit.getPlayer(c.from());
        if (f != null) Msg.send(f, "<red><n></red> recusou o teu desafio.", Msg.p("n", p.getName()));
    }

    // ---------- inicio ----------

    private void start(Player from, Player to, DuelPreset preset, int bet, DuelArena arena) {
        Duel d = new Duel(from.getUniqueId(), to.getUniqueId(), preset, bet, arena);
        d.names.put(from.getUniqueId(), from.getName());
        d.names.put(to.getUniqueId(), to.getName());
        arena.inUse = true;
        byPlayer.put(d.a, d);
        byPlayer.put(d.b, d);

        for (Player pl : List.of(from, to)) {
            Snapshot s = Snapshot.capture(pl);
            d.snaps.put(pl.getUniqueId(), s);
            s.save(backupFile(pl.getUniqueId())); // copia de seguranca (crash/reinicio)
        }
        prepare(from, arena.s1, preset);
        prepare(to, arena.s2, preset);

        int secs = Math.max(1, cfg("duelos.contagem-segundos", 5));
        int maxSec = Math.max(30, cfg("duelos.duracao-max-segundos", 300));
        d.timer = new BukkitRunnable() {
            int left = secs;
            int fought = 0;

            @Override public void run() {
                if (d.state == State.ENDED) { cancel(); return; }
                if (d.state == State.COUNTDOWN) {
                    if (left > 0) {
                        for (UUID id : List.of(d.a, d.b)) {
                            Player pl = Bukkit.getPlayer(id);
                            if (pl == null) continue;
                            Fx.title(pl, Component.text(String.valueOf(left), NamedTextColor.YELLOW),
                                    Component.text(preset.nome() + (bet > 0 ? "  •  " + bet + " blocos" : ""), NamedTextColor.GRAY), 0, 22, 0);
                            pl.playSound(pl.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 0.8f + (secs - left) * 0.1f);
                        }
                        left--;
                        return;
                    }
                    d.state = State.FIGHTING;
                    for (UUID id : List.of(d.a, d.b)) {
                        Player pl = Bukkit.getPlayer(id);
                        if (pl == null) continue;
                        Fx.title(pl, Component.text("LUTA!", NamedTextColor.GREEN, TextDecoration.BOLD),
                                Component.text("Boa sorte!", NamedTextColor.GRAY), 0, 25, 5);
                        pl.playSound(pl.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.4f, 1.2f);
                    }
                    return;
                }
                fought++;
                if (fought >= maxSec) {
                    finish(d, null, null, "o tempo acabou");
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void prepare(Player p, Location loc, DuelPreset preset) {
        p.closeInventory();
        p.leaveVehicle();
        p.setGameMode(GameMode.SURVIVAL);
        for (PotionEffect ef : p.getActivePotionEffects()) p.removePotionEffect(ef.getType());
        p.teleport(loc);
        preset.give(p);
        p.setHealth(20.0);
        p.setFoodLevel(20);
        p.setSaturation(20f);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setLevel(0);
        p.setExp(0f);
        p.updateInventory();
    }

    // ---------- fim ----------

    /** winner/loser = null para empate. */
    public void finish(Duel d, UUID winner, UUID loser, String reason) {
        if (d.state == State.ENDED) return;
        d.state = State.ENDED;
        if (d.timer != null) d.timer.cancel();

        if (winner != null && loser != null) {
            Stat w = stat(winner, d.nameOf(winner)), l = stat(loser, d.nameOf(loser));
            w.wins++; w.streak++; w.best = Math.max(w.best, w.streak);
            l.losses++; l.streak = 0;
            saveStats();
            if (d.bet > 0) {
                plugin.claims().addBonus(loser, -d.bet);
                plugin.claims().addBonus(winner, d.bet);
            }
            Bukkit.getServer().sendMessage(Msg.prefix().append(Msg.mm(
                    "<gold><w></gold> venceu <white><l></white> num duelo de <yellow><preset></yellow><extra>",
                    Msg.p("w", d.nameOf(winner)), Msg.p("l", d.nameOf(loser)), Msg.p("preset", d.preset.nome()),
                    Msg.p("extra", d.bet > 0 ? " e ganhou " + d.bet + " blocos de terreno!" : "!"))));
            Player pw = Bukkit.getPlayer(winner), pl = Bukkit.getPlayer(loser);
            if (pw != null) {
                Fx.title(pw, Component.text("VITÓRIA!", NamedTextColor.GOLD, TextDecoration.BOLD),
                        Component.text(d.bet > 0 ? "+" + d.bet + " blocos" : "Bom duelo!", NamedTextColor.YELLOW), 5, 50, 10);
                pw.playSound(pw.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                pw.getWorld().spawnParticle(Particle.FIREWORK, pw.getLocation().add(0, 1, 0), 40, 0.5, 0.8, 0.5, 0.1);
            }
            if (pl != null) {
                Fx.title(pl, Component.text("DERROTA", NamedTextColor.RED, TextDecoration.BOLD),
                        Component.text(d.bet > 0 ? "-" + d.bet + " blocos" : "Na próxima!", NamedTextColor.GRAY), 5, 50, 10);
                pl.playSound(pl.getLocation(), Sound.ENTITY_VILLAGER_NO, 1f, 0.8f);
            }
        } else {
            for (UUID id : List.of(d.a, d.b)) {
                Player pl = Bukkit.getPlayer(id);
                if (pl != null) {
                    Msg.send(pl, "<yellow>Duelo terminado em empate: <reason>. Não houve aposta.", Msg.p("reason", reason));
                    Fx.title(pl, Component.text("EMPATE", NamedTextColor.YELLOW, TextDecoration.BOLD), Component.text(reason, NamedTextColor.GRAY), 5, 40, 10);
                }
            }
        }
        if (plugin.isEnabled()) Bukkit.getScheduler().runTaskLater(plugin, () -> cleanup(d), 60L);
        else cleanup(d);
    }

    private void cleanup(Duel d) {
        for (Map.Entry<Location, BlockData> en : d.placed.entrySet()) en.getKey().getBlock().setBlockData(en.getValue());
        d.placed.clear();

        Location c = d.arena.center();
        World w = c.getWorld();
        if (w != null) {
            double r = cfg("duelos.raio-arena", 60);
            for (Entity en : w.getNearbyEntities(c, r, r, r)) {
                if (en instanceof EnderCrystal || en instanceof Item || en instanceof Projectile) en.remove();
            }
        }
        for (UUID id : List.of(d.a, d.b)) restore(d, id);
        d.arena.inUse = false;
    }

    private void restore(Duel d, UUID id) {
        if (!d.restored.add(id)) return;
        byPlayer.remove(id);
        Snapshot s = d.snaps.get(id);
        Player p = Bukkit.getPlayer(id);
        if (p == null || s == null) return; // fica a copia de seguranca; restaura quando voltar a entrar
        if (p.isDead() && plugin.isEnabled()) {
            p.spigot().respawn();
            Bukkit.getScheduler().runTaskLater(plugin, () -> applyAndClear(id, s), 3L);
        } else {
            applyAndClear(id, s);
        }
    }

    private void applyAndClear(UUID id, Snapshot s) {
        Player p = Bukkit.getPlayer(id);
        if (p == null) return;
        s.apply(p);
        backupFile(id).delete();
    }

    /** Jogador saiu do servidor: perde o duelo e recebe o inventario de volta. */
    public void onQuit(Player p) {
        UUID id = p.getUniqueId();
        pending.remove(id);
        pending.values().removeIf(c -> c.from().equals(id));
        Duel d = byPlayer.get(id);
        if (d == null) return;
        if (d.state != State.ENDED) finish(d, d.other(id), id, "desistência");
        Snapshot s = d.snaps.get(id);
        if (s != null && d.restored.add(id)) {
            try {
                s.apply(p);
                backupFile(id).delete();
            } catch (Exception ex) {
                plugin.getLogger().warning("Nao foi possivel restaurar " + p.getName() + " ao sair: " + ex.getMessage());
            }
            byPlayer.remove(id);
        }
    }

    /** Ao entrar: se ficou um inventario guardado (crash/reinicio durante um duelo), devolve-o. */
    public void restoreBackupIfAny(Player p) {
        if (inDuel(p.getUniqueId())) return;
        File f = backupFile(p.getUniqueId());
        if (!f.exists()) return;
        Snapshot s = Snapshot.load(f);
        s.apply(p);
        f.delete();
        Msg.send(p, "<yellow>O teu inventário de antes do duelo foi restaurado.");
    }

    /** Desligar o plugin: termina os duelos e devolve tudo a toda a gente. */
    public void shutdown() {
        for (Duel d : new HashSet<>(byPlayer.values())) {
            d.state = State.ENDED;
            if (d.timer != null) d.timer.cancel();
            cleanup(d);
        }
        saveStats();
    }

    // ---------- estatisticas ----------

    public Stat stat(UUID id, String name) {
        Stat s = stats.computeIfAbsent(id, k -> new Stat());
        if (name != null) s.name = name;
        return s;
    }

    public Stat statOf(UUID id) { return stats.get(id); }
    public Map<UUID, Stat> allStats() { return stats; }

    private void saveStats() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, Stat> e : stats.entrySet()) {
            String p = "stats." + e.getKey();
            y.set(p + ".nome", e.getValue().name);
            y.set(p + ".vitorias", e.getValue().wins);
            y.set(p + ".derrotas", e.getValue().losses);
            y.set(p + ".serie", e.getValue().streak);
            y.set(p + ".melhor", e.getValue().best);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(statsFile);
        } catch (IOException ex) {
            plugin.getLogger().severe("Erro a guardar duelos-stats.yml: " + ex.getMessage());
        }
    }

    private void loadStats() {
        if (!statsFile.exists()) return;
        ConfigurationSection s = YamlConfiguration.loadConfiguration(statsFile).getConfigurationSection("stats");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            try {
                ConfigurationSection c = s.getConfigurationSection(k);
                if (c == null) continue;
                Stat st = new Stat();
                st.name = c.getString("nome", "?");
                st.wins = c.getInt("vitorias");
                st.losses = c.getInt("derrotas");
                st.streak = c.getInt("serie");
                st.best = c.getInt("melhor");
                stats.put(UUID.fromString(k), st);
            } catch (IllegalArgumentException ignored) {}
        }
    }

    // ---------- arenas (admin) ----------

    public String createArena(String name) {
        if (!name.matches("[A-Za-z0-9_]{2,16}")) return "<red>Nome inválido (2 a 16 letras, números ou _).";
        if (arenas.containsKey(name.toLowerCase())) return "<red>Já existe uma arena com esse nome.";
        arenas.put(name.toLowerCase(), new DuelArena(name));
        saveArenas();
        return null;
    }

    public String setSpawn(String name, int which, Location l) {
        DuelArena a = arenas.get(name.toLowerCase());
        if (a == null) return "<red>Essa arena não existe.";
        if (a.inUse) return "<red>A arena está a ser usada.";
        if (which == 1) a.s1 = l.clone(); else a.s2 = l.clone();
        saveArenas();
        return null;
    }

    public String removeArena(String name) {
        DuelArena a = arenas.get(name.toLowerCase());
        if (a == null) return "<red>Essa arena não existe.";
        if (a.inUse) return "<red>A arena está a ser usada.";
        arenas.remove(name.toLowerCase());
        saveArenas();
        return null;
    }

    private void saveArenas() {
        YamlConfiguration y = new YamlConfiguration();
        for (DuelArena a : arenas.values()) {
            String p = "arenas." + a.name.toLowerCase();
            y.set(p + ".nome", a.name);
            if (a.s1 != null) y.set(p + ".s1", a.s1);
            if (a.s2 != null) y.set(p + ".s2", a.s2);
        }
        try {
            plugin.getDataFolder().mkdirs();
            y.save(arenasFile);
        } catch (IOException ex) {
            plugin.getLogger().severe("Erro a guardar duelos.yml: " + ex.getMessage());
        }
    }

    private void loadArenas() {
        if (!arenasFile.exists()) return;
        ConfigurationSection s = YamlConfiguration.loadConfiguration(arenasFile).getConfigurationSection("arenas");
        if (s == null) return;
        for (String k : s.getKeys(false)) {
            ConfigurationSection c = s.getConfigurationSection(k);
            if (c == null) continue;
            DuelArena a = new DuelArena(c.getString("nome", k));
            a.s1 = c.getLocation("s1");
            a.s2 = c.getLocation("s2");
            arenas.put(k, a);
        }
    }
}
