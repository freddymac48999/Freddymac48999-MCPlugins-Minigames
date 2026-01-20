package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.config.ArenaConfig;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Configuration loader for Pillars of Fortune minigame arenas
 */
public class PillarsConfig extends ArenaConfig {
    private static final String CONFIG_FILE = "arenas/pillars.yml";
    private static final String MINIGAME_TYPE = "pillars";
    private final ConfigManager configManager;
    private final WorldManager worldManager;

    public PillarsConfig(ConfigManager configManager, WorldManager worldManager) {
        super(configManager, CONFIG_FILE);
        this.configManager = configManager;
        this.worldManager = worldManager;
    }

    /**
     * Loads all Pillars arenas from configuration
     */
    public List<Arena> loadArenas() {
        List<Arena> arenas = new ArrayList<>();
        FileConfiguration config = configManager.getConfig(CONFIG_FILE);
        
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
                Arena arena = parsePillarsArena(arenaName, arenaSection);
                if (arena != null) {
                    arenas.add(arena);
                }
            } catch (Exception e) {
                Bukkit.getLogger().warning("Failed to load Pillars arena " + arenaName + ": " + e.getMessage());
            }
        }

        return arenas;
    }

    private Arena parsePillarsArena(String name, ConfigurationSection section) {
        String worldName = section.getString("world_name");
        if (worldName == null) {
            // Fallback to old "world" key for backwards compatibility
            worldName = section.getString("world");
        }
        if (worldName == null) {
            Bukkit.getLogger().warning("No world_name specified for arena " + name);
            return null;
        }

        // Load or create world
        World world = worldManager.loadOrCreateWorld(worldName);
        if (world == null) {
            Bukkit.getLogger().warning("Failed to load/create world '" + worldName + "' for arena " + name);
            return null;
        }

        Arena arena = new Arena(name, MINIGAME_TYPE, world);

        // Get required players
        int requiredPlayers = section.getInt("required_players", 2);
        arena.setCustomData("required_players", requiredPlayers);
        arena.setCustomData("world_name", worldName);

        // Parse template settings
        ConfigurationSection templateSection = section.getConfigurationSection("template");
        if (templateSection != null) {
            Map<String, Object> templateData = new HashMap<>();
            
            // Parse center
            ConfigurationSection centerSection = templateSection.getConfigurationSection("center");
            if (centerSection != null) {
                double centerX = centerSection.getDouble("x", 0);
                double centerY = centerSection.getDouble("y", 80);
                double centerZ = centerSection.getDouble("z", 0);
                Location center = new Location(world, centerX, centerY, centerZ);
                templateData.put("center", center);
            } else {
                // Default center at 0,80,0
                templateData.put("center", new Location(world, 0, 80, 0));
            }
            
            double radius = templateSection.getDouble("radius", 20.0);
            templateData.put("radius", radius);
            
            int voidY = templateSection.getInt("void_y", 0);
            templateData.put("void_y", voidY);
            
            int pillarHeight = templateSection.getInt("pillar_height", -1);
            if (pillarHeight > 0) {
                templateData.put("pillar_height", pillarHeight);
            }
            
            arena.setCustomData("template", templateData);
        } else {
            // No template section - use defaults
            Map<String, Object> templateData = new HashMap<>();
            templateData.put("center", new Location(world, 0, 80, 0));
            templateData.put("radius", 20.0);
            templateData.put("void_y", 0);
            arena.setCustomData("template", templateData);
        }

        // Parse lobby spawn (can be in different world)
        ConfigurationSection lobbySection = section.getConfigurationSection("lobby_spawn");
        if (lobbySection != null) {
            String lobbyWorldName = lobbySection.getString("world", worldName);
            World lobbyWorld = Bukkit.getWorld(lobbyWorldName);
            if (lobbyWorld != null) {
                Location lobbySpawn = parseLocation(lobbyWorld, lobbySection);
                if (lobbySpawn != null) {
                    arena.setCustomData("lobby_spawn", lobbySpawn);
                }
            }
        }

        // Parse spectator spawn (can be in different world)
        ConfigurationSection spectatorSection = section.getConfigurationSection("spectator_spawn");
        if (spectatorSection != null) {
            String spectatorWorldName = spectatorSection.getString("world", worldName);
            World spectatorWorld = Bukkit.getWorld(spectatorWorldName);
            if (spectatorWorld != null) {
                Location spectatorSpawn = parseLocation(spectatorWorld, spectatorSection);
                if (spectatorSpawn != null) {
                    arena.setCustomData("spectator_spawn", spectatorSpawn);
                }
            }
        }

        return arena;
    }

    private Location parseLocation(World world, ConfigurationSection section) {
        double x = section.getDouble("x");
        double y = section.getDouble("y");
        double z = section.getDouble("z");
        float yaw = (float) section.getDouble("yaw", 0.0);
        float pitch = (float) section.getDouble("pitch", 0.0);
        
        return new Location(world, x, y, z, yaw, pitch);
    }

    /**
     * Gets the WorldManager instance
     */
    public WorldManager getWorldManager() {
        return worldManager;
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


    public String getConfigFile() {
        return CONFIG_FILE;
    }
}
