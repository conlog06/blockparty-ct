package de.crafterteam.blockparty.bridge;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.UUID;

/** Anbindung an das LobbySystem (Status, Stats, Coins) per Reflection – läuft auch ohne. */
public final class LobbyBridge {
    private Object game, coins;
    private Method setState, addStats, addCoins;
    private String last;

    public void init(Plugin plugin) {
        Plugin lobby = Bukkit.getPluginManager().getPlugin("LobbySystem");
        if (lobby == null || !lobby.isEnabled()) return;
        try {
            ClassLoader cl = lobby.getClass().getClassLoader();
            Class<?> api = cl.loadClass("de.crafterteam.lobbysystem.api.LobbySystemAPI");
            Object g = api.getMethod("game").invoke(null);
            if (g != null) {
                Class<?> ga = cl.loadClass("de.crafterteam.lobbysystem.api.GameAPI");
                ga.getMethod("setGame", String.class).invoke(g, plugin.getConfig().getString("lobbysystem-game-id", "blockparty"));
                setState = ga.getMethod("setState", String.class);
                addStats = ga.getMethod("addStats", UUID.class, String.class, int.class, int.class, int.class, int.class);
                game = g;
            }
            Object c = api.getMethod("coins").invoke(null);
            if (c != null) {
                addCoins = cl.loadClass("de.crafterteam.lobbysystem.api.CoinAPI").getMethod("addCoins", UUID.class, long.class, String.class);
                coins = c;
            }
            plugin.getLogger().info("LobbySystem gefunden – Status, Stats und Coins gehen an die Lobby.");
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            plugin.getLogger().warning("LobbySystem gefunden, aber die API passt nicht: " + e);
        }
    }

    public void state(boolean ingame) {
        String state = ingame ? "INGAME" : "WAITING";
        if (game == null || setState == null || state.equals(last)) return;
        try {
            setState.invoke(game, state);
            last = state;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    /** Sieg, überlebte Runden und Spiel an die Lobby-Statistik melden. */
    public void gameOver(UUID id, String name, boolean won, int rounds) {
        if (game == null || addStats == null) return;
        try {
            addStats.invoke(game, id, name, won ? 1 : 0, rounds, 0, 1);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
        }
    }

    /** @return true, wenn die Coins gutgeschrieben wurden */
    public boolean addCoins(UUID id, long amount) {
        if (coins == null || addCoins == null || amount <= 0) return false;
        try {
            addCoins.invoke(coins, id, amount, "BlockParty");
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }
}
