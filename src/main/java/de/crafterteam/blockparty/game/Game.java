package de.crafterteam.blockparty.game;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.arena.Arena;
import de.crafterteam.blockparty.arena.DiscoLayout;
import de.crafterteam.blockparty.arena.DiscoShow;
import de.crafterteam.blockparty.bridge.TurnierHook;
import de.crafterteam.blockparty.music.MusicPlayer;
import de.crafterteam.blockparty.music.Song;
import de.crafterteam.blockparty.util.Msg;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Ein BlockParty-Spiel in einer Arena: Tanzen, Farbe finden, falsche Felder fallen weg. */
public class Game {
    public enum State { WAITING, STARTING, DANCE, FIND, CLEAR, ENDING }

    /** Sonderrunden. */
    public enum Modifier {
        DARKNESS("Dunkelheit", "Beim Suchen wird es finster"),
        SPEED("Turbo", "Alle sind doppelt so schnell"),
        JUMP("Mondsprung", "Alle springen viel höher"),
        KNOCKBACK("Schubsen", "Ihr könnt euch gegenseitig wegschlagen"),
        BLITZ("Blitzrunde", "Nur die halbe Zeit zum Suchen");

        public final String display;
        public final String info;

        Modifier(String display, String info) {
            this.display = display;
            this.info = info;
        }
    }

    /** Power-ups aus dem Leuchtfeuer auf der Tanzfläche. */
    public enum PowerUp {
        SPEED("Tempo", "10 Sekunden schneller"),
        JUMP("Sprungkraft", "10 Sekunden höher springen"),
        SECOND_CHANCE("Zweite Chance", "Rettet dich einmal vor dem Absturz"),
        RADAR("Farb-Radar", "Zeigt dir die nächsten richtigen Felder"),
        FREEZE("Frost", "Alle anderen werden kurz langsam");

        public final String display;
        public final String info;

        PowerUp(String display, String info) {
            this.display = display;
            this.info = info;
        }
    }

    private static final int PERIOD = 2;

    private final BlockPartyPlugin plugin;
    public final Arena arena;
    private final Random rnd = new Random();
    private final Set<UUID> players = new LinkedHashSet<>();
    private final Set<UUID> alive = new HashSet<>();
    /** Alle, die beim Start dabei waren: UUID -> Name */
    private final Map<UUID, String> participants = new HashMap<>();
    private final List<UUID> eliminationOrder = new ArrayList<>();
    private final Map<UUID, Integer> roundsSurvived = new HashMap<>();
    private final Set<UUID> secondChance = new HashSet<>();
    private final Set<UUID> radar = new HashSet<>();
    private final BossBar bar = BossBar.bossBar(Msg.mm("<white>BlockParty"), 1f, BossBar.Color.PINK, BossBar.Overlay.PROGRESS);
    private final MusicPlayer music;
    private final List<String> playlist = new ArrayList<>();
    private State state = State.WAITING;
    private int round;
    private int ticksLeft;
    private int phaseTicks = 1;
    private FloorColor target;
    private FloorColor[][] grid;
    private Modifier modifier;
    private Song song;
    private Location powerUpBlock;
    private boolean forced;
    private BukkitTask task;
    private DiscoShow show;

