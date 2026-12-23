package de.crafterteam.blockparty.game;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Ein Spiel pro spielbereiter Arena. */
public class GameManager {
    private final BlockPartyPlugin plugin;
    private final Map<String, Game> games = new LinkedHashMap<>();

    public GameManager(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        refresh();
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            boolean ingame = false;
            for (Game game : games.values()) {
                if (game.running()) ingame = true;
                for (Player p : Bukkit.getOnlinePlayers()) if (game.contains(p.getUniqueId())) plugin.sidebar().update(p, game);
            }
            plugin.lobby().state(ingame);
        }, 40L, 20L);
    }

    /** Legt Spiele für neue spielbereite Arenen an und entfernt Spiele gelöschter Arenen. */
    public void refresh() {
        for (Arena arena : plugin.arenas().all()) {
            String key = arena.name.toLowerCase(Locale.ROOT);
            if (arena.validate() == null && !games.containsKey(key)) games.put(key, new Game(plugin, arena));
        }
        games.entrySet().removeIf(e -> {
            boolean gone = plugin.arenas().get(e.getKey()) != e.getValue().arena || e.getValue().arena.validate() != null;
            if (gone) e.getValue().stop(true);
            return gone;
        });
    }

    public Collection<Game> all() {
        return games.values();
    }

    public Game get(String arena) {
        return arena == null ? null : games.get(arena.toLowerCase(Locale.ROOT));
    }

    public Game of(UUID uuid) {
        for (Game game : games.values()) if (game.contains(uuid)) return game;
        return null;
    }

    public Game of(Player p) {
        return of(p.getUniqueId());
    }

    /** Bestes Spiel zum Beitreten: wartend und am vollsten, sonst ein laufendes zum Zuschauen. */
    public Game best() {
        Game best = null;
        for (Game game : games.values()) {
            if (!game.joinable()) continue;
            boolean waiting = !game.running() && game.state() != Game.State.ENDING;
            if (best == null) {
                best = game;
                continue;
            }
            boolean bestWaiting = !best.running() && best.state() != Game.State.ENDING;
            if (waiting && (!bestWaiting || game.playerCount() > best.playerCount())) best = game;
        }
        return best;
    }

    public void stopAll() {
        for (Game game : games.values()) game.stop(true);
        games.clear();
    }
}
