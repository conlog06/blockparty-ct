package de.crafterteam.blockparty.listener;

import de.crafterteam.blockparty.BlockPartyPlugin;
import de.crafterteam.blockparty.game.Game;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;

/** Schutz und Bedienung im Spiel. */
public class GameListener implements Listener {
    private final BlockPartyPlugin plugin;

    public GameListener(BlockPartyPlugin plugin) {
        this.plugin = plugin;
    }

    private Game game(Player p) {
        return plugin.games().of(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        // gemeinsamer Server mit dem Turnier-Plugin: niemanden automatisch ins Spiel holen
        if (!plugin.getConfig().getBoolean("game.autojoin", true) || de.crafterteam.blockparty.bridge.TurnierHook.shared()) return;
        Player p = event.getPlayer();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || game(p) != null) return;
            Game best = plugin.games().best();
            if (best != null) best.join(p);
        }, 5L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Game game = game(event.getPlayer());
        if (game != null) game.leave(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        Game game = game(victim);
        if (game == null) return;
        // Sonderrunde "Schubsen": Schläge ohne Schaden, aber mit Rückstoß
        if (event instanceof EntityDamageByEntityEvent by && by.getDamager() instanceof Player attacker
                && game.modifier() == Game.Modifier.KNOCKBACK && game.running()
                && game.isAlive(victim.getUniqueId()) && game.isAlive(attacker.getUniqueId())) {
            event.setDamage(0);
            return;
        }
        event.setCancelled(true);
    }

    @EventHandler
    public void onFood(FoodLevelChangeEvent event) {
        if (event.getEntity() instanceof Player p && game(p) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        if (game(event.getPlayer()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent event) {
        if (game(event.getPlayer()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player p && game(p) != null && p.getGameMode() != GameMode.CREATIVE) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (game(event.getPlayer()) != null) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (game(event.getPlayer()) != null) event.setCancelled(true);
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player p = event.getPlayer();
        Game game = game(p);
        if (game == null) return;
        event.setCancelled(true);
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = event.getItem();
        if (item == null || game.running()) return;
        if (item.getType() == Material.RED_BED) {
            if (!plugin.toLobby(p)) game.leave(p);
        } else if (item.getType() == Material.NETHER_STAR) {
            p.performCommand("blockparty stats");
        }
    }
}
