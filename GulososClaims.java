package pt.gulosos.claims;

import org.bukkit.Material;
import org.bukkit.ServerLinks;
import org.bukkit.Sound;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.net.URI;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class GulososClaims extends JavaPlugin {

    private ClaimManager claims;
    private Menus menus;
    private ShovelListener shovel;
    private StyleManager styles;
    private ChatGuard chatGuard;
    private DuelManager duels;
    private DuelMenus duelMenus;
    private ClanManager clans2;
    private ClanMenus clanMenus;
    private final Map<UUID, Consumer<String>> prompts = new ConcurrentHashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true); // acrescenta opcoes novas ao config.yml existente
        saveConfig();
        claims = new ClaimManager(this);
        menus = new Menus(this);
        shovel = new ShovelListener(this);
        styles = new StyleManager(this);
        chatGuard = new ChatGuard(this);
        duels = new DuelManager(this);
        duelMenus = new DuelMenus(this);
        clans2 = new ClanManager(this);
        clanMenus = new ClanMenus(this);

        getServer().getPluginManager().registerEvents(shovel, this);
        getServer().getPluginManager().registerEvents(new ProtectionListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayerListener(this), this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new DuelListener(this), this);

        Commands handler = new Commands(this);
        for (String c : new String[]{"claim", "blocos", "terrenos", "estilo", "estilotag", "g"}) {
            PluginCommand pc = getCommand(c);
            if (pc != null) {
                pc.setExecutor(handler);
                pc.setTabCompleter(handler);
            }
        }

        DuelCommand duelHandler = new DuelCommand(this);
        PluginCommand duelCmd = getCommand("duels");
        if (duelCmd != null) {
            duelCmd.setExecutor(duelHandler);
            duelCmd.setTabCompleter(duelHandler);
        }

        ClanCommand clanHandler = new ClanCommand(this);
        for (String c : new String[]{"clan", "clanestilo", "cc"}) {
            PluginCommand pc = getCommand(c);
            if (pc != null) {
                pc.setExecutor(clanHandler);
                pc.setTabCompleter(clanHandler);
            }
        }

        // +blocos por tempo jogado e gravacao automatica, de minuto a minuto
        getServer().getScheduler().runTaskTimer(this, () -> {
            claims.accrueOnline();
            claims.saveIfDirty();
            clans2.saveIfDirty();
        }, 1200L, 1200L);

        if (getConfig().getBoolean("tab.ativo", true)) {
            new TabTask(this).runTaskTimer(this, 20L, 3L);
        }

        registerServerLinks();

        getLogger().info("GulososClaims ativo.");
    }

    @Override
    public void onDisable() {
        if (duels != null) duels.shutdown();
        if (claims != null) claims.save();
        if (clans2 != null) clans2.save();
    }

    /** Botoes do menu de pausa (ESC > "Server Links"), definidos em config.yml > links. */
    private void registerServerLinks() {
        try {
            ServerLinks links = getServer().getServerLinks();
            for (Map<?, ?> m : getConfig().getMapList("links")) {
                Object nome = m.get("nome");
                Object url = m.get("url");
                if (nome == null || url == null || url.toString().isBlank()) continue;
                links.addLink(nome.toString(), URI.create(url.toString().trim()));
            }
        } catch (Exception e) {
            getLogger().warning("Nao consegui registar os links do menu: " + e.getMessage());
        }
    }

    public ClaimManager claims() { return claims; }
    public Menus menus() { return menus; }
    public ShovelListener shovel() { return shovel; }
    public StyleManager styles() { return styles; }
    public ChatGuard chatGuard() { return chatGuard; }
    public DuelManager duels() { return duels; }
    public DuelMenus duelMenus() { return duelMenus; }
    public ClanManager clans() { return clans2; }
    public ClanMenus clanMenus() { return clanMenus; }

    // ---------- accoes partilhadas ----------

    public void giveTool(Player p) {
        for (ItemStack it : p.getInventory().getContents()) {
            if (Items.isClaimTool(this, it)) {
                Msg.send(p, "<yellow>Já tens a Pá de Terrenos no inventário.");
                return;
            }
        }
        Map<Integer, ItemStack> left = p.getInventory().addItem(Items.claimTool(this));
        left.values().forEach(i -> p.getWorld().dropItem(p.getLocation(), i));
        Msg.send(p, "<gold>Recebeste a <bold>Pá de Terrenos</bold>! <gray>Clica com o botão direito em dois cantos opostos.");
        p.playSound(p.getLocation(), Sound.ENTITY_ITEM_PICKUP, 1f, 1.2f);
    }

    public void showBlocks(Player p) {
        UUID id = p.getUniqueId();
        int total = claims.totalBlocks(id), used = claims.usedBlocks(id);
        Msg.send(p, "<gold><bold>Blocos de terreno");
        Msg.send(p, "<gray>Total: <white><total> <dark_gray>| <gray>Usados: <white><usados> <dark_gray>| <gray>Restantes: <green><rest>",
                Msg.p("total", total), Msg.p("usados", used), Msg.p("rest", total - used));
        Msg.send(p, "<gray>Ganhas <yellow>+<hora></yellow> blocos por hora de jogo.",
                Msg.p("hora", getConfig().getInt("blocos.por-hora", 100)));
        Msg.actionBar(p, "<gold>Blocos restantes: <white><rest>", Msg.p("rest", total - used));
        p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.2f);
    }

    /** Pede uma linha de texto ao jogador pelo chat. */
    public void prompt(Player p, String message, Consumer<String> callback) {
        p.closeInventory();
        prompts.put(p.getUniqueId(), callback);
        Msg.send(p, message);
    }

    public Consumer<String> takePrompt(UUID id) { return prompts.remove(id); }

    /** Responde a uma pergunta pendente (usado pelos botoes clicaveis do chat). */
    public boolean answerPrompt(Player p, String text) {
        Consumer<String> cb = prompts.remove(p.getUniqueId());
        if (cb == null) return false;
        cb.accept(text);
        return true;
    }
    public void cancelPrompt(UUID id) { prompts.remove(id); }
}
