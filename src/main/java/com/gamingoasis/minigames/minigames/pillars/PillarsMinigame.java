package com.gamingoasis.minigames.minigames.pillars;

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

public class PillarsMinigame implements Minigame {
    private static final String NAME = "pillars";
    private static final String DISPLAY_NAME = "Pillars of Fortune";
    private static final String CONFIG_FILE = "arenas/pillars.yml";
    private static final int DEFAULT_REQUIRED_PLAYERS = 2;

    private final MinigamePlugin plugin;
    private final ConfigManager configManager;
    private final MinigameRegistry registry;
    private final WorldManager worldManager;
    private final PillarsConfig pillarsConfig;
    private final ItemPoolManager itemPoolManager;
    private PillarsListener listener;

    public PillarsMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.worldManager = new WorldManager(plugin);
        this.pillarsConfig = new PillarsConfig(configManager, worldManager);
        
        // Load item pool manager
        String itemPoolFile = plugin.getConfig().getString("pillars.item_pool_file", "itempools/pillars.yml");
        this.itemPoolManager = new ItemPoolManager(plugin, itemPoolFile);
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
        // Default value, actual required players are per-arena
        return DEFAULT_REQUIRED_PLAYERS;
    }

    /**
     * Gets the required players for a specific arena
     */
    public int getRequiredPlayersForArena(String arenaName) {
        Arena arena = plugin.getArenaManager().getArena(arenaName);
        if (arena != null && arena.getMinigameType().equals(NAME)) {
            Integer requiredPlayers = (Integer) arena.getCustomData().get("required_players");
            if (requiredPlayers != null) {
                return requiredPlayers;
            }
        }
        return DEFAULT_REQUIRED_PLAYERS;
    }

    @Override
    public BaseMatch createMatch(Arena arena, List<Player> players) {
        return new PillarsMatch(arena, players, plugin, itemPoolManager, worldManager);
    }

    /**
     * Gets the WorldManager instance
     */
    public WorldManager getWorldManager() {
        return worldManager;
    }

    @Override
    public void loadArenas() {
        ArenaManager arenaManager = plugin.getArenaManager();
        List<Arena> arenas = pillarsConfig.loadArenas();
        
        for (Arena arena : arenas) {
            arenaManager.registerArena(arena);
        }
        
        plugin.getLogger().info("Loaded " + arenas.size() + " Pillars arena(s)");
    }

    @Override
    public String getConfigFile() {
        return CONFIG_FILE;
    }

    @Override
    public void onEnable() {
        // Register pillars-specific listeners
        listener = new PillarsListener(plugin.getMatchManager(), plugin);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void onDisable() {
        // Listener will be automatically unregistered when plugin disables
        listener = null;
    }

    @Override
    public List<Command> getCommands() {
        return List.of(); // Commands handled by MinigameCommand
    }

    /**
     * Reloads the item pool
     */
    public void reloadItemPool() {
        itemPoolManager.reload();
    }

    /**
     * Gets the item pool manager
     */
    public ItemPoolManager getItemPoolManager() {
        return itemPoolManager;
    }
}
