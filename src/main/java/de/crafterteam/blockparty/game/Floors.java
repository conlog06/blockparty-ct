package de.crafterteam.blockparty.game;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.arena.Arena;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.logging.Level;

/** Selbst gebaute Böden: mit /bp floor save gespeichert, tauchen sie zufällig im Spiel auf. */
public class Floors {
    private final BlockPartyPlugin plugin;
    private YamlConfiguration data = new YamlConfiguration();

    public Floors(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    private File file() {
        return new File(plugin.getDataFolder(), "floors.yml");
    }

    public void load() {
        data = file().exists() ? YamlConfiguration.loadConfiguration(file()) : new YamlConfiguration();
    }

    public Set<String> names() {
        return data.getKeys(false);
    }

    /** Speichert den aktuellen Boden der Arena (nur Beton-Farben, alles andere wird weiß). */
    public void save(String name, Arena arena) {
        List<String> rows = new ArrayList<>();
        for (int z = 0; z < arena.depth(); z++) {
            StringBuilder row = new StringBuilder();
            for (int x = 0; x < arena.width(); x++) {
                FloorColor c = FloorColor.of(arena.world().getBlockAt(arena.minX() + x, arena.floorY(), arena.minZ() + z).getType());
                row.append(Integer.toHexString((c == null ? FloorColor.WHITE : c).ordinal()));
            }
            rows.add(row.toString());
        }
        data.set(name + ".width", arena.width());
        data.set(name + ".rows", rows);
        write();
    }

    public boolean delete(String name) {
        if (!data.contains(name)) return false;
        data.set(name, null);
        write();
        return true;
    }

    private void write() {
        try {
            plugin.getDataFolder().mkdirs();
            data.save(file());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "floors.yml konnte nicht gespeichert werden", e);
        }
    }

    /** Zufälliger gespeicherter Boden in passender Größe, sonst null. */
    public FloorColor[][] random(int width, int depth, Random rnd) {
        List<String> fitting = new ArrayList<>();
        for (String name : data.getKeys(false))
            if (data.getInt(name + ".width") == width && data.getStringList(name + ".rows").size() == depth) fitting.add(name);
        if (fitting.isEmpty()) return null;
        List<String> rows = data.getStringList(fitting.get(rnd.nextInt(fitting.size())) + ".rows");
        FloorColor[][] grid = new FloorColor[width][depth];
        Set<FloorColor> used = new java.util.HashSet<>();
        for (int z = 0; z < depth; z++) {
            String row = rows.get(z);
            for (int x = 0; x < width; x++) {
                int index = x < row.length() ? Character.digit(row.charAt(x), 16) : 0;
                grid[x][z] = FloorColor.values()[Math.max(0, Math.min(FloorColor.values().length - 1, index))];
                used.add(grid[x][z]);
            }
        }
        return used.size() >= 2 ? grid : null;
    }
}
