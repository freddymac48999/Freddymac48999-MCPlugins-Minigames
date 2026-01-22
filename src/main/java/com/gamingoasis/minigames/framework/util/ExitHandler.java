package com.gamingoasis.minigames.framework.util;

import com.gamingoasis.minigames.framework.match.BaseMatch;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Unified handler for all exit scenarios (win, loss, death, disconnect, elimination)
 * Handles teleportation, inventory restoration, and player state reset
 */
public class ExitHandler {
    private final Plugin plugin;
    private final SpawnLocationManager spawnLocationManager;
    private final InventoryManager inventoryManager;
    private final java.util.Set<java.util.UUID> teleportingPlayers;
    
    public ExitHandler(Plugin plugin, SpawnLocationManager spawnLocationManager, InventoryManager inventoryManager) {
        this.plugin = plugin;
        this.spawnLocationManager = spawnLocationManager;
        this.inventoryManager = inventoryManager;
        this.teleportingPlayers = new java.util.HashSet<>();
    }
    
    /**
     * Exit reasons for tracking
     */
    public enum ExitReason {
        WIN,
        LOSS,
        DEATH,
        DISCONNECT,
        ELIMINATION
    }
    
    /**
     * Handles player exit from match (win, loss, death, disconnect, elimination)
     * Restores inventory, resets state, teleports to spawn
     * 
     * @param player The player exiting
     * @param reason The reason for exit
     * @param match The match the player is exiting from (can be null for disconnect)
     */
    public void exitPlayer(Player player, ExitReason reason, BaseMatch match) {
        if (player == null || !player.isOnline()) {
            return;
        }
        
        // Restore inventory if saved
        if (inventoryManager.hasSavedInventory(player)) {
            inventoryManager.restoreInventory(player);
        }
        
        // Reset player state before teleport
        PlayerStateManager.resetPlayerState(player);
        
        // Get spawn location
        org.bukkit.Location spawnLocation = spawnLocationManager.getSpawnLocation();
        if (spawnLocation == null) {
            plugin.getLogger().warning("Could not get spawn location for player " + player.getName());
            return;
        }
        
        // Track teleporting to prevent fall damage
        teleportingPlayers.add(player.getUniqueId());
        
        // Reset fall distance before teleport
        player.setFallDistance(0);
        
        // Teleport to spawn
        player.teleport(spawnLocation);
        
        // Additional safety checks after teleport
        // Use 2 ticks delay to ensure teleport completes and fall damage is fully prevented
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Always remove teleporting flag, even if player went offline
            teleportingPlayers.remove(player.getUniqueId());
            
            if (player.isOnline()) {
                player.setFallDistance(0);
                player.setFireTicks(0);
                // Ensure health is still max
                if (player.getHealth() < player.getMaxHealth()) {
                    player.setHealth(player.getMaxHealth());
                }
            }
        }, 2L);
    }
    
    /**
     * Checks if a player is currently being teleported (to prevent fall damage)
     * 
     * @param player The player to check
     * @return true if player is being teleported
     */
    public boolean isTeleporting(Player player) {
        if (player == null) {
            return false;
        }
        return teleportingPlayers.contains(player.getUniqueId());
    }
    
    /**
     * Forces a player to respawn (prevents death screen)
     * 
     * @param player The player to respawn
     */
    public void forceRespawn(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        
        try {
            player.spigot().respawn();
        } catch (Exception e) {
            plugin.getLogger().fine("Could not force respawn for " + player.getName() + ": " + e.getMessage());
        }
    }
    
    /**
     * Gets the spawn location manager
     * 
     * @return The spawn location manager
     */
    public SpawnLocationManager getSpawnLocationManager() {
        return spawnLocationManager;
    }
}
