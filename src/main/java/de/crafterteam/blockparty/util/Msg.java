package de.crafterteam.blockparty.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Nachrichten, Items und Positionen. */
public final class Msg {
    private Msg() {}

    private static final MiniMessage MM = MiniMessage.miniMessage();
    public static final String PREFIX = "<dark_gray>[<gradient:#ff5fa2:#ffb347><bold>BlockParty</bold></gradient><dark_gray>] <gray>";

    public static Component mm(String s) {
        return MM.deserialize(s);
    }

    public static void send(CommandSender to, String msg) {
        to.sendMessage(mm(PREFIX + msg));
    }

    public static void error(CommandSender to, String msg) {
        to.sendMessage(mm(PREFIX + "<red>" + msg));
    }

    public static void title(Player p, String title, String sub, int stayMillis) {
        p.showTitle(Title.title(mm(title), mm(sub), Title.Times.times(Duration.ofMillis(100), Duration.ofMillis(stayMillis), Duration.ofMillis(250))));
    }

    public static ItemStack item(Material material, int amount, String name, String... lore) {
        ItemStack stack = new ItemStack(material, Math.max(1, Math.min(64, amount)));
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return stack;
        meta.displayName(mm(name).decoration(TextDecoration.ITALIC, false));
        if (lore.length > 0) {
            List<Component> lines = new ArrayList<>();
            for (String line : lore) lines.add(mm("<gray>" + line).decoration(TextDecoration.ITALIC, false));
            meta.lore(lines);
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public static String format(Location l) {
        if (l == null || l.getWorld() == null) return "";
        return String.format(Locale.ROOT, "%s;%.2f;%.2f;%.2f;%.1f;%.1f", l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    public static Location parse(String s) {
        if (s == null || s.isEmpty()) return null;
        String[] p = s.split(";");
        if (p.length < 4) return null;
        World world = Bukkit.getWorld(p[0]);
        if (world == null) return null;
        try {
            return new Location(world, Double.parseDouble(p[1]), Double.parseDouble(p[2]), Double.parseDouble(p[3]),
                    p.length > 4 ? Float.parseFloat(p[4]) : 0f, p.length > 5 ? Float.parseFloat(p[5]) : 0f);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
