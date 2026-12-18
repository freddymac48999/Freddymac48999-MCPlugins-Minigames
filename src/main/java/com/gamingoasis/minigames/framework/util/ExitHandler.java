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
     * For offline players (e.g., during PlayerQuitEvent), clears saved inventory to prevent memory leaks
     * Executes winner command if player won
     * 
     * @param player The player exiting (may be null or offline)
     * @param reason The reason for exit
     * @param match The match the player is exiting from (can be null for disconnect)
     */
    public void exitPlayer(Player player, ExitReason reason, BaseMatch match) {
        if (player == null) {
            return;
        }
        
        // Always clear saved inventory, even if player is offline
        // This prevents memory leaks when players disconnect
        if (inventoryManager.hasSavedInventory(player)) {
            if (player.isOnline()) {
                // Player is online - restore inventory normally
                inventoryManager.restoreInventory(player);
            } else {
                // Player is offline (e.g., during PlayerQuitEvent) - just clear saved inventory
                inventoryManager.clearSavedInventory(player);
            }
        }
        
        // Execute winner command if player won (only if online)
        if (reason == ExitReason.WIN && player.isOnline()) {
            executeWinnerCommand(player);
        }
        
        // Only perform teleportation and state reset if player is online
        if (!player.isOnline()) {
            return;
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
                if (player.getHealth() < PlayerStateManager.getMaxHealth(player)) {
                    player.setHealth(PlayerStateManager.getMaxHealth(player));
                }
            }
        }, 2L);
    }
    
    /**
     * Executes the winner command from config for a winning player
     * Replaces {player} placeholder with the player's name
     * 
     * @param player The winning player
     */
    private void executeWinnerCommand(Player player) {
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfig();
        String command = config.getString("settings.winner_command", "");
        
        if (command == null || command.trim().isEmpty()) {
            return; // No command configured
        }
        
        // Replace {player} placeholder with actual player name
        String finalCommand = command.replace("{player}", player.getName());
        
        // Execute command as console to ensure proper permissions
        try {
            org.bukkit.Bukkit.dispatchCommand(org.bukkit.Bukkit.getConsoleSender(), finalCommand);
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to execute winner command for " + player.getName() + ": " + e.getMessage());
            plugin.getLogger().fine("Command was: " + finalCommand);
        }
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
