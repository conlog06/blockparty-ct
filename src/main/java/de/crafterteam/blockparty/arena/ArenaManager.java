package de.crafterteam.blockparty.arena;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.generator.ChunkGenerator;

import java.io.File;
import java.io.IOException;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/** Lädt, speichert und erzeugt Arenen. */
public class ArenaManager {
    public static final String WORLD = "blockparty_arena";

    /** Leere Welt ohne Gelände. */
    public static class VoidGenerator extends ChunkGenerator {
    }

    private final BlockPartyPlugin plugin;
    private final Map<String, Arena> arenas = new LinkedHashMap<>();

    public ArenaManager(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    private File file() {
        return new File(plugin.getDataFolder(), "arenas.yml");
    }

    public void load() {
        if (plugin.getConfig().getBoolean("setup.arena-world", false)) world();
        arenas.clear();
        if (!file().exists()) return;
        YamlConfiguration cfg = YamlConfiguration.loadConfiguration(file());
        for (String key : cfg.getKeys(false)) {
            ConfigurationSection sec = cfg.getConfigurationSection(key);
            if (sec == null) continue;
            Arena a = new Arena();
            a.name = key;
            a.pos1 = Msg.parse(sec.getString("pos1"));
            a.pos2 = Msg.parse(sec.getString("pos2"));
            a.spawn = Msg.parse(sec.getString("spawn"));
            a.spectator = Msg.parse(sec.getString("spectator"));
            arenas.put(key.toLowerCase(Locale.ROOT), a);
        }
    }

    public void save() {
        YamlConfiguration cfg = new YamlConfiguration();
        for (Arena a : arenas.values()) {
            ConfigurationSection sec = cfg.createSection(a.name);
            sec.set("pos1", Msg.format(a.pos1));
            sec.set("pos2", Msg.format(a.pos2));
            sec.set("spawn", Msg.format(a.spawn));
            sec.set("spectator", Msg.format(a.spectator));
        }
        try {
            plugin.getDataFolder().mkdirs();
            cfg.save(file());
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "arenas.yml konnte nicht gespeichert werden", e);
        }
    }

    public Arena get(String name) {
        return name == null ? null : arenas.get(name.toLowerCase(Locale.ROOT));
    }

    public Collection<Arena> all() {
        return arenas.values();
    }

    public Arena create(String name) {
        Arena a = new Arena();
        a.name = name;
        arenas.put(name.toLowerCase(Locale.ROOT), a);
        return a;
    }

    public void delete(String name) {
        arenas.remove(name.toLowerCase(Locale.ROOT));
        save();
    }

    public boolean hasReady() {
        for (Arena a : arenas.values()) if (a.validate() == null) return true;
        return false;
    }

    // ---------------------------------------------------------------- fertige Arena bauen

    public World world() {
        World world = Bukkit.getWorld(WORLD);
        if (world != null) return world;
        world = new WorldCreator(WORLD).generator(new VoidGenerator()).generateStructures(false).createWorld();
        if (world != null) {
            world.setSpawnFlags(false, false);
            world.setTime(18000);
            world.setSpawnLocation(0, 66, 0);
        }
        return world;
    }

    /**
     * Baut eine fertige Arena in einer eigenen leeren Welt: 32x32-Tanzfläche mit unsichtbarer Bande,
     * damit man nur durch Löcher im Boden fällt.
     */
    public Arena generate(String name, int size) {
        World w = world();
        if (w == null) return null;
        if (!plugin.getConfig().getBoolean("setup.arena-world", false)) {
            plugin.getConfig().set("setup.arena-world", true);
            plugin.saveConfig();
        }
        int offset = arenas.size() * 200;
        int half = size / 2, y = 64;
        int x1 = offset - half, x2 = offset + half - 1, z1 = -half, z2 = half - 1;
        for (int x = x1 - 1; x <= x2 + 1; x++) {
            for (int z = z1 - 1; z <= z2 + 1; z++) {
                boolean edge = x < x1 || x > x2 || z < z1 || z > z2;
                if (edge) {
                    // Rahmen und unsichtbare Bande
                    w.getBlockAt(x, y, z).setType(Material.BLACK_CONCRETE, false);
                    for (int h = 1; h <= 6; h++) w.getBlockAt(x, y + h, z).setType(Material.BARRIER, false);
                } else {
                    w.getBlockAt(x, y, z).setType(Material.WHITE_CONCRETE, false);
                }
            }
        }
        Arena a = create(name);
        a.pos1 = new Location(w, x1, y, z1);
        a.pos2 = new Location(w, x2, y, z2);
        a.spawn = new Location(w, offset + 0.5, y + 1, 0.5);
        a.spectator = new Location(w, offset + 0.5, y + 12, 0.5);
        save();
        return a;
    }
}
