package de.crafterteam.blockparty.music;

import org.bukkit.Bukkit;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.Collection;
import java.util.function.Supplier;

/** Spielt ein Stück in Schleife für eine Gruppe von Spielern. */
public class MusicPlayer {
    private final Plugin plugin;
    private BukkitTask task;
    private int position;

    public MusicPlayer(Plugin plugin) {
        this.plugin = plugin;
    }

    public void play(Song song, Supplier<Collection<Player>> listeners) {
        stop();
        if (song == null || song.steps.isEmpty()) return;
        position = 0;
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Song.Hit hit : song.steps.get(position)) {
                for (Player p : listeners.get()) p.playSound(p.getLocation(), hit.sound(), SoundCategory.RECORDS, hit.volume(), hit.pitch());
            }
            position = (position + 1) % song.steps.size();
        }, 0L, song.ticksPerStep);
    }

    public boolean playing() {
        return task != null;
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }
}
