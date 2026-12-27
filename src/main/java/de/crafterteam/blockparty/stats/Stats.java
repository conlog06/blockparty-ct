package de.crafterteam.blockparty.stats;

import de.crafterteam.blockparty.BlockPartyPlugin;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

/** Statistik in MySQL (netzwerkweit) oder SQLite (nur dieser Server). */
public class Stats {
    public record Row(String uuid, String name, int wins, int games, int rounds, int bestRound, int streak, int bestStreak) {}

    private final BlockPartyPlugin plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "BlockParty-DB");
        t.setDaemon(true);
        return t;
    });
    private String url, user, password;
    private Connection connection;

    public Stats(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    public void init() throws SQLException {
        FileConfiguration cfg = plugin.getConfig();
        if ("mysql".equalsIgnoreCase(cfg.getString("storage.type", "sqlite"))) {
            url = "jdbc:mysql://" + cfg.getString("storage.mysql.host", "localhost") + ":" + cfg.getInt("storage.mysql.port", 3306) + "/"
                    + cfg.getString("storage.mysql.database", "crafterteam") + "?useSSL=false&autoReconnect=true&characterEncoding=utf8&allowPublicKeyRetrieval=true&connectTimeout=5000";
            user = cfg.getString("storage.mysql.user", "root");
            password = cfg.getString("storage.mysql.password", "");
        } else {
            plugin.getDataFolder().mkdirs();
            url = "jdbc:sqlite:" + new File(plugin.getDataFolder(), "blockparty.db").getAbsolutePath();
        }
        try (Statement st = connection().createStatement()) {
            st.executeUpdate("create table if not exists blockparty_stats (uuid varchar(36) primary key, name varchar(32) not null, wins int not null, "
                    + "games int not null, rounds int not null, best_round int not null, streak int not null, best_streak int not null)");
        }
    }

    private synchronized Connection connection() throws SQLException {
        if (connection == null || connection.isClosed() || !connection.isValid(2)) {
            if (connection != null) try {
                connection.close();   // kaputte Verbindung freigeben, sonst sammeln sie sich an
            } catch (SQLException ignored) {
            }
            connection = user == null ? DriverManager.getConnection(url) : DriverManager.getConnection(url, user, password);
        }
        return connection;
    }

    private void async(Runnable task) {
        if (executor.isShutdown()) return;
        executor.execute(() -> {
            try {
                task.run();
            } catch (Throwable t) {
                plugin.getLogger().log(Level.WARNING, "Datenbankfehler", t);
            }
        });
    }

    private static Row read(ResultSet rs) throws SQLException {
        return new Row(rs.getString(1), rs.getString(2), rs.getInt(3), rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getInt(7), rs.getInt(8));
    }

    private synchronized Row load(String column, String value) {
        try {
            return read(column, value);
        } catch (SQLException e) {
            plugin.getLogger().log(Level.WARNING, "Statistik konnte nicht gelesen werden", e);
            return null;
        }
    }

    private synchronized Row read(String column, String value) throws SQLException {
        try (PreparedStatement ps = connection().prepareStatement(
                "select uuid, name, wins, games, rounds, best_round, streak, best_streak from blockparty_stats where " + column + " = ?")) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? read(rs) : null;
            }
        }
    }

    /** Zählt ein beendetes Spiel. */
    public void record(UUID id, String name, boolean won, int roundsSurvived) {
        async(() -> {
            Row old;
            try {
                old = read("uuid", id.toString());
            } catch (SQLException e) {
                // nicht mit „0 + dieses Spiel“ überschreiben
                plugin.getLogger().log(Level.WARNING, "Spiel von " + name + " nicht gezählt – Datenbank nicht lesbar", e);
                return;
            }
            int wins = (old == null ? 0 : old.wins()) + (won ? 1 : 0);
            int streak = won ? (old == null ? 0 : old.streak()) + 1 : 0;
            synchronized (this) {
                try (PreparedStatement ps = connection().prepareStatement(
                        "replace into blockparty_stats (uuid, name, wins, games, rounds, best_round, streak, best_streak) values (?, ?, ?, ?, ?, ?, ?, ?)")) {
                    ps.setString(1, id.toString());
                    ps.setString(2, name);
                    ps.setInt(3, wins);
                    ps.setInt(4, (old == null ? 0 : old.games()) + 1);
                    ps.setInt(5, (old == null ? 0 : old.rounds()) + roundsSurvived);
                    ps.setInt(6, Math.max(old == null ? 0 : old.bestRound(), roundsSurvived));
                    ps.setInt(7, streak);
                    ps.setInt(8, Math.max(old == null ? 0 : old.bestStreak(), streak));
                    ps.executeUpdate();
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Statistik konnte nicht gespeichert werden", e);
                }
            }
        });
    }

    /** Statistik eines Spielers per UUID oder Name; Ergebnis im Hauptthread (null = keine Daten). */
    public void find(String uuidOrName, boolean byName, Consumer<Row> callback) {
        async(() -> {
            Row row = load(byName ? "name" : "uuid", uuidOrName);
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> callback.accept(row));
        });
    }

    public void top(int limit, Consumer<List<Row>> callback) {
        async(() -> {
            List<Row> out = new ArrayList<>();
            synchronized (this) {
                try (PreparedStatement ps = connection().prepareStatement(
                        "select uuid, name, wins, games, rounds, best_round, streak, best_streak from blockparty_stats order by wins desc, best_round desc limit ?")) {
                    ps.setInt(1, limit);
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) out.add(read(rs));
                    }
                } catch (SQLException e) {
                    plugin.getLogger().log(Level.WARNING, "Bestenliste konnte nicht gelesen werden", e);
                }
            }
            if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> callback.accept(out));
        });
    }

    public void close() {
        executor.shutdown();
        try {
            executor.awaitTermination(5, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        try {
            if (connection != null) connection.close();
        } catch (SQLException ignored) {
        }
    }
}
