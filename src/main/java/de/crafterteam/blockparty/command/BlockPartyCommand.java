package de.crafterteam.blockparty.command;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.arena.Arena;
import de.crafterteam.blockparty.bridge.TurnierHook;
import de.crafterteam.blockparty.game.FloorColor;
import de.crafterteam.blockparty.game.Game;
import de.crafterteam.blockparty.stats.Stats;
import de.crafterteam.blockparty.util.Msg;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

/** /blockparty, /lobby, /hub, /stats und /bptroll. */
public class BlockPartyCommand implements CommandExecutor, TabCompleter {
    private static final List<String> TROLLS = List.of("spin", "blind", "slow", "speed", "bounce", "blitz", "fakeop", "falschefarbe", "sounds");
    private final BlockPartyPlugin plugin;

    public BlockPartyCommand(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission("blockparty.admin")) return true;
        Msg.error(sender, "Das können nur Admins.");
        return false;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "lobby", "hub" -> {
                if (sender instanceof Player p && !plugin.toLobby(p)) {
                    Game game = plugin.games().of(p);
                    if (game != null) game.leave(p);
                    Msg.send(p, "Du hast das Spiel verlassen.");
                }
                return true;
            }
            case "stats" -> {
                stats(sender, args.length > 0 ? args[0] : null);
                return true;
            }
            case "bptroll" -> {
                troll(sender, args);
                return true;
            }
            default -> {
            }
        }
        String sub = args.length == 0 ? "hilfe" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "join", "beitreten" -> {
                if (!(sender instanceof Player p)) return true;
                if (plugin.games().of(p) != null) {
                    Msg.error(p, "Du bist bereits in einem Spiel.");
                    return true;
                }
                Game game = args.length > 1 ? plugin.games().get(args[1]) : plugin.games().best();
                if (game == null || !game.joinable()) Msg.error(p, "Kein freies Spiel gefunden.");
                else game.join(p);
            }
            case "leave", "verlassen" -> {
                if (sender instanceof Player p) {
                    Game game = plugin.games().of(p);
                    if (game == null) Msg.error(p, "Du bist in keinem Spiel.");
                    else {
                        game.leave(p);
                        Msg.send(p, "Du hast das Spiel verlassen.");
                    }
                }
            }
            case "start" -> {
                if (!admin(sender)) return true;
                Game game = sender instanceof Player p ? plugin.games().of(p) : plugin.games().best();
                if (game == null) Msg.error(sender, "Kein Spiel gefunden.");
                else {
                    game.forceStart();
                    Msg.send(sender, "Das Spiel startet.");
                }
            }
            case "stop" -> {
                if (!admin(sender)) return true;
                Game game = sender instanceof Player p ? plugin.games().of(p) : plugin.games().best();
                if (game != null) game.stop(false);
            }
            case "stats", "statistik" -> stats(sender, args.length > 1 ? args[1] : null);
            case "top", "bestenliste" -> plugin.stats().top(10, top -> {
                sender.sendMessage(Msg.mm("<gradient:#ff5fa2:#ffb347><bold>BlockParty – Bestenliste"));
                if (top.isEmpty()) sender.sendMessage(Msg.mm("<gray>Noch kein Spiel gespielt."));
                int rank = 1;
                for (Stats.Row row : top)
                    sender.sendMessage(Msg.mm("<yellow>" + rank++ + ". <white>" + row.name() + " <gray>– <gold>" + row.wins() + " Siege<gray>, beste Runde " + row.bestRound()));
            });
            case "setup", "einrichten" -> {
                if (admin(sender)) plugin.setup(sender);
            }
            case "arena" -> arena(sender, args);
            case "floor", "boden" -> floor(sender, args);
            case "hologram", "hologramm" -> {
                if (admin(sender) && sender instanceof Player p) {
                    boolean remove = args.length > 1 && (args[1].equalsIgnoreCase("remove") || args[1].equalsIgnoreCase("entfernen"));
                    plugin.hologram().set(remove ? null : p.getLocation().add(0, 2.2, 0));
                    Msg.send(p, remove ? "Hologramm entfernt." : "Bestenlisten-Hologramm gesetzt.");
                }
            }
            case "selftest" -> {
                // prüft alle Muster und Musikstücke einmal durch (für Tests und zur Fehlersuche)
                if (!admin(sender)) return true;
                java.util.Random rnd = new java.util.Random(1);
                List<FloorColor> palette = List.of(FloorColor.values()).subList(0, 6);
                int patterns = 0, songs = 0;
                for (de.crafterteam.blockparty.game.FloorPattern pattern : de.crafterteam.blockparty.game.FloorPattern.values()) {
                    for (int size : new int[]{8, 17, 32, 64}) {
                        FloorColor[][] grid = pattern.generate(size, size, palette, rnd);
                        java.util.Set<FloorColor> used = new java.util.HashSet<>();
                        for (FloorColor[] column : grid) for (FloorColor c : column) used.add(java.util.Objects.requireNonNull(c));
                        if (size >= 17 && used.size() < 2) throw new IllegalStateException("Muster " + pattern + " hat nur eine Farbe");
                    }
                    patterns++;
                }
                for (String name : plugin.getConfig().getStringList("music.songs")) {
                    de.crafterteam.blockparty.music.Song song = de.crafterteam.blockparty.music.Song.generate(name);
                    if (song.steps.size() != 128) throw new IllegalStateException("Stück " + name + " hat " + song.steps.size() + " Schritte");
                    songs++;
                }
                // Bauplan der Disco und alle Farben der Lichtshow in mehreren Größen
                java.util.Set<String> blocks = new java.util.HashSet<>();
                for (int size : new int[]{12, 32, 64}) {
                    de.crafterteam.blockparty.arena.DiscoLayout layout = new de.crafterteam.blockparty.arena.DiscoLayout(0, size - 1, 0, size - 1, 64);
                    layout.build((x, y, z, data) -> blocks.add(data));
                }
                for (FloorColor c : FloorColor.values()) blocks.add(c.name().toLowerCase(Locale.ROOT) + "_stained_glass");
                for (String data : blocks) org.bukkit.Bukkit.createBlockData(data);
                Msg.send(sender, "Disco ok: " + blocks.size() + " Blockarten.");
                // Lichtshow einmal durch alle Phasen und Farben schalten; steht am Ende auf der letzten Farbe
                for (Arena a : plugin.arenas().all()) {
                    de.crafterteam.blockparty.game.Game game = plugin.games().get(a.name);
                    if (!a.disco() || !plugin.arenas().ownWorld(a) || game == null || game.state() != de.crafterteam.blockparty.game.Game.State.WAITING) continue;
                    de.crafterteam.blockparty.arena.DiscoShow show = new de.crafterteam.blockparty.arena.DiscoShow(a);
                    for (de.crafterteam.blockparty.arena.DiscoLayout.Mode mode : de.crafterteam.blockparty.arena.DiscoLayout.Mode.values())
                        if (mode != de.crafterteam.blockparty.arena.DiscoLayout.Mode.FIND)
                            for (int i = 0; i < 20; i++) show.tick(mode, null, 2, true);
                    for (FloorColor c : FloorColor.values())
                        show.tick(de.crafterteam.blockparty.arena.DiscoLayout.Mode.FIND, c.name().toLowerCase(Locale.ROOT), 2, true);
                    game.resetShow();
                    Msg.send(sender, "Lichtshow ok: " + a.name);
                }
                Msg.send(sender, "Selbsttest ok: " + patterns + " Muster, " + songs + " Stücke.");
            }
            case "reload" -> {
                if (admin(sender)) {
                    plugin.reloadConfig();
                    plugin.floors().load();
                    Msg.send(sender, "config.yml und floors.yml neu geladen.");
                }
            }
            default -> {
                sender.sendMessage(Msg.mm("<gradient:#ff5fa2:#ffb347><bold>BlockParty"));
                sender.sendMessage(Msg.mm("<yellow>/bp join | leave <gray>– mitspielen"));
                sender.sendMessage(Msg.mm("<yellow>/bp stats [Spieler] | top <gray>– Statistik"));
                if (sender.hasPermission("blockparty.admin")) {
                    sender.sendMessage(Msg.mm("<red>Admin: <yellow>/bp setup <gray>– richtet alles automatisch ein"));
                    sender.sendMessage(Msg.mm("<red>Admin: <yellow>/bp start | stop | reload | hologram [remove]"));
                    sender.sendMessage(Msg.mm("<red>Admin: <yellow>/bp arena generate <Name> [Größe] | create|pos1|pos2|spawn|spectator|delete <Name> | list"));
                    sender.sendMessage(Msg.mm("<red>Admin: <yellow>/bp floor save|delete <Name> | list <gray>– eigene Böden"));
                    sender.sendMessage(Msg.mm("<red>Admin: <yellow>/bptroll <Spieler> <" + String.join("|", TROLLS) + "|random>"));
                }
            }
        }
        return true;
    }

    private void stats(CommandSender sender, String name) {
        if (name == null && !(sender instanceof Player)) return;
        String key = name != null ? name : ((Player) sender).getUniqueId().toString();
        plugin.stats().find(key, name != null, row -> {
            if (row == null) {
                Msg.send(sender, name != null ? "Für <white>" + name + " <gray>gibt es noch keine Statistik." : "Du hast noch kein Spiel beendet.");
                return;
            }
            sender.sendMessage(Msg.mm("<gradient:#ff5fa2:#ffb347><bold>BlockParty – " + row.name()));
            sender.sendMessage(Msg.mm("<gray>Siege: <white>" + row.wins() + " <gray>von <white>" + row.games() + " <gray>Spielen"
                    + (row.games() > 0 ? " <dark_gray>(" + Math.round(row.wins() * 100.0 / row.games()) + " %)" : "")));
            sender.sendMessage(Msg.mm("<gray>Überlebte Runden: <white>" + row.rounds() + " <gray>· Beste Runde: <white>" + row.bestRound()));
            sender.sendMessage(Msg.mm("<gray>Siegesserie: <white>" + row.streak() + " <gray>· Rekord: <white>" + row.bestStreak()));
        });
    }

    private void arena(CommandSender sender, String[] args) {
        if (!admin(sender)) return;
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        if (action.equals("list")) {
            if (plugin.arenas().all().isEmpty()) Msg.send(sender, "Noch keine Arena. Automatisch bauen: <yellow>/bp setup");
            for (Arena a : plugin.arenas().all()) {
                String problem = a.validate();
                Msg.send(sender, "<white>" + a.name + " <gray>" + (problem == null ? "(" + a.width() + "x" + a.depth() + ") <green>bereit" : "<red>" + problem));
            }
            return;
        }
        if (args.length < 3 || !args[2].matches("[A-Za-z0-9_\\-]{1,24}")) {
            Msg.error(sender, "Nutzung: /bp arena <generate|disco|create|pos1|pos2|spawn|spectator|delete> <Name>");
            return;
        }
        String name = args[2];
        Arena a = plugin.arenas().get(name);
        if (action.equals("generate")) {
            if (a != null) {
                Msg.error(sender, "Diese Arena gibt es schon.");
                return;
            }
            int size = 32;
            try {
                if (args.length > 3) size = Math.max(12, Math.min(64, Integer.parseInt(args[3])));
            } catch (NumberFormatException ignored) {
            }
            Arena made = plugin.arenas().generate(name, size - size % 2);
            plugin.games().refresh();
            Msg.send(sender, made == null ? "<red>Die Arena konnte nicht gebaut werden." : "Arena <white>" + name + " <gray>(" + made.width() + "x" + made.depth() + ") gebaut.");
            return;
        }
        if (action.equals("create")) {
            if (a != null) Msg.error(sender, "Diese Arena gibt es schon.");
            else {
                plugin.arenas().create(name);
                plugin.arenas().save();
                Msg.send(sender, "Arena angelegt. Jetzt auf zwei gegenüberliegenden Ecken der Tanzfläche <yellow>/bp arena pos1 " + name + " <gray>und <yellow>pos2 <gray>ausführen.");
            }
            return;
        }
        if (a == null) {
            Msg.error(sender, "Arena nicht gefunden.");
            return;
        }
        if (action.equals("disco")) {
            de.crafterteam.blockparty.game.Game game = plugin.games().get(name);
            if (!plugin.arenas().ownWorld(a)) {
                Msg.error(sender, "Das geht nur bei automatisch gebauten Arenen (/bp arena generate), damit deine eigene Map nicht überschrieben wird.");
            } else if (game != null && game.state() != de.crafterteam.blockparty.game.Game.State.WAITING) {
                Msg.error(sender, "In dieser Arena läuft gerade ein Spiel.");
            } else {
                plugin.arenas().disco(a);
                plugin.arenas().save();
                if (game != null) game.resetShow();
                Msg.send(sender, "Arena <white>" + a.name + " <gray>ist jetzt eine Disco.");
            }
            return;
        }
        if (action.equals("delete")) {
            plugin.arenas().delete(name);
            plugin.games().refresh();
            Msg.send(sender, "Arena gelöscht.");
            return;
        }
        if (!(sender instanceof Player p)) return;
        // Position des Blocks unter den Füßen = Bodenhöhe
        Location feet = p.getLocation();
        Location block = new Location(feet.getWorld(), feet.getBlockX(), feet.getBlockY() - 1, feet.getBlockZ());
        switch (action) {
            case "pos1" -> a.pos1 = block;
            case "pos2" -> a.pos2 = block;
            case "spawn" -> a.spawn = feet;
            case "spectator" -> a.spectator = feet;
            default -> {
                Msg.error(sender, "Unbekannte Aktion.");
                return;
            }
        }
        plugin.arenas().save();
        plugin.games().refresh();
        String problem = a.validate();
        Msg.send(sender, action + " gesetzt. " + (problem == null ? "<green>Arena ist spielbereit." : "<yellow>Noch offen: " + problem));
    }

    private void floor(CommandSender sender, String[] args) {
        if (!admin(sender)) return;
        String action = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "list";
        if (action.equals("list")) {
            Msg.send(sender, plugin.floors().names().isEmpty() ? "Noch keine eigenen Böden. Boden aus farbigem Beton bauen, dann <yellow>/bp floor save <Name>"
                    : "Eigene Böden: <white>" + String.join(", ", plugin.floors().names()));
            return;
        }
        if (args.length < 3 || !args[2].matches("[A-Za-z0-9_\\-]{1,24}")) {
            Msg.error(sender, "Nutzung: /bp floor <save|delete> <Name>");
            return;
        }
        if (action.equals("delete")) {
            Msg.send(sender, plugin.floors().delete(args[2]) ? "Boden gelöscht." : "<red>Boden nicht gefunden.");
            return;
        }
        Game game = sender instanceof Player p ? plugin.games().of(p) : null;
        Arena arena = game != null ? game.arena : plugin.arenas().all().stream().filter(x -> x.validate() == null).findFirst().orElse(null);
        if (arena == null) {
            Msg.error(sender, "Keine spielbereite Arena gefunden.");
            return;
        }
        if (game != null && game.running()) {
            Msg.error(sender, "Bitte nicht während einer laufenden Runde speichern.");
            return;
        }
        plugin.floors().save(args[2], arena);
        Msg.send(sender, "Boden <white>" + args[2] + " <gray>aus Arena <white>" + arena.name + " <gray>gespeichert. Er taucht ab jetzt zufällig im Spiel auf.");
    }

    // ---------------------------------------------------------------- Troll

    private void troll(CommandSender sender, String[] args) {
        if (!sender.hasPermission("blockparty.troll")) {
            Msg.error(sender, "Dafür fehlt dir das Recht.");
            return;
        }
        Player target = args.length > 0 ? Bukkit.getPlayerExact(args[0]) : null;
        if (target == null || args.length < 2) {
            Msg.error(sender, "Nutzung: /bptroll <Spieler> <" + String.join("|", TROLLS) + "|random>");
            return;
        }
        if (TurnierHook.active()) {
            Msg.error(sender, "Während eines Turnierspiels wird nicht getrollt.");
            return;
        }
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        String effect = args[1].equalsIgnoreCase("random") ? TROLLS.get(rnd.nextInt(TROLLS.size())) : args[1].toLowerCase(Locale.ROOT);
        switch (effect) {
            case "spin" -> {
                for (int i = 1; i <= 20; i++) {
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (!target.isOnline()) return;
                        Location loc = target.getLocation();
                        loc.setYaw(loc.getYaw() + 54);
                        target.teleport(loc);
                    }, i * 2L);
                }
            }
            case "blind" -> target.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 60, 0));
            case "slow" -> target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 3));
            case "speed" -> target.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 5));
            case "bounce" -> target.setVelocity(new Vector(0, 1.1, 0));
            case "blitz" -> target.getWorld().strikeLightningEffect(target.getLocation());
            case "fakeop" -> target.sendMessage(Msg.mm("<gray><italic>[Server: Made " + target.getName() + " a server operator]"));
            case "falschefarbe" -> {
                FloorColor wrong = FloorColor.values()[rnd.nextInt(FloorColor.values().length)];
                Msg.title(target, wrong.tag(), "<gray>Schnell auf diese Farbe!", 1500);
            }
            case "sounds" -> {
                Sound[] sounds = {Sound.ENTITY_CREEPER_PRIMED, Sound.ENTITY_GHAST_SCREAM, Sound.ENTITY_CAT_AMBIENT, Sound.ENTITY_VILLAGER_NO, Sound.ENTITY_ENDERMAN_STARE};
                for (int i = 0; i < 5; i++) {
                    Sound s = sounds[i];
                    Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (target.isOnline()) target.playSound(target.getLocation(), s, 1f, 1f);
                    }, i * 12L);
                }
            }
            default -> {
                Msg.error(sender, "Unbekannter Effekt. Möglich: " + String.join(", ", TROLLS) + ", random");
                return;
            }
        }
        Msg.send(sender, "<white>" + target.getName() + " <gray>wurde getrollt: <white>" + effect);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> options = new ArrayList<>();
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        boolean admin = sender.hasPermission("blockparty.admin");
        if (cmd.equals("bptroll")) {
            if (args.length == 1) return null;
            if (args.length == 2) {
                options.addAll(TROLLS);
                options.add("random");
            }
        } else if (cmd.equals("blockparty")) {
            if (args.length == 1) {
                options.addAll(List.of("join", "leave", "stats", "top"));
                if (admin) options.addAll(List.of("setup", "start", "stop", "arena", "floor", "hologram", "reload"));
            } else if (args.length == 2 && admin && args[0].equalsIgnoreCase("arena")) {
                options.addAll(List.of("generate", "disco", "create", "pos1", "pos2", "spawn", "spectator", "delete", "list"));
            } else if (args.length == 2 && admin && args[0].equalsIgnoreCase("floor")) {
                options.addAll(List.of("save", "delete", "list"));
            } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("arena")) {
                plugin.arenas().all().forEach(a -> options.add(a.name));
            } else if (args.length == 3 && admin && args[0].equalsIgnoreCase("floor")) {
                options.addAll(plugin.floors().names());
            } else if (args.length == 2 && (args[0].equalsIgnoreCase("stats") || args[0].equalsIgnoreCase("join"))) {
                return null;
            }
        } else {
            return null;
        }
        String last = args[args.length - 1].toLowerCase(Locale.ROOT);
        options.removeIf(o -> !o.toLowerCase(Locale.ROOT).startsWith(last));
        return options;
    }
}
