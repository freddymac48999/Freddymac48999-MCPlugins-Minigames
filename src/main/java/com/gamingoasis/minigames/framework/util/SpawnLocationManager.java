package com.gamingoasis.minigames.framework.util;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Manages spawn/lobby location access from configuration
 * Supports settings.spawn_world, settings.lobby_world, or settings.default_spawn_world
 * Defaults to world spawn if not specified
 */
public class SpawnLocationManager {
    private final Plugin plugin;
    
    public SpawnLocationManager(Plugin plugin) {
        this.plugin = plugin;
    }
    
    /**
     * Gets the spawn/lobby location from config
     * Checks in order: spawn_world, lobby_world, default_spawn_world
     * Defaults to "world" if none specified
     * 
     * @return The spawn location, or world spawn if world not found
     */
    public Location getSpawnLocation() {
        FileConfiguration config = plugin.getConfig();
        
        // Check for spawn_world first, then lobby_world, then default_spawn_world (backward compatibility)
        String worldName = config.getString("settings.spawn_world");
        if (worldName == null || worldName.isEmpty()) {
            worldName = config.getString("settings.lobby_world");
        }
        if (worldName == null || worldName.isEmpty()) {
            worldName = config.getString("settings.default_spawn_world", "world");
        }
        
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            // Fallback to first available world
            List<World> worlds = Bukkit.getWorlds();
            if (!worlds.isEmpty()) {
                world = worlds.get(0);
                plugin.getLogger().warning("Spawn world '" + worldName + "' not found, using '" + world.getName() + "' instead");
            } else {
                // Last resort - this shouldn't happen
                plugin.getLogger().severe("No worlds available! Cannot get spawn location.");
                return null;
            }
        }
        
        return world.getSpawnLocation();
    }
    
    /**
     * Gets the spawn world name from config
     * 
     * @return The spawn world name, or "world" if not specified
     */
    public String getSpawnWorldName() {
        FileConfiguration config = plugin.getConfig();
        
        String worldName = config.getString("settings.spawn_world");
        if (worldName == null || worldName.isEmpty()) {
            worldName = config.getString("settings.lobby_world");
        }
        if (worldName == null || worldName.isEmpty()) {
            worldName = config.getString("settings.default_spawn_world", "world");
        }
        
        return worldName;
    }
}
