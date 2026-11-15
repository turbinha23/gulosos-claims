package pt.gulosos.claims;

import org.bukkit.Location;
import org.bukkit.World;

public class DuelArena {
    public final String name;
    public Location s1;
    public Location s2;
    public boolean inUse = false;

    public DuelArena(String name) { this.name = name; }

    public boolean ready() {
        return s1 != null && s2 != null && s1.getWorld() != null && s1.getWorld().equals(s2.getWorld());
    }

    public Location center() {
        World w = s1.getWorld();
        return new Location(w, (s1.getX() + s2.getX()) / 2, (s1.getY() + s2.getY()) / 2, (s1.getZ() + s2.getZ()) / 2);
    }
}
