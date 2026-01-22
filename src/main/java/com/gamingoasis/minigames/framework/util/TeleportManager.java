package com.gamingoasis.minigames.framework.util;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.List;

/**
 * Handles all teleportation logic (spawn, arena spawns, with state reset)
 */
public class TeleportManager {
    private final SpawnLocationManager spawnLocationManager;
    
    public TeleportManager(SpawnLocationManager spawnLocationManager) {
        this.spawnLocationManager = spawnLocationManager;
    }
    
    /**
     * Teleports players to their arena spawn locations
     * Resets player state (health, hunger, saturation)
     * 
     * @param players The players to teleport
     * @param arena The arena with spawn locations
     */
    public void teleportToArenaSpawns(List<Player> players, Arena arena) {
        if (players == null || arena == null) {
            return;
        }
        
        List<Location> spawns = arena.getSpawnLocations();
        
        for (int i = 0; i < players.size() && i < spawns.size(); i++) {
            Player player = players.get(i);
            if (player != null && player.isOnline()) {
                Location spawn = spawns.get(i);
                
                // Reset player state before teleport
                PlayerStateManager.resetPlayerState(player);
                
                // Teleport to spawn
                player.teleport(spawn);
            }
        }
    }
    
    /**
     * Gets the spawn/lobby location from config
     * 
     * @return The spawn location
     */
    public Location getSpawnLocation() {
        return spawnLocationManager.getSpawnLocation();
    }
}
