package com.gamingoasis.minigames.framework.config;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ArenaConfig {
    private final ConfigManager configManager;
    private final String configFileName;

    public ArenaConfig(ConfigManager configManager, String configFileName) {
        this.configManager = configManager;
        this.configFileName = configFileName;
    }

    /**
     * Loads all arenas from the configuration file
     */
    public List<Arena> loadArenas(String minigameType) {
        List<Arena> arenas = new ArrayList<>();
        FileConfiguration config = configManager.getConfig(configFileName);
        
        ConfigurationSection arenasSection = config.getConfigurationSection("arenas");
        if (arenasSection == null) {
            return arenas;
        }

        for (String arenaName : arenasSection.getKeys(false)) {
            ConfigurationSection arenaSection = arenasSection.getConfigurationSection(arenaName);
            if (arenaSection == null) {
                continue;
            }

            try {
                Arena arena = parseArena(arenaName, minigameType, arenaSection);
                if (arena != null) {
                    arenas.add(arena);
                }
            } catch (Exception e) {
                Bukkit.getLogger().warning("Failed to load arena " + arenaName + ": " + e.getMessage());
            }
        }

        return arenas;
    }

    private Arena parseArena(String name, String minigameType, ConfigurationSection section) {
        String worldName = section.getString("world");
        if (worldName == null) {
            return null;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            Bukkit.getLogger().warning("World '" + worldName + "' not found for arena " + name);
            return null;
        }

        Arena arena = new Arena(name, minigameType, world);

        // Parse spawn locations
        List<Map<?, ?>> spawnsList = section.getMapList("spawns");
        for (Map<?, ?> spawnMap : spawnsList) {
            double x = getDouble(spawnMap, "x");
            double y = getDouble(spawnMap, "y");
            double z = getDouble(spawnMap, "z");
            float yaw = (float) getDouble(spawnMap, "yaw", 0.0);
            float pitch = (float) getDouble(spawnMap, "pitch", 0.0);
            
            Location spawn = new Location(world, x, y, z, yaw, pitch);
            arena.addSpawnLocation(spawn);
        }

        // Store platform data if present (for sumo and similar games)
        ConfigurationSection platformSection = section.getConfigurationSection("platform");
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

        // Store dq_y for pillars minigame (disqualification Y level)
        if (section.contains("dq_y")) {
            arena.setCustomData("dq_y", section.getInt("dq_y", 0));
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
}
