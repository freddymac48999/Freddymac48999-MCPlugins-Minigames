package com.gamingoasis.minigames.minigames.sumo;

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
 * Configuration loader for Sumo minigame arenas
 * Loads arenas from individual files in the arenas/sumo/ directory
 */
public class SumoConfig {
    private static final String ARENAS_DIR = "arenas/sumo";
    private static final String MINIGAME_TYPE = "sumo";

    private final ConfigManager configManager;
    private final MinigamePlugin plugin;

    public SumoConfig(ConfigManager configManager, MinigamePlugin plugin) {
        this.configManager = configManager;
        this.plugin = plugin;
    }

    /**
     * Loads all Sumo arenas from individual files in the arenas/sumo/ directory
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

        // Parse platform data
        ConfigurationSection platformSection = config.getConfigurationSection("platform");
        if (platformSection != null) {
            Map<String, Object> platformData = new HashMap<>();
            
            // Parse new corner-based format
            ConfigurationSection corner1Section = platformSection.getConfigurationSection("corner1");
            ConfigurationSection corner2Section = platformSection.getConfigurationSection("corner2");
            
            if (corner1Section != null && corner2Section != null) {
                // Get corner coordinates (handle both int and double - convert to block coordinates)
                int corner1X = (int) Math.floor(corner1Section.getDouble("x"));
                int corner1Z = (int) Math.floor(corner1Section.getDouble("z"));
                int corner2X = (int) Math.floor(corner2Section.getDouble("x"));
                int corner2Z = (int) Math.floor(corner2Section.getDouble("z"));
                
                // Derive min/max from corners
                int minX = Math.min(corner1X, corner2X);
                int maxX = Math.max(corner1X, corner2X);
                int minZ = Math.min(corner1Z, corner2Z);
                int maxZ = Math.max(corner1Z, corner2Z);
                
                platformData.put("min_x", minX);
                platformData.put("max_x", maxX);
                platformData.put("min_z", minZ);
                platformData.put("max_z", maxZ);
                platformData.put("floor_y", platformSection.getInt("floor_y"));
                platformData.put("dq_y", platformSection.getInt("dq_y"));
            } else {
                // Fallback to old format for backwards compatibility
                platformData.put("min_x", platformSection.getInt("min_x"));
                platformData.put("max_x", platformSection.getInt("max_x"));
                platformData.put("min_z", platformSection.getInt("min_z"));
                platformData.put("max_z", platformSection.getInt("max_z"));
                platformData.put("floor_y", platformSection.getInt("base_y", platformSection.getInt("floor_y")));
                platformData.put("dq_y", platformSection.getInt("dq_y", 0));
            }
            
            arena.setCustomData("platform", platformData);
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
     * Gets the minimum player count required to start a match for an arena type
     */
    public static int getRequiredPlayers(String arenaType) {
        switch (arenaType) {
            case "type1":  // 1v1
                return 2;
            case "type2":  // 4 FFA - trigger 30s countdown at 3
                return 3;
            default:
                return 0;
        }
    }

    /**
     * Gets the maximum player capacity for an arena type
     */
    public static int getMaxPlayers(String arenaType) {
        switch (arenaType) {
            case "type1":  // 1v1
                return 2;
            case "type2":  // 4 FFA
                return 4;
            default:
                return 0;
        }
    }

    /**
     * Returns true if the arena type requires a waiting period (30s countdown) after trigger threshold
     */
    public static boolean needsWaitingPeriod(String arenaType) {
        return "type2".equals(arenaType);
    }
}
