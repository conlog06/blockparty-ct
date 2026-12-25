package de.crafterteam.blockparty;

import com.google.common.io.ByteArrayDataInput;
import com.google.common.io.ByteArrayDataOutput;
import com.google.common.io.ByteStreams;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import de.crafterteam.blockparty.arena.Arena;
import de.crafterteam.blockparty.arena.ArenaManager;
import de.crafterteam.blockparty.bridge.LobbyBridge;
import de.crafterteam.blockparty.command.BlockPartyCommand;
import de.crafterteam.blockparty.game.Floors;
import de.crafterteam.blockparty.game.GameManager;
import de.crafterteam.blockparty.listener.GameListener;
import de.crafterteam.blockparty.stats.Hologram;
import de.crafterteam.blockparty.stats.Stats;
import de.crafterteam.blockparty.util.Msg;
import de.crafterteam.blockparty.util.Sidebar;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.sql.SQLException;
import java.util.logging.Level;

public class BlockPartyPlugin extends JavaPlugin implements PluginMessageListener {
    private Stats stats;
    private ArenaManager arenas;
    private GameManager games;
    private Floors floors;
    private Sidebar sidebar;
    private Hologram hologram;
    private final LobbyBridge lobby = new LobbyBridge();

    @Override
    public void onEnable() {
        boolean fresh = !new File(getDataFolder(), "config.yml").exists();
        saveDefaultConfig();
        // gemeinsamer Server: MySQL-Zugangsdaten aus der Turnier-Config übernehmen (stehen dann nur an einer Stelle)
        if (de.crafterteam.blockparty.bridge.TurnierHook.mysql(getConfig(), "storage.mysql")) getConfig().set("storage.type", "mysql");
        if (fresh && importMysql()) {
            saveConfig();
            getLogger().info("MySQL-Zugang aus dem LobbySystem übernommen.");
        }
        stats = new Stats(this);
        try {
            stats.init();
        } catch (SQLException e) {
            getLogger().log(Level.SEVERE, "Keine Verbindung zur Datenbank – bitte storage in der config.yml prüfen.", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        arenas = new ArenaManager(this);
        games = new GameManager(this);
        floors = new Floors(this);
        floors.load();
        sidebar = new Sidebar(getConfig().getBoolean("scoreboard", true));
        hologram = new Hologram(this);
        Bukkit.getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
        Bukkit.getMessenger().registerIncomingPluginChannel(this, "BungeeCord", this);
        Bukkit.getPluginManager().registerEvents(new GameListener(this), this);
        BlockPartyCommand executor = new BlockPartyCommand(this);
        for (String name : new String[]{"blockparty", "lobby", "hub", "stats", "bptroll"}) {
            PluginCommand command = getCommand(name);
            if (command == null) continue;
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
        // einen Tick warten, damit alle Welten geladen sind
        Bukkit.getScheduler().runTask(this, () -> {
            arenas.load();
            if (!arenas.hasReady() && getConfig().getBoolean("setup.auto-arena", true)) {
                Arena made = arenas.generate("party", 32);
                if (made != null) getLogger().info("Standard-Arena 'party' (32x32) automatisch gebaut.");
            }
            int upgraded = arenas.upgrade();
            if (upgraded > 0) getLogger().info(upgraded + " Arena(en) zur Disco ausgebaut.");
            lobby.init(this);
            games.start();
            hologram.start();
        });
        getLogger().info("BlockParty gestartet." + (de.crafterteam.blockparty.bridge.TurnierHook.shared() ? " Gemeinsamer Server mit dem Turnier-Plugin erkannt." : ""));
    }

    @Override
    public void onDisable() {
        if (games != null) games.stopAll();
        if (hologram != null) hologram.remove();
        if (stats != null) stats.close();
    }

    /** Übernimmt die MySQL-Daten aus plugins/LobbySystem/config.json. */
    public boolean importMysql() {
        File file = new File(getDataFolder().getParentFile(), "LobbySystem/config.json");
        if (!file.isFile()) return false;
        try {
            JsonObject mysql = JsonParser.parseString(Files.readString(file.toPath())).getAsJsonObject().getAsJsonObject("mysql");
            if (mysql == null || !mysql.has("enabled") || !mysql.get("enabled").getAsBoolean()) return false;
            FileConfiguration cfg = getConfig();
            cfg.set("storage.type", "mysql");
            cfg.set("storage.mysql.host", mysql.get("host").getAsString());
            cfg.set("storage.mysql.port", mysql.get("port").getAsInt());
            cfg.set("storage.mysql.database", mysql.get("database").getAsString());
            cfg.set("storage.mysql.user", mysql.get("user").getAsString());
            cfg.set("storage.mysql.password", mysql.get("password").getAsString());
            return true;
        } catch (IOException | RuntimeException e) {
            getLogger().warning("LobbySystem-Konfiguration konnte nicht gelesen werden: " + e.getMessage());
            return false;
        }
    }

    /** /bp setup: richtet ein, was sich automatisch einrichten lässt, und sagt, was fehlt. */
    public void setup(CommandSender sender) {
        Msg.send(sender, "<gold><bold>Automatisches Setup");
        boolean sqlite = !"mysql".equalsIgnoreCase(getConfig().getString("storage.type", "sqlite"));
        if (sqlite && importMysql()) {
            saveConfig();
            sender.sendMessage(Msg.mm("<yellow>➜ <gray>MySQL-Zugang aus dem LobbySystem übernommen – <white>bitte den Server einmal neu starten."));
        } else {
            sender.sendMessage(Msg.mm(sqlite ? "<yellow>• <gray>Datenbank: SQLite (Statistik nur auf diesem Server)" : "<green>✔ <gray>Datenbank: MySQL"));
        }
        if (!arenas.hasReady()) {
            Arena made = arenas.generate("party", 32);
            games.refresh();
            sender.sendMessage(Msg.mm(made != null ? "<green>✔ <gray>Arena <white>party <gray>(32x32) gebaut" : "<red>✘ <gray>Arena konnte nicht gebaut werden"));
        } else {
            sender.sendMessage(Msg.mm("<green>✔ <gray>Spielbereite Arena vorhanden"));
        }
        String lobbyServer = getConfig().getString("lobby-server", "");
        if (lobbyServer.isEmpty() && sender instanceof Player p) {
            ByteArrayDataOutput out = ByteStreams.newDataOutput();
            out.writeUTF("GetServers");
            p.sendPluginMessage(this, "BungeeCord", out.toByteArray());
            Bukkit.getScheduler().runTaskLater(this, () -> {
                String found = getConfig().getString("lobby-server", "");
                sender.sendMessage(Msg.mm(found.isEmpty() ? "<yellow>• <gray>Kein Lobby-Server gefunden – /lobby verlässt nur das Spiel (lobby-server in der config.yml)"
                        : "<green>✔ <gray>Lobby-Server: <white>" + found));
            }, 30L);
        } else {
            sender.sendMessage(Msg.mm(lobbyServer.isEmpty() ? "<yellow>• <gray>Lobby-Server: im Spiel /bp setup ausführen, um ihn zu erkennen" : "<green>✔ <gray>Lobby-Server: <white>" + lobbyServer));
        }
        sender.sendMessage(Msg.mm("<gray>Fertig. Spieler kommen beim Betreten automatisch ins Spiel; Start ab <white>" + getConfig().getInt("game.min-players", 2) + " <gray>Spielern."));
    }

    @Override
    public void onPluginMessageReceived(String channel, Player player, byte[] message) {
        if (!channel.equals("BungeeCord")) return;
        try {
            ByteArrayDataInput in = ByteStreams.newDataInput(message);
            if (!in.readUTF().equals("GetServers") || !getConfig().getString("lobby-server", "").isEmpty()) return;
            String best = null;
            for (String server : in.readUTF().split(", ")) {
                String s = server.trim();
                if (s.equalsIgnoreCase("lobby") || s.equalsIgnoreCase("hub")) best = s;
                else if (best == null && (s.toLowerCase().contains("lobby") || s.toLowerCase().contains("hub"))) best = s;
            }
            if (best != null) {
                getConfig().set("lobby-server", best);
                saveConfig();
            }
        } catch (RuntimeException ignored) {
            // fremde Nachricht auf dem Kanal
        }
    }

    /** Schickt den Spieler auf den Lobby-Server. @return false, wenn keiner eingetragen ist */
    public boolean toLobby(Player p) {
        if (de.crafterteam.blockparty.bridge.TurnierHook.shared()) {
            // gemeinsamer Server: Spiel verlassen und zurück in die Turnier-Lobby
            de.crafterteam.blockparty.game.Game game = games.of(p);
            if (game != null) game.leave(p);
            return de.crafterteam.blockparty.bridge.TurnierHook.toLobby(p);
        }
        String server = getConfig().getString("lobby-server", "");
        if (server == null || server.isEmpty()) return false;
        ByteArrayDataOutput out = ByteStreams.newDataOutput();
        out.writeUTF("Connect");
        out.writeUTF(server);
        p.sendPluginMessage(this, "BungeeCord", out.toByteArray());
        return true;
    }

    public Stats stats() {
        return stats;
    }

    public ArenaManager arenas() {
        return arenas;
    }

    public GameManager games() {
        return games;
    }

    public Floors floors() {
        return floors;
    }

    public Sidebar sidebar() {
        return sidebar;
    }

    public Hologram hologram() {
        return hologram;
    }

    public LobbyBridge lobby() {
        return lobby;
    }
}