    public Game(BlockPartyPlugin plugin, Arena arena) {
        this.plugin = plugin;
        this.arena = arena;
        this.music = new MusicPlayer(plugin);
        paintFloor(null);
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, PERIOD);
    }

    // ---------------------------------------------------------------- Abfragen

    public State state() {
        return state;
    }

    public boolean running() {
        return state == State.DANCE || state == State.FIND || state == State.CLEAR;
    }

    public int round() {
        return round;
    }

    public int playerCount() {
        return players.size();
    }

    public int aliveCount() {
        return alive.size();
    }

    public boolean contains(UUID uuid) {
        return players.contains(uuid);
    }

    public boolean isAlive(UUID uuid) {
        return alive.contains(uuid);
    }

    public Modifier modifier() {
        return modifier;
    }

    public boolean joinable() {
        return players.size() < plugin.getConfig().getInt("game.max-players", 24);
    }

    private List<Player> online() {
        List<Player> list = new ArrayList<>();
        for (UUID uuid : players) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) list.add(p);
        }
        return list;
    }

    private List<Player> alivePlayers() {
        List<Player> list = new ArrayList<>();
        for (UUID uuid : alive) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) list.add(p);
        }
        return list;
    }

    private void broadcast(String message) {
        for (Player p : online()) Msg.send(p, message);
    }

    private void sound(Sound sound, float pitch) {
        for (Player p : online()) p.playSound(p.getLocation(), sound, 1f, pitch);
    }

    private double cfg(String key, double def) {
        return plugin.getConfig().getDouble("game." + key, def);
    }

    // ---------------------------------------------------------------- Beitreten und Verlassen

    private void reset(Player p, GameMode mode) {
        p.closeInventory();
        p.getInventory().clear();
        p.getInventory().setArmorContents(null);
        AttributeInstance max = p.getAttribute(Attribute.MAX_HEALTH);
        p.setHealth(max == null ? 20.0 : max.getValue());
        p.setFoodLevel(20);
        p.setFireTicks(0);
        p.setFallDistance(0f);
        p.setLevel(0);
        p.setExp(0f);
        for (PotionEffect effect : p.getActivePotionEffects()) p.removePotionEffect(effect.getType());
        p.setGameMode(mode);
        if (mode != GameMode.SPECTATOR) {
            p.setFlying(false);
            p.setAllowFlight(false);
        }
    }

    private Location randomSpot() {
        int x = arena.minX() + 1 + rnd.nextInt(Math.max(1, arena.width() - 2));
        int z = arena.minZ() + 1 + rnd.nextInt(Math.max(1, arena.depth() - 2));
        return new Location(arena.world(), x + 0.5, arena.floorY() + 1, z + 0.5, rnd.nextFloat() * 360f, 0f);
    }

    private void toWaiting(Player p) {
        reset(p, GameMode.ADVENTURE);
        p.teleport(arena.spawn());
        p.getInventory().setItem(8, Msg.item(Material.RED_BED, 1, "<red>Verlassen", "Rechtsklick"));
        p.getInventory().setItem(0, Msg.item(Material.NETHER_STAR, 1, "<gold>Statistik", "Rechtsklick"));
    }

    public void join(Player p) {
        if (!players.add(p.getUniqueId())) return;
        p.showBossBar(bar);
        if (state == State.WAITING || state == State.STARTING) {
            toWaiting(p);
            broadcast("<white>" + p.getName() + " <gray>ist dabei <dark_gray>(" + players.size() + ")");
        } else {
            reset(p, GameMode.SPECTATOR);
            p.teleport(arena.spectator());
            Msg.send(p, "Die Runde läuft schon – du schaust zu und bist beim nächsten Spiel dabei.");
        }
        plugin.sidebar().update(p, this);
    }

    public void leave(Player p) {
        UUID id = p.getUniqueId();
        if (!players.remove(id)) return;
        p.hideBossBar(bar);
        plugin.sidebar().remove(p);
        if (alive.contains(id)) {
            eliminate(id, false);
            broadcast("<white>" + p.getName() + " <gray>hat das Spiel verlassen.");
        }
        reset(p, Bukkit.getDefaultGameMode());
    }

    // ---------------------------------------------------------------- Takt

    private void tick() {
        if (arena.world() == null) return;
        switch (state) {
            case WAITING -> tickWaiting();
            case STARTING -> tickStarting();
            case DANCE, FIND, CLEAR -> tickRound();
            case ENDING -> {
                ticksLeft -= PERIOD;
                if (ticksLeft <= 0) backToWaiting();
            }
        }
        tickShow();
    }

    /** Lichtshow der Disco-Arena passend zur Spielphase. */
    private void tickShow() {
        if (!arena.disco() || arena.world().getPlayers().isEmpty() || !plugin.getConfig().getBoolean("show.enabled", true)) return;
        if (show == null) show = new DiscoShow(arena);
        DiscoLayout.Mode mode = switch (state) {
            case WAITING, STARTING -> DiscoLayout.Mode.IDLE;
            case DANCE -> DiscoLayout.Mode.DANCE;
            case FIND -> DiscoLayout.Mode.FIND;
            case CLEAR -> DiscoLayout.Mode.CLEAR;
            case ENDING -> DiscoLayout.Mode.WIN;
        };
        show.tick(mode, mode == DiscoLayout.Mode.FIND ? target.name().toLowerCase(java.util.Locale.ROOT) : null, PERIOD,
                plugin.getConfig().getBoolean("show.beams", true));
    }

    /** Nach einem Umbau der Arena: Lichtshow neu aufsetzen. */
    public void resetShow() {
        show = null;
    }

    private void tickWaiting() {
        int min = plugin.getConfig().getInt("game.min-players", 2);
        bar.name(Msg.mm("<white>Warte auf Spieler <gray>(" + players.size() + "/" + min + ")"));
        bar.progress(Math.min(1f, players.size() / (float) Math.max(1, min)));
        if (players.size() >= min) {
            state = State.STARTING;
            ticksLeft = plugin.getConfig().getInt("game.lobby-countdown", 20) * 20;
            phaseTicks = ticksLeft;
        }
    }

    private void tickStarting() {
        int min = plugin.getConfig().getInt("game.min-players", 2);
        if (!forced && players.size() < min) {
            state = State.WAITING;
            broadcast("<red>Zu wenige Spieler – der Countdown wurde abgebrochen.");
            return;
        }
        int before = (ticksLeft + 19) / 20;
        ticksLeft -= PERIOD;
        int seconds = (ticksLeft + 19) / 20;
        bar.name(Msg.mm("<white>Start in <yellow>" + Math.max(0, seconds) + " <white>Sekunden"));
        bar.progress(Math.max(0f, Math.min(1f, ticksLeft / (float) phaseTicks)));
        if (seconds != before && (seconds == 10 || (seconds <= 5 && seconds > 0))) {
            for (Player p : online()) {
                Msg.title(p, "<yellow>" + seconds, "<gray>BlockParty startet", 900);
                p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1f, 1f);
            }
        }
        if (ticksLeft <= 0) startGame();
    }

    /** Sofort starten (Admin), auch allein zum Testen. */
    public void forceStart() {
        if (state != State.WAITING && state != State.STARTING) return;
        forced = true;
        state = State.STARTING;
        ticksLeft = 60;
        phaseTicks = 60;
    }

    private void startGame() {
        participants.clear();
        eliminationOrder.clear();
        roundsSurvived.clear();
        secondChance.clear();
        radar.clear();
        alive.clear();
        round = 0;
        for (Player p : online()) {
            alive.add(p.getUniqueId());
            participants.put(p.getUniqueId(), p.getName());
            reset(p, GameMode.ADVENTURE);
            p.teleport(randomSpot());
        }
        playlist.clear();
        playlist.addAll(plugin.getConfig().getStringList("music.songs"));
        if (playlist.isEmpty()) playlist.add("Party Beat");
        Collections.shuffle(playlist, rnd);
        broadcast("<green>BlockParty startet! <gray>Stell dich rechtzeitig auf die angesagte Farbe.");
        nextRound();
    }

    // ---------------------------------------------------------------- Runde

    private void nextRound() {
        round++;
        modifier = round >= 3 && rnd.nextDouble() < cfg("modifier-chance", 0.35) ? Modifier.values()[rnd.nextInt(Modifier.values().length)] : null;
        // Farben und Muster: mit jeder Runde mehr Farben und fiesere Muster
        List<FloorColor> palette = new ArrayList<>(List.of(FloorColor.values()));
        Collections.shuffle(palette, rnd);
        palette = palette.subList(0, Math.min(12, 4 + round / 2));
        FloorPattern pattern;
        do pattern = FloorPattern.values()[rnd.nextInt(FloorPattern.values().length)]; while (pattern.hard() && round < 4);
        FloorColor[][] custom = round > 1 && rnd.nextInt(5) == 0 ? plugin.floors().random(arena.width(), arena.depth(), rnd) : null;
        grid = custom != null ? custom : pattern.generate(arena.width(), arena.depth(), palette, rnd);
        paintFloor(grid);
        target = grid[rnd.nextInt(arena.width())][rnd.nextInt(arena.depth())];
        removePowerUp();
        if (rnd.nextDouble() < cfg("powerup-chance", 0.5)) placePowerUp();

        for (Player p : alivePlayers()) {
            p.getInventory().clear();
            p.getInventory().setItem(4, Msg.item(Material.JUKEBOX, 1, "<light_purple>Tanze!", "Gleich wird die Farbe angesagt"));
            for (PotionEffect effect : p.getActivePotionEffects()) p.removePotionEffect(effect.getType());
            if (modifier == Modifier.SPEED) p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 40, 2, false, false));
            if (modifier == Modifier.JUMP) p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 20 * 40, 3, false, false));
            Msg.title(p, "<white>Runde <yellow>" + round, modifier == null ? "" : "<light_purple>" + modifier.display + " <gray>– " + modifier.info, 1400);
        }
        if (modifier != null) broadcast("<light_purple>Sonderrunde: " + modifier.display + " <gray>– " + modifier.info);

        if (plugin.getConfig().getBoolean("music.enabled", true)) {
            song = Song.generate(playlist.get((round - 1) % playlist.size()));
            music.play(song, this::online);
            for (Player p : online()) p.sendActionBar(Msg.mm("<light_purple>♪ <white>" + song.name));
        }
        state = State.DANCE;
        double seconds = Math.max(cfg("dance-min", 3), cfg("dance-start", 7) - (round - 1) * cfg("dance-step", 0.4));
        ticksLeft = phaseTicks = (int) (seconds * 20);
        bar.color(BossBar.Color.PINK);
        for (Player p : online()) plugin.sidebar().update(p, this);
    }

    private void reveal() {
        state = State.FIND;
        double seconds = Math.max(cfg("find-min", 1.2), cfg("find-start", 5) - (round - 1) * cfg("find-step", 0.3));
        if (modifier == Modifier.BLITZ) seconds = Math.max(1.0, seconds / 2);
        ticksLeft = phaseTicks = (int) (seconds * 20);
        bar.color(BossBar.Color.YELLOW);
        ItemStack block = Msg.item(target.material, 1, target.tag());
        for (Player p : alivePlayers()) {
            for (int i = 0; i < 9; i++) p.getInventory().setItem(i, block);
            Msg.title(p, target.tag(), "<gray>Schnell auf diese Farbe!", ticksLeft * 50);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.8f);
            if (modifier == Modifier.DARKNESS) p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, ticksLeft + 30, 0, false, false));
        }
        for (Player p : online()) plugin.sidebar().update(p, this);
    }

    private void clear() {
        state = State.CLEAR;
        ticksLeft = phaseTicks = 50;
        music.stop();
        removePowerUp();
        World w = arena.world();
        for (int x = 0; x < arena.width(); x++)
            for (int z = 0; z < arena.depth(); z++)
                if (grid[x][z] != target) w.getBlockAt(arena.minX() + x, arena.floorY(), arena.minZ() + z).setType(Material.AIR, false);
        bar.color(BossBar.Color.RED);
        bar.name(Msg.mm("<red>Stopp!"));
        sound(Sound.ENTITY_ZOMBIE_VILLAGER_CURE, 1.6f);
        for (Player p : alivePlayers()) p.getInventory().clear();
    }

    private void tickRound() {
        ticksLeft -= PERIOD;
        float progress = Math.max(0f, Math.min(1f, ticksLeft / (float) Math.max(1, phaseTicks)));
        if (state != State.CLEAR) bar.progress(progress);
        if (state == State.DANCE) {
            bar.name(Msg.mm("<light_purple>Tanze! <gray>Runde " + round + (song != null ? " <dark_gray>· <white>♪ " + song.name : "")));
            checkPowerUp();
        } else if (state == State.FIND) {
            bar.name(Msg.mm("<white>Farbe: " + target.tag() + " <dark_gray>· <yellow>" + String.format("%.1f", Math.max(0, ticksLeft) / 20.0) + "s"));
            checkPowerUp();
            if (ticksLeft % 10 == 0) showRadar();
        }
        // Abstürze
        double limit = arena.floorY() - 1.5;
        for (Player p : alivePlayers()) if (p.getLocation().getY() < limit) fell(p);
        if (state == State.ENDING) return;
        if (ticksLeft > 0) return;
        switch (state) {
            case DANCE -> reveal();
            case FIND -> clear();
            case CLEAR -> afterRound();
            default -> {
            }
        }
    }

    private void afterRound() {
        for (UUID uuid : alive) roundsSurvived.put(uuid, round);
        int needed = participants.size() > 1 ? 1 : 0;
        if (alive.size() <= needed) {
            end();
            return;
        }
        broadcast("<green>Runde " + round + " geschafft! <gray>Noch <white>" + alive.size() + " <gray>im Spiel.");
        nextRound();
    }

    // ---------------------------------------------------------------- Abstürze

    private Location nearestTarget(Location from) {
        Location best = null;
        double bestDist = Double.MAX_VALUE;
        for (int x = 0; x < arena.width(); x++) {
            for (int z = 0; z < arena.depth(); z++) {
                if (grid == null || grid[x][z] != target) continue;
                Location loc = new Location(arena.world(), arena.minX() + x + 0.5, arena.floorY() + 1, arena.minZ() + z + 0.5);
                double d = Math.pow(loc.getX() - from.getX(), 2) + Math.pow(loc.getZ() - from.getZ(), 2);
                if (d < bestDist) {
                    bestDist = d;
                    best = loc;
                }
            }
        }
        return best;
    }

    private void fell(Player p) {
        UUID id = p.getUniqueId();
        if (secondChance.remove(id) && state == State.CLEAR) {
            Location safe = nearestTarget(p.getLocation());
            if (safe != null) {
                safe.setYaw(p.getLocation().getYaw());
                p.setFallDistance(0f);
                p.teleport(safe);
                Msg.title(p, "<aqua>Zweite Chance!", "<gray>Du wurdest gerettet", 1200);
                p.playSound(p.getLocation(), Sound.ITEM_TOTEM_USE, 0.7f, 1.2f);
                broadcast("<white>" + p.getName() + " <gray>wurde von der <aqua>Zweiten Chance <gray>gerettet.");
                return;
            }
        }
        eliminate(id, true);
    }

    private void eliminate(UUID id, boolean announce) {
        if (!alive.remove(id)) return;
        eliminationOrder.add(id);
        roundsSurvived.put(id, Math.max(0, round - 1));
        Player p = Bukkit.getPlayer(id);
        if (p != null && players.contains(id)) {
            reset(p, GameMode.SPECTATOR);
            p.teleport(arena.spectator());
            Msg.title(p, "<red>Ausgeschieden", "<gray>Runde " + round + " · Platz " + (alive.size() + 1), 2200);
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1f, 0.8f);
        }
        if (announce) broadcast("<red>✘ <white>" + participants.getOrDefault(id, "?") + " <gray>ist raus. <dark_gray>(" + alive.size() + " übrig)");
        for (Player o : online()) plugin.sidebar().update(o, this);
        // sofort beenden, wenn niemand mehr übrig ist oder nur noch einer (außer mitten im Abräumen – dort entscheidet das Rundenende)
        if (state != State.CLEAR && running() && alive.size() <= (participants.size() > 1 ? 1 : 0)) end();
    }

    // ---------------------------------------------------------------- Power-ups

    private void placePowerUp() {
        int x = arena.minX() + 2 + rnd.nextInt(Math.max(1, arena.width() - 4));
        int z = arena.minZ() + 2 + rnd.nextInt(Math.max(1, arena.depth() - 4));
        powerUpBlock = new Location(arena.world(), x, arena.floorY() + 1, z);
        powerUpBlock.getBlock().setType(Material.BEACON, false);
        broadcast("<aqua>✦ Ein Power-up ist auf der Tanzfläche erschienen!");
    }

    private void removePowerUp() {
        if (powerUpBlock != null) powerUpBlock.getBlock().setType(Material.AIR, false);
        powerUpBlock = null;
    }

    private void checkPowerUp() {
        if (powerUpBlock == null) return;
        double bx = powerUpBlock.getX() + 0.5, bz = powerUpBlock.getZ() + 0.5;
        for (Player p : alivePlayers()) {
            Location l = p.getLocation();
            if (Math.abs(l.getX() - bx) > 1.3 || Math.abs(l.getZ() - bz) > 1.3 || Math.abs(l.getY() - powerUpBlock.getY()) > 2.5) continue;
            PowerUp up = PowerUp.values()[rnd.nextInt(PowerUp.values().length)];
            removePowerUp();
            switch (up) {
                case SPEED -> p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 200, 1));
                case JUMP -> p.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, 200, 1));
                case SECOND_CHANCE -> secondChance.add(p.getUniqueId());
                case RADAR -> radar.add(p.getUniqueId());
                case FREEZE -> {
                    for (Player o : alivePlayers()) if (o != p) o.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 2));
                }
            }
            p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1f, 1.5f);
            broadcast("<white>" + p.getName() + " <gray>holt sich <aqua>" + up.display + " <dark_gray>(" + up.info + ")");
            return;
        }
    }

    private void showRadar() {
        if (radar.isEmpty() || grid == null) return;
        for (UUID id : radar) {
            Player p = Bukkit.getPlayer(id);
            if (p == null || !alive.contains(id)) continue;
            Location from = p.getLocation();
            for (int x = 0; x < arena.width(); x++) {
                for (int z = 0; z < arena.depth(); z++) {
                    if (grid[x][z] != target) continue;
                    double wx = arena.minX() + x + 0.5, wz = arena.minZ() + z + 0.5;
                    if (Math.abs(wx - from.getX()) > 7 || Math.abs(wz - from.getZ()) > 7) continue;
                    p.spawnParticle(Particle.END_ROD, wx, arena.floorY() + 1.4, wz, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    // ---------------------------------------------------------------- Boden

    /** Malt die Fläche; null = neutraler weißer Boden. */
    private void paintFloor(FloorColor[][] colors) {
        World w = arena.world();
        if (w == null) return;
        for (int x = 0; x < arena.width(); x++)
            for (int z = 0; z < arena.depth(); z++)
                w.getBlockAt(arena.minX() + x, arena.floorY(), arena.minZ() + z)
                        .setType(colors == null ? Material.WHITE_CONCRETE : colors[x][z].material, false);
    }

    // ---------------------------------------------------------------- Ende

    private void end() {
        if (state == State.ENDING) return;
        state = State.ENDING;
        ticksLeft = plugin.getConfig().getInt("game.end-seconds", 10) * 20;
        music.stop();
        removePowerUp();
        modifier = null;
        paintFloor(null);
        // Platzierung: Überlebende zuerst, dann in umgekehrter Reihenfolge des Ausscheidens
        List<UUID> ranking = new ArrayList<>(alive);
        List<UUID> out = new ArrayList<>(eliminationOrder);
        Collections.reverse(out);
        ranking.addAll(out);
        UUID winnerId = ranking.isEmpty() ? null : ranking.get(0);
        String winner = winnerId == null ? "niemand" : participants.getOrDefault(winnerId, "?");
        bar.name(Msg.mm("<gold>🏆 " + winner + " gewinnt!"));
        bar.progress(1f);
        bar.color(BossBar.Color.GREEN);
        for (Player p : online()) {
            if (alive.contains(p.getUniqueId())) reset(p, GameMode.ADVENTURE);
            Msg.title(p, "<gold>🏆 " + winner, "<gray>gewinnt BlockParty nach " + round + " Runden", 3500);
            p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        }
        broadcast("<gold><bold>" + winner + "</bold> <yellow>gewinnt BlockParty! <gray>(" + round + " Runden)");
        for (int i = 0; i < ranking.size() && i < 3; i++)
            broadcast("<yellow>" + (i + 1) + ". <white>" + participants.getOrDefault(ranking.get(i), "?") + " <gray>– " + roundsSurvived.getOrDefault(ranking.get(i), 0) + " Runden überlebt");

        boolean counts = participants.size() > 1;
        TurnierHook.Result report = TurnierHook.active() ? TurnierHook.result("blockparty") : null;
        for (int i = 0; i < ranking.size(); i++) {
            UUID id = ranking.get(i);
            String name = participants.getOrDefault(id, "?");
            int survived = roundsSurvived.getOrDefault(id, 0);
            boolean won = i == 0;
            if (counts) {
                plugin.stats().record(id, name, won, survived);
                plugin.lobby().gameOver(id, name, won, survived);
                long coins = plugin.getConfig().getLong("coins.participation", 10) + survived * plugin.getConfig().getLong("coins.per-round", 2)
                        + (won ? plugin.getConfig().getLong("coins.win", 50) : 0);
                if (plugin.lobby().addCoins(id, coins)) {
                    Player p = Bukkit.getPlayer(id);
                    if (p != null) Msg.send(p, "<gold>+" + coins + " Coins");
                }
            }
            if (report != null) report.add(id, name, i + 1, 0, survived);
        }
        if (report != null) report.send();
        if (winnerId != null) fireworks(winnerId);
        Bukkit.getScheduler().runTaskLater(plugin, () -> plugin.hologram().refresh(), 60L);
    }

    private void fireworks(UUID winnerId) {
        Color[] colors = {Color.FUCHSIA, Color.YELLOW, Color.AQUA, Color.LIME, Color.ORANGE};
        for (int n = 0; n < 6; n++) {
            int index = n;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Player p = Bukkit.getPlayer(winnerId);
                if (p == null || state != State.ENDING) return;
                p.getWorld().spawn(p.getLocation().add(rnd.nextInt(5) - 2, 1, rnd.nextInt(5) - 2), Firework.class, fw -> {
                    FireworkMeta meta = fw.getFireworkMeta();
                    meta.addEffect(FireworkEffect.builder().with(FireworkEffect.Type.BALL_LARGE).withColor(colors[index % colors.length]).withFade(Color.WHITE).trail(true).build());
                    meta.setPower(1);
                    fw.setFireworkMeta(meta);
                });
            }, 10L + n * 14L);
        }
    }

    private void backToWaiting() {
        state = State.WAITING;
        forced = false;
        round = 0;
        alive.clear();
        target = null;
        grid = null;
        bar.color(BossBar.Color.PINK);
        // gemeinsamer Server: nach dem Spiel immer zurück in die Turnier-Lobby
        String after = TurnierHook.shared() ? "lobby" : plugin.getConfig().getString("game.after-game", "requeue");
        for (Player p : online()) {
            if (after.equalsIgnoreCase("lobby") && plugin.toLobby(p)) continue;
            toWaiting(p);
            plugin.sidebar().update(p, this);
        }
    }

    /** Spiel abbrechen (Admin oder Plugin-Stopp). */
    public void stop(boolean shutdown) {
        music.stop();
        removePowerUp();
        paintFloor(null);
        modifier = null;
        if (shutdown) {
            if (task != null) task.cancel();
            for (Player p : online()) {
                p.hideBossBar(bar);
                reset(p, Bukkit.getDefaultGameMode());
            }
            players.clear();
            return;
        }
        if (state != State.WAITING) {
            broadcast("<red>Das Spiel wurde abgebrochen.");
            backToWaiting();
        }
    }

    /** Zeilen für die Seitenleiste. */
    public List<String> sidebar(Player viewer) {
        List<String> lines = new ArrayList<>();
        if (!running() && state != State.ENDING) {
            lines.add("<gray>Spieler: <white>" + players.size());
            lines.add("<gray>Start ab: <white>" + plugin.getConfig().getInt("game.min-players", 2));
            lines.add("");
            lines.add("<gray>Arena: <white>" + arena.name);
            return lines;
        }
        lines.add("<gray>Runde: <white>" + round);
        lines.add("<gray>Im Spiel: <white>" + alive.size() + "<dark_gray>/" + participants.size());
        lines.add("");
        lines.add("<gray>Farbe: " + (state == State.DANCE || target == null ? "<white>?" : target.tag()));
        if (modifier != null) lines.add("<light_purple>" + modifier.display);
        lines.add("");
        lines.add(alive.contains(viewer.getUniqueId()) ? "<green>Du bist dabei" : "<red>Zuschauer");
        if (secondChance.contains(viewer.getUniqueId())) lines.add("<aqua>Zweite Chance");
        return lines;
    }
}
