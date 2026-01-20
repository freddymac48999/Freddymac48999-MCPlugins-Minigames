package com.gamingoasis.minigames.framework.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.util.logging.Level;

public class ConfigManager {
    private final Plugin plugin;

    public ConfigManager(Plugin plugin) {
        this.plugin = plugin;
    }

    /**
     * Loads or creates a configuration file
     */
    public FileConfiguration getConfig(String fileName) {
        File configFile = new File(plugin.getDataFolder(), fileName);
        
        if (!configFile.exists()) {
            // Create parent directories if needed
            configFile.getParentFile().mkdirs();
            
            // Try to copy from resources
            InputStream resource = plugin.getResource(fileName);
            if (resource != null) {
                try {
                    Files.copy(resource, configFile.toPath());
                } catch (Exception e) {
                    plugin.getLogger().log(Level.SEVERE, "Could not save " + fileName, e);
                }
            }
        }

        return YamlConfiguration.loadConfiguration(configFile);
    }

    /**
     * Saves a configuration file
     */
    public void saveConfig(FileConfiguration config, String fileName) {
        File configFile = new File(plugin.getDataFolder(), fileName);
        try {
            config.save(configFile);
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save " + fileName, e);
        }
    }

    /**
     * Reloads a configuration file
     */
    public FileConfiguration reloadConfig(String fileName) {
        return getConfig(fileName);
    }
}
