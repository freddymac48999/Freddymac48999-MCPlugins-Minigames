package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.config.ConfigManager;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;

import java.util.List;

public class SumoMinigame implements Minigame {
    private static final String NAME = "sumo";
    private static final String DISPLAY_NAME = "Sumo Arena";
    private static final String CONFIG_DIR = "arenas/sumo";
    private static final int REQUIRED_PLAYERS = 0; // Not used with per-arena queues

    private final MinigamePlugin plugin;
    private final ConfigManager configManager;
    private final MinigameRegistry registry;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final SumoConfig sumoConfig;
    private SumoListener listener;

    public SumoMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.arenaManager = plugin.getArenaManager();
        this.matchManager = plugin.getMatchManager();
        this.sumoConfig = new SumoConfig(configManager, plugin);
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
        // This is not used for sumo since we have per-arena-type queues
        return REQUIRED_PLAYERS;
    }

    @Override
    public String getArenaType(Arena arena) {
        int spawnCount = arena.getSpawnLocations().size();
        if (spawnCount == 2) return "type1";  // 1v1
        if (spawnCount == 4) return "type2";   // 4 FFA
        return null;
    }

    @Override
    public List<String> getArenaTypes() {
        return List.of("type1", "type2");
    }

    @Override
    public int getRequiredPlayers(String arenaType) {
        return SumoConfig.getRequiredPlayers(arenaType);
    }

    @Override
    public int getMaxPlayers(String arenaType) {
        return SumoConfig.getMaxPlayers(arenaType);
    }

    @Override
    public boolean needsWaitingPeriod(String arenaType) {
        return SumoConfig.needsWaitingPeriod(arenaType);
    }

    @Override
    public BaseMatch createMatch(Arena arena, List<Player> players) {
        return new SumoMatch(arena, players, plugin, this);
    }

    @Override
    public void loadArenas() {
        List<Arena> arenas = sumoConfig.loadArenas();
        
        for (Arena arena : arenas) {
            arenaManager.registerArena(arena);
        }
        
        plugin.getLogger().info("Loaded " + arenas.size() + " Sumo arena(s)");
    }

    @Override
    public String getConfigFile() {
        return CONFIG_DIR;
    }

    @Override
    public void onEnable() {
        // Register sumo-specific listeners
        listener = new SumoListener(plugin.getMatchManager(), plugin, plugin.getExitHandler());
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

    /**
     * Called when an arena becomes available after a match ends and world is reset
     * Notifies QueueManager to check if a new match can be started
     */
    public void onArenaAvailable(String arenaName) {
        plugin.getQueueManager().onArenaAvailable(NAME, arenaName);
    }
}
