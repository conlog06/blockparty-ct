package de.crafterteam.blockparty.arena;

import org.bukkit.Location;
import org.bukkit.World;

/** Eine BlockParty-Arena: eine rechteckige Tanzfläche auf einer Höhe. */
public class Arena {
    public String name;
    /** Zwei Ecken der Tanzfläche (gleiche Höhe) */
    public Location pos1;
    public Location pos2;
    /** Startpunkt auf der Fläche (leer = Mitte) */
    public Location spawn;
    public Location spectator;
    /** "disco" = Halle mit Lichtshow, sonst leer */
    public String style = "";

    public boolean disco() {
        return "disco".equals(style);
    }

    public DiscoLayout layout() {
        return new DiscoLayout(minX(), maxX(), minZ(), maxZ(), floorY());
    }

    public World world() {
        return pos1 == null ? null : pos1.getWorld();
    }

    public int minX() {
        return Math.min(pos1.getBlockX(), pos2.getBlockX());
    }

    public int maxX() {
        return Math.max(pos1.getBlockX(), pos2.getBlockX());
    }

    public int minZ() {
        return Math.min(pos1.getBlockZ(), pos2.getBlockZ());
    }

    public int maxZ() {
        return Math.max(pos1.getBlockZ(), pos2.getBlockZ());
    }

    public int width() {
        return maxX() - minX() + 1;
    }

    public int depth() {
        return maxZ() - minZ() + 1;
    }

    public int floorY() {
        return pos1.getBlockY();
    }

    public Location center() {
        return new Location(world(), (minX() + maxX() + 1) / 2.0, floorY() + 1, (minZ() + maxZ() + 1) / 2.0);
    }

    public Location spawn() {
        return spawn != null ? spawn : center();
    }

    public Location spectator() {
        return spectator != null ? spectator : center().add(0, 10, 0);
    }

    public boolean onFloorArea(Location l) {
        return l.getWorld() != null && l.getWorld().equals(world())
                && l.getBlockX() >= minX() && l.getBlockX() <= maxX() && l.getBlockZ() >= minZ() && l.getBlockZ() <= maxZ();
    }

    /** @return Fehlermeldung oder null, wenn die Arena spielbereit ist */
    public String validate() {
        if (pos1 == null || pos2 == null) return "pos1/pos2 fehlen";
        if (pos1.getWorld() == null || !pos1.getWorld().equals(pos2.getWorld())) return "Welt nicht geladen";
        if (pos1.getBlockY() != pos2.getBlockY()) return "pos1 und pos2 müssen auf derselben Höhe liegen";
        if (width() < 8 || depth() < 8) return "Fläche zu klein (mindestens 8x8)";
        if (width() > 80 || depth() > 80) return "Fläche zu groß (höchstens 80x80)";
        return null;
    }
}
