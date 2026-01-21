package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.Map;

public class PillarsListener implements Listener {
    private final MatchManager matchManager;
    private final MinigamePlugin plugin;

    public PillarsListener(MatchManager matchManager, MinigamePlugin plugin) {
        this.matchManager = matchManager;
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Eliminate player
            pillarsMatch.eliminatePlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            if (pillarsMatch.getState() != com.gamingoasis.minigames.framework.match.MatchState.IN_PROGRESS) {
                return;
            }

            if (!pillarsMatch.isAlive(player)) {
                return; // Already eliminated
            }

            // Get dq_y from arena
            Object dqYObj = match.getArena().getCustomData("dq_y");
            int dqY = (dqYObj != null) ? (Integer) dqYObj : 0;

            double playerY = player.getLocation().getY();

            // Handle void fall
            if (playerY < dqY) {
                if (pillarsMatch.getActiveMode() == RoundMode.VOID_TELEPORT) {
                    handleVoidTeleport(pillarsMatch, player);
                } else {
                    // Normal elimination
                    pillarsMatch.eliminatePlayer(player);
                }
            }
        }
    }

    private void handleVoidTeleport(PillarsMatch match, Player player) {
        if (!match.canVoidTeleport(player)) {
            return; // On cooldown
        }

        // Find player's spawn location
        Location spawnLoc = findPlayerSpawn(match, player);
        if (spawnLoc != null) {
            player.teleport(spawnLoc);
            
            // Apply penalty
            FileConfiguration config = plugin.getConfig();
            double penaltyDamage = config.getDouble("pillars.modes.VOID_TELEPORT.penalty_damage", 2.0);
            if (penaltyDamage > 0) {
                player.damage(penaltyDamage);
            }

            // Set cooldown
            match.setVoidTeleportCooldown(player);
            
            player.sendMessage("§cYou fell into the void! Teleported back with a penalty.");
        } else {
            // Fallback: eliminate if spawn not found
            match.eliminatePlayer(player);
        }
    }

    private Location findPlayerSpawn(PillarsMatch match, Player player) {
        // Find which spawn index this player was at
        var spawns = match.getArena().getSpawnLocations();
        var players = match.getOnlinePlayers();
        
        int index = -1;
        for (int i = 0; i < players.size(); i++) {
            if (players.get(i).equals(player)) {
                index = i;
                break;
            }
        }
        
        if (index >= 0 && index < spawns.size()) {
            return spawns.get(index);
        }
        
        // Fallback to first spawn
        return spawns.isEmpty() ? null : spawns.get(0);
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            // Allow all damage in pillars matches - no protections
            // Void damage will be handled by move event for elimination check
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                // Set damage to 0 to prevent void kill message, but player will be eliminated by move event
                event.setDamage(0);
            }
            // All other damage types are fully allowed
        }
    }
}
