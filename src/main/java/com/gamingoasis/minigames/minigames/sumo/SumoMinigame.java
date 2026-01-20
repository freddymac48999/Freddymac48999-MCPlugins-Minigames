package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;

import java.util.List;

public class SumoMinigame implements Minigame {
    private static final String NAME = "sumo";
    private static final String DISPLAY_NAME = "Sumo Arena";
    private static final String CONFIG_FILE = "arenas/sumo.yml";
    private static final int REQUIRED_PLAYERS = 2;

    private final MinigamePlugin plugin;
    private final ConfigManager configManager;
    private final MinigameRegistry registry;
    private final SumoConfig sumoConfig;
    private SumoListener listener;

    public SumoMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.sumoConfig = new SumoConfig(configManager);
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public String getDisplayName() {
        return DISPLAY_NAME;
    }

    @Override
    public String getCommandName() {
        return NAME;
    }

    @Override
    public int getRequiredPlayers() {
        return REQUIRED_PLAYERS;
    }

    @Override
    public BaseMatch createMatch(Arena arena, List<Player> players) {
        return new SumoMatch(arena, players, plugin);
    }

    @Override
    public void loadArenas() {
        ArenaManager arenaManager = plugin.getArenaManager();
        List<Arena> arenas = sumoConfig.loadArenas();
        
        for (Arena arena : arenas) {
            arenaManager.registerArena(arena);
        }
        
        plugin.getLogger().info("Loaded " + arenas.size() + " Sumo arena(s)");
    }

    @Override
    public String getConfigFile() {
        return CONFIG_FILE;
    }

    @Override
    public void onEnable() {
        // Register sumo-specific listeners
        listener = new SumoListener(plugin.getMatchManager(), registry);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void onDisable() {
        // Listener will be automatically unregistered when plugin disables
        listener = null;
    }

    @Override
    public List<Command> getCommands() {
        return List.of(); // No custom commands for now
    }
}
