package de.crafterteam.blockparty.stats;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.util.Msg;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.TextDisplay;

/** Hologramm mit der Bestenliste. */
public class Hologram {
    private static final String TAG = "blockparty_holo";
    private final BlockPartyPlugin plugin;
    private TextDisplay display;

    public Hologram(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::refresh, 100L, 20L * 60);
    }

    public void set(Location location) {
        plugin.getConfig().set("hologram", location == null ? "" : Msg.format(location));
        plugin.saveConfig();
        refresh();
    }

    public void remove() {
        if (display != null) display.remove();
        display = null;
    }

    public void refresh() {
        Location loc = Msg.parse(plugin.getConfig().getString("hologram", ""));
        if (loc == null) {
            remove();
            return;
        }
        if (!loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        plugin.stats().top(10, top -> {
            StringBuilder sb = new StringBuilder("<gradient:#ff5fa2:#ffb347><bold>BlockParty – Bestenliste</bold></gradient>\n<gray>Siege · beste Runde\n");
            if (top.isEmpty()) sb.append("\n<gray>Noch kein Spiel gespielt");
            int rank = 1;
            for (Stats.Row row : top)
                sb.append("\n<yellow>").append(rank++).append(". <white>").append(row.name()).append(" <gray>– <gold>").append(row.wins())
                        .append(" <gray>· <white>").append(row.bestRound());
            Component text = Msg.mm(sb.toString());
            if (display != null && display.isValid()) {
                display.text(text);
                return;
            }
            for (TextDisplay old : loc.getWorld().getEntitiesByClass(TextDisplay.class)) if (old.getScoreboardTags().contains(TAG)) old.remove();
            display = loc.getWorld().spawn(loc, TextDisplay.class, d -> {
                d.text(text);
                d.setBillboard(Display.Billboard.CENTER);
                d.setPersistent(false);
                d.addScoreboardTag(TAG);
            });
        });
    }
}
