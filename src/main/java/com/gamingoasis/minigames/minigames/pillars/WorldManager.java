package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Entity;

import java.io.File;

/**
 * Manages world creation, loading, and resetting for Pillars arenas
 */
public class WorldManager {
    private final MinigamePlugin plugin;

    public WorldManager(MinigamePlugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Creates a new empty void world
     */
    public World createWorld(String name) {
        WorldCreator creator = new WorldCreator(name);
        creator.type(WorldType.FLAT);
        creator.generatorSettings("3;minecraft:air;127;decoration"); // Void world preset
        
        World world = creator.createWorld();
        if (world != null) {
            world.setSpawnFlags(false, false); // Disable monster and animal spawning
            plugin.getLogger().info("Created world: " + name);
        }
        
        return world;
    }

    /**
     * Loads an existing world or creates it if it doesn't exist
     */
    public World loadOrCreateWorld(String name) {
        World world = Bukkit.getWorld(name);
        
        if (world != null) {
            return world;
        }
        
        // Check if world folder exists
        File worldFolder = new File(Bukkit.getWorldContainer(), name);
        if (worldFolder.exists() && worldFolder.isDirectory()) {
            // World folder exists but not loaded, try to load it
            WorldCreator creator = new WorldCreator(name);
            world = creator.createWorld();
            if (world != null) {
                plugin.getLogger().info("Loaded existing world: " + name);
                return world;
            }
        }
        
        // World doesn't exist, create it
        return createWorld(name);
    }

    /**
     * Checks if a world exists (loaded or as folder)
     */
    public boolean worldExists(String name) {
        if (Bukkit.getWorld(name) != null) {
            return true;
        }
        
        File worldFolder = new File(Bukkit.getWorldContainer(), name);
        return worldFolder.exists() && worldFolder.isDirectory();
    }

    /**
     * Resets a world by clearing all blocks and entities in loaded chunks
     */
    public void resetWorld(World world) {
        if (world == null) {
            return;
        }
        
        plugin.getLogger().info("Resetting world: " + world.getName());
        
        // Clear all entities
        for (Entity entity : world.getEntities()) {
            entity.remove();
        }
        
        // Clear blocks in loaded chunks
        // Note: This only clears loaded chunks. Full reset would require
        // unloading/reloading chunks or using world edit plugin
        // For MVP, this should be sufficient since pillars are only in center area
        
        // Clear blocks in a reasonable area around spawn (where pillars would be)
        // Extended area to cover pillar radius + some padding
        int clearRadius = 100; // Clear 100 blocks radius from 0,0
        int minY = 0;
        int maxY = 256;
        
        for (int x = -clearRadius; x <= clearRadius; x++) {
            for (int z = -clearRadius; z <= clearRadius; z++) {
                for (int y = minY; y <= maxY; y++) {
                    world.getBlockAt(x, y, z).setType(org.bukkit.Material.AIR, false);
                }
            }
        }
        
        plugin.getLogger().info("World reset complete: " + world.getName());
    }
}
