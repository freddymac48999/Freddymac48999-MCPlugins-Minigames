package com.gamingoasis.minigames.minigames.pillars;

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

public class PillarsMinigame implements Minigame {
    private static final String NAME = "pillars";
    private static final String DISPLAY_NAME = "Pillars of Fortune";
    private static final String CONFIG_FILE = "arenas/pillars.yml";
    private static final int WAITING_PERIOD_SECONDS = 30;

    private final MinigamePlugin plugin;
    private final ConfigManager configManager;
    private final MinigameRegistry registry;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final PillarsConfig pillarsConfig;
    private final ItemPoolManager itemPoolManager;
    private PillarsListener listener;

    public PillarsMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.arenaManager = plugin.getArenaManager();
        this.matchManager = plugin.getMatchManager();
        this.pillarsConfig = new PillarsConfig(configManager, plugin);
        
        // Load item pool
        String itemPoolFile = plugin.getConfig().getString("pillars.item_pool_file", "itempools/pillars.yml");
        this.itemPoolManager = new ItemPoolManager(plugin, configManager, itemPoolFile);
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
        // This is not used for pillars since we have per-arena-type queues
        return 0;
    }

    @Override
    public String getArenaType(Arena arena) {
        int spawnCount = arena.getSpawnLocations().size();
        if (spawnCount == 2) return "type1";
        if (spawnCount == 4) return "type2";
        if (spawnCount == 8) return "type3";
        if (spawnCount == 16) return "type4";
        return null;
    }

    @Override
    public List<String> getArenaTypes() {
        return List.of("type1", "type2", "type3", "type4");
    }

    @Override
    public int getRequiredPlayers(String arenaType) {
        return PillarsConfig.getRequiredPlayers(arenaType);
    }

    @Override
    public int getMaxPlayers(String arenaType) {
        return PillarsConfig.getMaxPlayers(arenaType);
    }

    @Override
    public boolean needsWaitingPeriod(String arenaType) {
        return PillarsConfig.needsWaitingPeriod(arenaType);
    }

    @Override
    public BaseMatch createMatch(Arena arena, List<Player> players) {
        return new PillarsMatch(arena, players, plugin, itemPoolManager, this);
    }

    @Override
    public void loadArenas() {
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
        listener = new PillarsListener(matchManager, plugin, plugin.getExitHandler());
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void onDisable() {
        listener = null;
    }

    @Override
    public List<Command> getCommands() {
        return List.of();
    }

    /**
     * Called when an arena becomes available after a match ends and world is reset
     * Notifies QueueManager to check if a new match can be started
     */
    public void onArenaAvailable(String arenaName) {
        plugin.getQueueManager().onArenaAvailable(NAME, arenaName);
    }

    /**
     * Reloads item pool
     */
    public void reloadItemPool() {
        itemPoolManager.reload();
    }

    public ItemPoolManager getItemPoolManager() {
        return itemPoolManager;
    }
}
