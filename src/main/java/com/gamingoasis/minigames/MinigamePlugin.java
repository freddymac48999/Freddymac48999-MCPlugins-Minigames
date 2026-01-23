package com.gamingoasis.minigames;

import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.commands.MinigameCommand;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import com.gamingoasis.minigames.framework.listeners.FrameworkListener;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.queue.QueueManager;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import com.gamingoasis.minigames.framework.stats.MinigamesPlaceholderExpansion;
import com.gamingoasis.minigames.framework.stats.StatsManager;
import com.gamingoasis.minigames.framework.util.*;
import com.gamingoasis.minigames.minigames.sumo.SumoMinigame;
import com.gamingoasis.minigames.minigames.pillars.PillarsMinigame;
import org.bukkit.plugin.java.JavaPlugin;

public class MinigamePlugin extends JavaPlugin {
    private ConfigManager configManager;
    private ArenaManager arenaManager;
    private MatchManager matchManager;
    private MinigameRegistry minigameRegistry;
    private QueueManager queueManager;
    
    // New framework managers
    private SpawnLocationManager spawnLocationManager;
    private InventoryManager inventoryManager;
    private ExitHandler exitHandler;
    private CountdownManager countdownManager;
    private TeleportManager teleportManager;
    private ArenaStateManager arenaStateManager;
    private StatsManager statsManager;

    @Override
    public void onEnable() {
        // Save default config
        saveDefaultConfig();

        // Initialize framework components
        configManager = new ConfigManager(this);
        arenaManager = new ArenaManager();
        matchManager = new MatchManager();
        minigameRegistry = new MinigameRegistry(arenaManager, matchManager);
        queueManager = new QueueManager(minigameRegistry, arenaManager, matchManager, this);
        
        // Initialize new framework managers
        spawnLocationManager = new SpawnLocationManager(this);
        inventoryManager = new InventoryManager();
        exitHandler = new ExitHandler(this, spawnLocationManager, inventoryManager);
        countdownManager = new CountdownManager(this);
        teleportManager = new TeleportManager(spawnLocationManager);
        arenaStateManager = new ArenaStateManager();
        statsManager = new StatsManager(this, configManager);

        // Register framework listeners
        getServer().getPluginManager().registerEvents(
                new FrameworkListener(queueManager, matchManager, exitHandler), this);

        // Register framework command
        MinigameCommand command = new MinigameCommand(this, minigameRegistry, queueManager, matchManager);
        getCommand("minigame").setExecutor(command);
        getCommand("minigame").setTabCompleter(command);

        // Register minigames
        registerMinigames();
        
        // Register PlaceholderAPI expansion if available
        registerPlaceholderAPI();

        // Schedule periodic stats save (every 5 minutes)
        getServer().getScheduler().runTaskTimerAsynchronously(this, () -> {
            if (statsManager != null) {
                statsManager.saveStats();
            }
        }, 6000L, 6000L); // 5 minutes = 6000 ticks

        getLogger().info("Minigame Framework has been enabled!");
    }

    @Override
    public void onDisable() {
        // Save stats before shutdown
        if (statsManager != null) {
            statsManager.saveStatsSync();
        }
        
        // Disable all minigames
        if (minigameRegistry != null) {
            for (com.gamingoasis.minigames.framework.minigame.Minigame minigame : minigameRegistry.getAllMinigames()) {
                minigame.onDisable();
            }
        }

        // Clear managers
        if (matchManager != null) {
            matchManager.clear();
        }
        if (queueManager != null) {
            queueManager.clear();
        }
        if (arenaManager != null) {
            arenaManager.clear();
        }
        if (inventoryManager != null) {
            inventoryManager.clearAll();
        }

        getLogger().info("Minigame Framework has been disabled!");
    }

    private void registerMinigames() {
        // Get the main config to check enabled minigames
        org.bukkit.configuration.file.FileConfiguration config = getConfig();
        
        // Register Sumo minigame if enabled
        if (config.getBoolean("minigames.sumo", true)) {
            SumoMinigame sumoMinigame = new SumoMinigame(this, configManager, minigameRegistry);
            minigameRegistry.register(sumoMinigame);
            getLogger().info("Registered Sumo minigame");
        } else {
            getLogger().info("Sumo minigame is disabled in config");
        }

        // Register Pillars of Fortune minigame if enabled
        if (config.getBoolean("minigames.pillars", true)) {
            PillarsMinigame pillarsMinigame = new PillarsMinigame(this, configManager, minigameRegistry);
            minigameRegistry.register(pillarsMinigame);
            getLogger().info("Registered Pillars of Fortune minigame");
        } else {
            getLogger().info("Pillars of Fortune minigame is disabled in config");
        }

        getLogger().info("Registered " + minigameRegistry.getAllMinigames().size() + " minigame(s)");
    }

    public ConfigManager getConfigManager() {
        return configManager;
    }

    public ArenaManager getArenaManager() {
        return arenaManager;
    }

    public MatchManager getMatchManager() {
        return matchManager;
    }

    public MinigameRegistry getMinigameRegistry() {
        return minigameRegistry;
    }

    public QueueManager getQueueManager() {
        return queueManager;
    }
    
    public SpawnLocationManager getSpawnLocationManager() {
        return spawnLocationManager;
    }
    
    public InventoryManager getInventoryManager() {
        return inventoryManager;
    }
    
    public ExitHandler getExitHandler() {
        return exitHandler;
    }
    
    public CountdownManager getCountdownManager() {
        return countdownManager;
    }
    
    public TeleportManager getTeleportManager() {
        return teleportManager;
    }
    
    public ArenaStateManager getArenaStateManager() {
        return arenaStateManager;
    }
    
    public StatsManager getStatsManager() {
        return statsManager;
    }
    
    /**
     * Registers PlaceholderAPI expansion if PlaceholderAPI is available
     */
    private void registerPlaceholderAPI() {
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            MinigamesPlaceholderExpansion expansion = new MinigamesPlaceholderExpansion(
                    statsManager, minigameRegistry, arenaManager);
            if (expansion.register()) {
                getLogger().info("PlaceholderAPI expansion registered successfully!");
            } else {
                getLogger().warning("Failed to register PlaceholderAPI expansion!");
            }
        } else {
            getLogger().info("PlaceholderAPI not found - placeholders will not be available");
        }
    }

    /**
     * Reloads all configuration files and re-registers arenas
     */
    public void reloadConfigs() {
        // Reload main config
        reloadConfig();
        
        // Clear existing arenas
        arenaManager.clear();
        
        // Reload arenas for all minigames
        for (com.gamingoasis.minigames.framework.minigame.Minigame minigame : minigameRegistry.getAllMinigames()) {
            minigame.loadArenas();
            getLogger().info("Reloaded arenas for " + minigame.getDisplayName());
        }
        
        getLogger().info("Configuration reloaded successfully!");
    }
}
