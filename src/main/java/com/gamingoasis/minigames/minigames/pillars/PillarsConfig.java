package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.io.File;
import java.util.*;

/**
 * Configuration loader for Pillars of Fortune minigame arenas
 * Loads arenas from individual files in the arenas/pillars/ directory
 */
public class PillarsConfig {
    private static final String ARENAS_DIR = "arenas/pillars";
    private static final String MINIGAME_TYPE = "pillars";

    private final ConfigManager configManager;
    private final MinigamePlugin plugin;

    public PillarsConfig(ConfigManager configManager, MinigamePlugin plugin) {
        this.configManager = configManager;
        this.plugin = plugin;
    }

    /**
     * Loads all Pillars arenas from individual files in the arenas/pillars/ directory
     */
    public List<Arena> loadArenas() {
        List<Arena> validArenas = new ArrayList<>();
        File arenasDir = new File(plugin.getDataFolder(), ARENAS_DIR);
        
        // Create directory if it doesn't exist
        if (!arenasDir.exists()) {
            arenasDir.mkdirs();
            return validArenas; // Return empty list if directory doesn't exist
        }
        
        // Get all .yml files in the directory
        File[] arenaFiles = arenasDir.listFiles((dir, name) -> name.endsWith(".yml"));
        if (arenaFiles == null) {
            return validArenas;
        }
        
        // Validate world names and filter out invalid arenas
        Set<String> usedWorldNames = new HashSet<>();
        Map<String, String> worldToArenaMap = new HashMap<>();
        
        for (File arenaFile : arenaFiles) {
            String arenaName = arenaFile.getName().replace(".yml", "");
            String configPath = ARENAS_DIR + "/" + arenaFile.getName();
            
            try {
                FileConfiguration config = configManager.getConfig(configPath);
                Arena arena = parseArena(arenaName, config);
                
                if (arena != null) {
                    String worldName = arena.getWorld().getName();
                    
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
            } catch (Exception e) {
                plugin.getLogger().warning("Failed to load arena " + arenaName + ": " + e.getMessage());
            }
        }
        
        return validArenas;
    }

    /**
     * Parses an arena from a configuration file
     */
    private Arena parseArena(String name, FileConfiguration config) {
        String worldName = config.getString("world");
        if (worldName == null || worldName.isEmpty()) {
            plugin.getLogger().warning("Arena '" + name + "' has no world specified - skipping");
            return null;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("World '" + worldName + "' not found for arena " + name);
            return null;
        }

        Arena arena = new Arena(name, MINIGAME_TYPE, world);

        // Parse spawn locations
        List<Map<?, ?>> spawnsList = config.getMapList("spawns");
        for (Map<?, ?> spawnMap : spawnsList) {
            double x = getDouble(spawnMap, "x");
            double y = getDouble(spawnMap, "y");
            double z = getDouble(spawnMap, "z");
            float yaw = (float) getDouble(spawnMap, "yaw", 0.0);
            float pitch = (float) getDouble(spawnMap, "pitch", 0.0);
            
            Location spawn = new Location(world, x, y, z, yaw, pitch);
            arena.addSpawnLocation(spawn);
        }

        // Store dq_y for pillars minigame (disqualification Y level)
        if (config.contains("dq_y")) {
            arena.setCustomData("dq_y", config.getInt("dq_y", 0));
        }

        return arena;
    }

    private double getDouble(Map<?, ?> map, String key) {
        return getDouble(map, key, 0.0);
    }

    private double getDouble(Map<?, ?> map, String key, double defaultValue) {
        Object value = map.get(key);
        if (value instanceof Number) {
            return ((Number) value).doubleValue();
        }
        return defaultValue;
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

    public String getArenasDir() {
        return ARENAS_DIR;
    }

    /**
     * Gets the minimum player count required to start a match for an arena
     */
    public static int getRequiredPlayers(String arenaName) {
        switch (arenaName) {
            case "type1":  // 1v1
                return 2;
            case "type2":  // 4 FFA - trigger 30s countdown at 3
                return 3;
            case "type3":  // 8 FFA - trigger 30s countdown at 6
                return 6;
            case "type4":  // 16 FFA - trigger 30s countdown at 12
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
            case "type1":  // 1v1
                return 2;
            case "type2":  // 4 FFA
                return 4;
            case "type3":  // 8 FFA
                return 8;
            case "type4":  // 16 FFA
                return 16;
            default:
                return 0;
        }
    }

    /**
     * Returns true if the arena requires a waiting period after minimum players join
     */
    public static boolean needsWaitingPeriod(String arenaName) {
        // FFA types (type2, type3, type4) use 30s countdown after trigger threshold
        return "type2".equals(arenaName) || "type3".equals(arenaName) || "type4".equals(arenaName);
    }
}
