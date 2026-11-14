package pt.gulosos.claims;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

public class Clan {

    public enum Role {
        MEMBRO("Membro"), OFICIAL("Oficial"), VICE("Vice-líder"), LIDER("Líder");

        public final String nome;

        Role(String nome) { this.nome = nome; }

        public int nivel() { return ordinal(); }
        public Role up() { return values()[Math.min(values().length - 1, ordinal() + 1)]; }
        public Role down() { return values()[Math.max(0, ordinal() - 1)]; }
    }

    public String name;
    public String tag;
    public String style = "solid:#FFAA00";
    public String description = "";
    public final Map<UUID, Role> members = new LinkedHashMap<>();
    public final Map<UUID, String> names = new HashMap<>();
    public boolean friendlyFire = false;
    public String homeWorld;
    public double hx, hy, hz;
    public float hyaw, hpitch;
    public long created = System.currentTimeMillis();

    public boolean hasHome() { return homeWorld != null; }

    public UUID leader() {
        for (Map.Entry<UUID, Role> e : members.entrySet()) if (e.getValue() == Role.LIDER) return e.getKey();
        return null;
    }

    public String nameOf(UUID id) {
        String n = names.get(id);
        if (n == null) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(id);
            n = op.getName();
        }
        return n == null ? "?" : n;
    }

    /** Procura um membro pelo nome (sem distinguir maiusculas). */
    public UUID findMember(String nome) {
        for (UUID id : members.keySet()) if (nameOf(id).equalsIgnoreCase(nome)) return id;
        return null;
    }
}
