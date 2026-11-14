package pt.gulosos.claims;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Guarda o estilo de nome escolhido por cada FOUNDER/ADMIN. */
public class StyleManager {

    private final GulososClaims plugin;
    private final File file;
    private final Map<UUID, String> chosen = new ConcurrentHashMap<>();

    public StyleManager(GulososClaims plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "estilos.yml");
        if (file.exists()) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            ConfigurationSection s = y.getConfigurationSection("estilos");
            if (s != null) {
                for (String k : s.getKeys(false)) {
                    try { chosen.put(UUID.fromString(k), s.getString(k, "")); } catch (IllegalArgumentException ignored) {}
                }
            }
        }
    }

    /** Estilo atual (por defeito: FOUNDER = ouro, ADMIN = matrix). */
    public String get(Player p) {
        String s = chosen.get(p.getUniqueId());
        if (s != null && NameStyle.find(s) != null) return s;
        return PlayerListener.roleIndex(p) == 1 ? "matrix" : "ouro";
    }

    public void set(Player p, String id) {
        chosen.put(p.getUniqueId(), id);
        save();
    }

    private synchronized void save() {
        YamlConfiguration y = new YamlConfiguration();
        for (Map.Entry<UUID, String> e : chosen.entrySet()) y.set("estilos." + e.getKey(), e.getValue());
        try {
            plugin.getDataFolder().mkdirs();
            y.save(file);
        } catch (IOException ex) {
            plugin.getLogger().severe("Erro a guardar estilos.yml: " + ex.getMessage());
        }
    }
}
