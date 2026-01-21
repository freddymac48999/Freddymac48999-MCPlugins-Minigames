package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.config.ArenaConfig;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.Bukkit;

import java.util.*;

/**
 * Configuration loader for Pillars of Fortune minigame arenas
 */
public class PillarsConfig {
    private static final String CONFIG_FILE = "arenas/pillars.yml";
    private static final String MINIGAME_TYPE = "pillars";

    private final ArenaConfig arenaConfig;

    public PillarsConfig(ConfigManager configManager) {
        this.arenaConfig = new ArenaConfig(configManager, CONFIG_FILE);
    }

    /**
     * Loads all Pillars arenas from configuration
     */
    public List<Arena> loadArenas() {
        List<Arena> arenas = arenaConfig.loadArenas(MINIGAME_TYPE);
        
        // Validate world names and filter out invalid arenas
        Set<String> usedWorldNames = new HashSet<>();
        Map<String, String> worldToArenaMap = new HashMap<>(); // Track which arena uses which world
        List<Arena> validArenas = new ArrayList<>();
        
        for (Arena arena : arenas) {
            String worldName = arena.getWorld().getName();
            String arenaName = arena.getName();
            
            if (!validateWorldName(arenaName, worldName, usedWorldNames, worldToArenaMap)) {
                continue; // Skip invalid arena
            }
            
            usedWorldNames.add(worldName);
            worldToArenaMap.put(worldName, arenaName);
            
            // Calculate and store arena bounds
            if (!arena.getSpawnLocations().isEmpty()) {
                ArenaBounds bounds = ArenaBounds.calculateFromSpawns(arena.getSpawnLocations(), 10);
                arena.setCustomData("arena_bounds", bounds.toMap());
            }
            
            validArenas.add(arena);
        }
        
        return validArenas;
    }

    /**
     * Validates that an arena's world name is acceptable
     * @param arenaName The name of the arena being validated
     * @param worldName The world name to validate
     * @param usedWorldNames Set of world names already used by other arenas
     * @param worldToArenaMap Map of world names to arena names for conflict reporting
     * @return true if valid, false otherwise
     */
    private boolean validateWorldName(String arenaName, String worldName, 
                                     Set<String> usedWorldNames, 
                                     Map<String, String> worldToArenaMap) {
        // Check if world name is "world" (case-insensitive)
        if (worldName.equalsIgnoreCase("world")) {
            Bukkit.getLogger().warning("Arena '" + arenaName + "' cannot use 'world' as its world name - use a dedicated world. Arena skipped.");
            return false;
        }
        
        // Check for duplicate world names
        if (usedWorldNames.contains(worldName)) {
            String conflictingArena = worldToArenaMap.get(worldName);
            Bukkit.getLogger().warning("Arena '" + arenaName + "' conflicts with arena '" + conflictingArena + 
                    "' - both use world '" + worldName + "'. Each arena must have a unique world. Arena skipped.");
            return false;
        }
        
        return true;
    }

    public String getConfigFile() {
        return CONFIG_FILE;
    }

    /**
     * Gets the minimum player count required to start a match for an arena
     */
    public static int getRequiredPlayers(String arenaName) {
        switch (arenaName) {
            case "arena1":
                return 4;
            case "arena2":
                return 2;
            case "arena3":
                return 12;
            default:
                return 0;
        }
    }

    /**
     * Gets the maximum player capacity for an arena
     */
    public static int getMaxPlayers(String arenaName) {
        switch (arenaName) {
            case "arena1":
                return 8;
            case "arena2":
                return 2;
            case "arena3":
                return 16;
            default:
                return 0;
        }
    }

    /**
     * Returns true if the arena requires a waiting period after minimum players join
     */
    public static boolean needsWaitingPeriod(String arenaName) {
        return "arena1".equals(arenaName) || "arena3".equals(arenaName);
    }
}
