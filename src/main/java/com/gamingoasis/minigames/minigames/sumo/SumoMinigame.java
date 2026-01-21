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

import java.util.*;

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

    // Per-arena queues
    private final Map<String, Queue<UUID>> arenaQueues;
    private final Map<UUID, String> playerQueueMap;

    public SumoMinigame(MinigamePlugin plugin, ConfigManager configManager, MinigameRegistry registry) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.registry = registry;
        this.arenaManager = plugin.getArenaManager();
        this.matchManager = plugin.getMatchManager();
        this.sumoConfig = new SumoConfig(configManager, plugin);
        
        this.arenaQueues = new HashMap<>();
        this.playerQueueMap = new HashMap<>();
        
        // Initialize queues for each arena type
        arenaQueues.put("type1", new LinkedList<>());  // 1v1
        arenaQueues.put("type2", new LinkedList<>());  // 4 FFA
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
        // This is not used for sumo since we have per-arena queues
        return REQUIRED_PLAYERS;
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
        listener = new SumoListener(plugin.getMatchManager(), registry, plugin);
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
     * Joins a player to a specific arena queue
     */
    public boolean joinArenaQueue(Player player, String arenaType) {
        if (!arenaQueues.containsKey(arenaType)) {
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
        Queue<UUID> queue = arenaQueues.get(arenaType);
        queue.offer(playerId);
        playerQueueMap.put(playerId, arenaType);

        // Check if we can start a match
        checkAndStartMatch(arenaType);

        return true;
    }

    /**
     * Removes a player from their queue
     */
    public boolean leaveQueue(Player player) {
        UUID playerId = player.getUniqueId();
        String arenaType = playerQueueMap.remove(playerId);

        if (arenaType != null) {
            Queue<UUID> queue = arenaQueues.get(arenaType);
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
     * Gets the queue size for an arena type
     */
    public int getQueueSize(String arenaType) {
        Queue<UUID> queue = arenaQueues.get(arenaType);
        return queue != null ? queue.size() : 0;
    }

    /**
     * Gets which arena type a player is queued for
     */
    public String getPlayerQueue(Player player) {
        return playerQueueMap.get(player.getUniqueId());
    }

    /**
     * Determines the arena type from spawn count
     */
    private String getArenaTypeFromSpawns(int spawnCount) {
        if (spawnCount == 2) return "type1";  // 1v1
        if (spawnCount == 4) return "type2";   // 4 FFA
        return null;
    }

    /**
     * Gets all arenas of a specific type
     */
    private List<Arena> getArenasOfType(String arenaType) {
        List<Arena> allArenas = arenaManager.getArenas(NAME);
        List<Arena> matchingArenas = new ArrayList<>();
        
        int expectedSpawns = 0;
        if ("type1".equals(arenaType)) expectedSpawns = 2;
        else if ("type2".equals(arenaType)) expectedSpawns = 4;
        else return matchingArenas;
        
        for (Arena arena : allArenas) {
            if (arena.getSpawnLocations().size() == expectedSpawns) {
                matchingArenas.add(arena);
            }
        }
        
        return matchingArenas;
    }

    /**
     * Finds the first available arena of the specified type
     */
    private Arena findAvailableArenaOfType(String arenaType) {
        List<Arena> arenas = getArenasOfType(arenaType);
        for (Arena arena : arenas) {
            if (!arena.isInUse()) {
                return arena;
            }
        }
        return null;
    }

    /**
     * Checks if a match can be started and starts it if so
     */
    private void checkAndStartMatch(String arenaType) {
        Queue<UUID> queue = arenaQueues.get(arenaType);
        if (queue == null) {
            return;
        }

        int requiredPlayers = SumoConfig.getRequiredPlayers(arenaType);
        if (requiredPlayers == 0) {
            return;
        }

        // Check if we have minimum players
        if (queue.size() < requiredPlayers) {
            return;
        }

        // Find first available arena of this type
        Arena arena = findAvailableArenaOfType(arenaType);
        
        if (arena == null) {
            // All arenas of this type are full - notify players
            notifyAllArenasFull(arenaType, queue);
            return;
        }

        // Start match immediately
        startMatchImmediately(arenaType, queue, arena);
    }

    /**
     * Notifies players that all arenas of a type are full
     */
    private void notifyAllArenasFull(String arenaType, Queue<UUID> queue) {
        List<Arena> arenas = getArenasOfType(arenaType);
        int totalArenas = arenas.size();
        
        for (UUID playerId : new ArrayList<>(queue)) {
            Player player = org.bukkit.Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline()) {
                if (totalArenas == 0) {
                    player.sendMessage("§cNo arenas of this type are configured!");
                } else if (totalArenas == 1) {
                    player.sendMessage("§cThe arena is currently full. An arena will be available shortly.");
                } else {
                    player.sendMessage("§cAll " + totalArenas + " arenas of this type are currently full.");
                    player.sendMessage("§7You will automatically join the first available arena.");
                }
            }
        }
    }
    
    /**
     * Starts a match immediately with players from queue
     */
    private void startMatchImmediately(String arenaType, Queue<UUID> queue, Arena arena) {
        int requiredPlayers = SumoConfig.getRequiredPlayers(arenaType);
        int maxPlayers = SumoConfig.getMaxPlayers(arenaType);
        int playersToTake = Math.min(queue.size(), maxPlayers);
        
        List<Player> players = new ArrayList<>();
        List<UUID> polledPlayerIds = new ArrayList<>();

        // Get players from queue (up to max capacity)
        for (int i = 0; i < playersToTake; i++) {
            UUID playerId = queue.poll();
            if (playerId != null) {
                polledPlayerIds.add(playerId);
                Player player = org.bukkit.Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    players.add(player);
                }
            }
        }

        // Only start if we have at least minimum players
        if (players.size() >= requiredPlayers) {
            // Remove all polled players from queue map (including offline players)
            // Offline players were already removed from queue by poll(), and will not be re-queued
            // They must manually rejoin the queue when they come back online
            for (UUID playerId : polledPlayerIds) {
                playerQueueMap.remove(playerId);
            }

            // Start match with the specific arena (only online players)
            startArenaMatch(arena, players);
        } else {
            // Requeue online players - restore both queue and queue map
            // Offline players are removed from queue map and not re-queued (leaving = leaving queue)
            for (UUID playerId : polledPlayerIds) {
                Player player = org.bukkit.Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    queue.offer(playerId);
                    // Restore playerQueueMap entry so queue state tracking works correctly
                    playerQueueMap.put(playerId, arenaType);
                } else {
                    // Offline players are removed from queue map - they must rejoin manually
                    playerQueueMap.remove(playerId);
                }
            }
        }
    }

    /**
     * Starts a match for a specific arena
     */
    private void startArenaMatch(Arena arena, List<Player> players) {
        if (arena == null) {
            plugin.getLogger().warning("Cannot start match: arena is null!");
            return;
        }

        // Check if arena is available
        if (arena.isInUse()) {
            plugin.getLogger().warning("Arena " + arena.getName() + " is already in use!");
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
     * Called when an arena becomes available after a match ends and world is reset
     * Triggers queue check to start a new match if enough players are waiting
     */
    public void onArenaAvailable(String arenaName) {
        // Determine arena type from the arena
        Arena arena = arenaManager.getArena(NAME, arenaName);
        if (arena == null) {
            return;
        }
        
        String arenaType = getArenaTypeFromSpawns(arena.getSpawnLocations().size());
        if (arenaType == null) {
            return;
        }

        // Check if we can start a new match for this arena type
        checkAndStartMatch(arenaType);
    }
}
