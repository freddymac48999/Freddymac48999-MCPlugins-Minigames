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

import java.util.*;

public class PillarsMinigame implements Minigame {
    private static final String NAME = "pillars";
    private static final String DISPLAY_NAME = "Pillars of Fortune";
    private static final String CONFIG_FILE = "arenas/pillars.yml";

    private final MinigamePlugin plugin;
    private final ConfigManager configManager;
    private final MinigameRegistry registry;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final PillarsConfig pillarsConfig;
    private final ItemPoolManager itemPoolManager;
    private PillarsListener listener;

    // Per-arena queues
    private final Map<String, Queue<UUID>> arenaQueues;
    private final Map<UUID, String> playerQueueMap;

    public PillarsMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.arenaManager = plugin.getArenaManager();
        this.matchManager = plugin.getMatchManager();
        this.pillarsConfig = new PillarsConfig(configManager);
        
        // Load item pool
        String itemPoolFile = plugin.getConfig().getString("pillars.item_pool_file", "itempools/pillars.yml");
        this.itemPoolManager = new ItemPoolManager(plugin, configManager, itemPoolFile);
        
        this.arenaQueues = new HashMap<>();
        this.playerQueueMap = new HashMap<>();
        
        // Initialize queues for each arena
        arenaQueues.put("arena1", new LinkedList<>());
        arenaQueues.put("arena2", new LinkedList<>());
        arenaQueues.put("arena3", new LinkedList<>());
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
        // This is not used for pillars since we have per-arena queues
        return 0;
    }

    @Override
    public BaseMatch createMatch(Arena arena, List<Player> players) {
        return new PillarsMatch(arena, players, plugin, itemPoolManager);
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
        listener = new PillarsListener(matchManager, plugin);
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
     * Joins a player to a specific arena queue
     */
    public boolean joinArenaQueue(Player player, String arenaName) {
        if (!arenaQueues.containsKey(arenaName)) {
            return false;
        }

        UUID playerId = player.getUniqueId();

        // Check if already in a queue
        if (playerQueueMap.containsKey(playerId)) {
            return false;
        }

        // Check if already in a match
        if (matchManager.isInMatch(player)) {
            return false;
        }

        // Add to queue
        Queue<UUID> queue = arenaQueues.get(arenaName);
        queue.offer(playerId);
        playerQueueMap.put(playerId, arenaName);

        // Check if we can start a match
        checkAndStartMatch(arenaName);

        return true;
    }

    /**
     * Removes a player from their queue
     */
    public boolean leaveQueue(Player player) {
        UUID playerId = player.getUniqueId();
        String arenaName = playerQueueMap.remove(playerId);

        if (arenaName != null) {
            Queue<UUID> queue = arenaQueues.get(arenaName);
            if (queue != null) {
                queue.remove(playerId);
                return true;
            }
        }

        return false;
    }

    /**
     * Checks if a player is in a queue
     */
    public boolean isInQueue(Player player) {
        return playerQueueMap.containsKey(player.getUniqueId());
    }

    /**
     * Gets the queue size for an arena
     */
    public int getQueueSize(String arenaName) {
        Queue<UUID> queue = arenaQueues.get(arenaName);
        return queue != null ? queue.size() : 0;
    }

    /**
     * Gets which arena a player is queued for
     */
    public String getPlayerQueue(Player player) {
        return playerQueueMap.get(player.getUniqueId());
    }

    /**
     * Checks if a match can be started and starts it if so
     */
    private void checkAndStartMatch(String arenaName) {
        Queue<UUID> queue = arenaQueues.get(arenaName);
        if (queue == null) {
            return;
        }

        int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
        if (requiredPlayers == 0) {
            return;
        }

        while (queue.size() >= requiredPlayers) {
            List<Player> players = new ArrayList<>();
            List<UUID> polledPlayerIds = new ArrayList<>();

            // Get required number of players
            for (int i = 0; i < requiredPlayers; i++) {
                UUID playerId = queue.poll();
                if (playerId != null) {
                    polledPlayerIds.add(playerId);
                    Player player = org.bukkit.Bukkit.getPlayer(playerId);
                    if (player != null && player.isOnline()) {
                        players.add(player);
                    }
                }
            }

            // Only start if we have enough online players
            if (players.size() == requiredPlayers) {
                // Remove from queue map
                for (UUID playerId : polledPlayerIds) {
                    playerQueueMap.remove(playerId);
                }

                // Start match
                startArenaMatch(arenaName, players);
            } else {
                // Requeue online players
                for (UUID playerId : polledPlayerIds) {
                    Player player = org.bukkit.Bukkit.getPlayer(playerId);
                    if (player != null && player.isOnline()) {
                        queue.offer(playerId);
                        // Keep in playerQueueMap
                    } else {
                        playerQueueMap.remove(playerId);
                    }
                }
            }
        }
    }

    /**
     * Starts a match for a specific arena
     */
    private void startArenaMatch(String arenaName, List<Player> players) {
        // Get the specific arena
        Arena arena = arenaManager.getArena(NAME, arenaName);
        if (arena == null) {
            plugin.getLogger().warning("Arena " + arenaName + " not found!");
            return;
        }

        // Check if arena is available
        if (arena.isInUse()) {
            plugin.getLogger().warning("Arena " + arenaName + " is already in use!");
            return;
        }

        // Assign arena
        arenaManager.assignArena(arena);

        // Create and start match
        BaseMatch match = createMatch(arena, players);
        matchManager.registerMatch(match);
        match.start();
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
