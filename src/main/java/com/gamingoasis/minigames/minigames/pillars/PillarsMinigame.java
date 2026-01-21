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
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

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

    // Per-arena queues
    private final Map<String, Queue<UUID>> arenaQueues;
    private final Map<UUID, String> playerQueueMap;
    
    // Waiting period tracking
    private final Map<String, BukkitTask> waitingTimers;
    private final Set<String> arenasInWaitingPeriod;
    private final Map<String, Integer> waitingRemainingTime;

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
        this.waitingTimers = new HashMap<>();
        this.arenasInWaitingPeriod = new HashSet<>();
        this.waitingRemainingTime = new HashMap<>();
        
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
        listener = new PillarsListener(matchManager, plugin);
        plugin.getServer().getPluginManager().registerEvents(listener, plugin);
    }

    @Override
    public void onDisable() {
        // Cancel all waiting periods
        for (String arenaName : new ArrayList<>(arenasInWaitingPeriod)) {
            cancelWaitingPeriod(arenaName);
        }
        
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

        // If waiting period is active, notify player and show remaining time
        if (arenasInWaitingPeriod.contains(arenaName)) {
            BukkitTask timer = waitingTimers.get(arenaName);
            if (timer != null && !timer.isCancelled()) {
                int queueSize = queue.size();
                int maxPlayers = PillarsConfig.getMaxPlayers(arenaName);
                Integer remaining = waitingRemainingTime.get(arenaName);
                
                player.sendMessage("§6You joined the queue! Waiting for match to start...");
                player.sendMessage("§7Players in queue: " + queueSize + "/" + maxPlayers);
                
                if (remaining != null && remaining > 0) {
                    player.sendMessage("§7Match starting in " + remaining + " seconds...");
                } else {
                    player.sendMessage("§7Match will start soon - waiting for additional players to join.");
                }
            }
        }

        // Check if we can start a match (only if not in waiting period)
        if (!arenasInWaitingPeriod.contains(arenaName)) {
            checkAndStartMatch(arenaName);
        }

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
                
                // If waiting period is active and we drop below minimum, cancel it
                if (arenasInWaitingPeriod.contains(arenaName)) {
                    int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
                    if (queue.size() < requiredPlayers) {
                        cancelWaitingPeriod(arenaName);
                    }
                }
                
                return true;
            }
        }

        return false;
    }
    
    /**
     * Cancels a waiting period for an arena
     */
    private void cancelWaitingPeriod(String arenaName) {
        BukkitTask timer = waitingTimers.remove(arenaName);
        if (timer != null && !timer.isCancelled()) {
            timer.cancel();
        }
        arenasInWaitingPeriod.remove(arenaName);
        waitingRemainingTime.remove(arenaName);
        
        // Notify players in queue that waiting was cancelled
        Queue<UUID> queue = arenaQueues.get(arenaName);
        if (queue != null) {
            for (UUID playerId : new ArrayList<>(queue)) {
                Player player = org.bukkit.Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    player.sendMessage("§cWaiting period cancelled - not enough players in queue.");
                }
            }
        }
    }
    
    /**
     * Checks if an arena is in a waiting period
     */
    public boolean isInWaitingPeriod(String arenaName) {
        return arenasInWaitingPeriod.contains(arenaName);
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

        // Get arena and check if it's available
        Arena arena = arenaManager.getArena(NAME, arenaName);
        if (arena == null) {
            return;
        }

        // Only process queue if arena is available (not in use and not in waiting period)
        if (arena.isInUse() || arenasInWaitingPeriod.contains(arenaName)) {
            return;
        }

        int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
        if (requiredPlayers == 0) {
            return;
        }

        // Check if we have minimum players
        if (queue.size() < requiredPlayers) {
            return;
        }

        // Handle arena2 (1v1) - start immediately
        if ("arena2".equals(arenaName)) {
            startMatchImmediately(arenaName, queue);
            return;
        }

        // Handle arena1 and arena3 - start waiting period if not already started
        if (PillarsConfig.needsWaitingPeriod(arenaName) && !arenasInWaitingPeriod.contains(arenaName)) {
            startWaitingPeriod(arenaName);
        }
    }
    
    /**
     * Starts a match immediately with players from queue
     */
    private void startMatchImmediately(String arenaName, Queue<UUID> queue) {
        int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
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
                } else {
                    playerQueueMap.remove(playerId);
                }
            }
        }
    }
    
    /**
     * Starts a 30-second waiting period for an arena
     */
    private void startWaitingPeriod(String arenaName) {
        // Check if already in waiting period
        if (arenasInWaitingPeriod.contains(arenaName)) {
            return;
        }

        // Check if arena is available
        Arena arena = arenaManager.getArena(NAME, arenaName);
        if (arena == null || arena.isInUse()) {
            return;
        }

        Queue<UUID> queue = arenaQueues.get(arenaName);
        int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
        
        // Verify we still have minimum players
        if (queue == null || queue.size() < requiredPlayers) {
            return;
        }

        // Mark arena as in waiting period
        arenasInWaitingPeriod.add(arenaName);

        // Notify players in queue about waiting period
        for (UUID playerId : new ArrayList<>(queue)) {
            Player player = org.bukkit.Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline()) {
                player.sendMessage("§6Waiting 30 seconds for additional players to join...");
            }
        }

        // Initialize remaining time tracking
        waitingRemainingTime.put(arenaName, WAITING_PERIOD_SECONDS);
        
        // Start countdown timer
        int countdownSeconds = WAITING_PERIOD_SECONDS;
        BukkitTask timer = org.bukkit.Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int remaining = countdownSeconds;

            @Override
            public void run() {
                // Verify we're still in waiting period
                if (!arenasInWaitingPeriod.contains(arenaName)) {
                    return; // Already cancelled
                }

                Queue<UUID> currentQueue = arenaQueues.get(arenaName);
                
                // Check if we still have minimum players
                if (currentQueue == null || currentQueue.size() < requiredPlayers) {
                    cancelWaitingPeriod(arenaName);
                    return;
                }

                // Check if arena is still available
                Arena currentArena = arenaManager.getArena(NAME, arenaName);
                if (currentArena == null || currentArena.isInUse()) {
                    cancelWaitingPeriod(arenaName);
                    return;
                }

                // Update remaining time tracking
                waitingRemainingTime.put(arenaName, remaining);

                if (remaining > 0) {
                    // Show countdown every 5 seconds or last 5 seconds
                    if (remaining <= 5 || remaining % 5 == 0) {
                        int currentQueueSize = currentQueue.size();
                        int maxPlayers = PillarsConfig.getMaxPlayers(arenaName);
                        for (UUID playerId : new ArrayList<>(currentQueue)) {
                            Player player = org.bukkit.Bukkit.getPlayer(playerId);
                            if (player != null && player.isOnline()) {
                                player.sendMessage("§6Match starting in " + remaining + " seconds...");
                                player.sendMessage("§7Players: " + currentQueueSize + "/" + maxPlayers);
                            }
                        }
                    }
                    remaining--;
                } else {
                    // Waiting period complete - start match
                    waitingTimers.remove(arenaName);
                    arenasInWaitingPeriod.remove(arenaName);
                    waitingRemainingTime.remove(arenaName);
                    
                    // Take all players from queue (up to max)
                    startMatchAfterWaiting(arenaName);
                }
            }
        }, 0L, 20L); // Run every second

        waitingTimers.put(arenaName, timer);
    }
    
    /**
     * Starts a match after waiting period completes, taking all players from queue up to max
     */
    private void startMatchAfterWaiting(String arenaName) {
        Queue<UUID> queue = arenaQueues.get(arenaName);
        if (queue == null) {
            return;
        }

        int maxPlayers = PillarsConfig.getMaxPlayers(arenaName);
        int requiredPlayers = PillarsConfig.getRequiredPlayers(arenaName);
        
        // Verify we still have minimum players
        if (queue.size() < requiredPlayers) {
            return;
        }

        // Check arena is still available
        Arena arena = arenaManager.getArena(NAME, arenaName);
        if (arena == null || arena.isInUse()) {
            return;
        }

        // Take all players from queue (up to max capacity)
        int playersToTake = Math.min(queue.size(), maxPlayers);
        List<Player> players = new ArrayList<>();
        List<UUID> polledPlayerIds = new ArrayList<>();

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
                } else {
                    playerQueueMap.remove(playerId);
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
     * Called when an arena becomes available after a match ends and world is reset
     * Triggers queue check to start a new match if enough players are waiting
     */
    public void onArenaAvailable(String arenaName) {
        // Cancel any active waiting period (shouldn't happen, but safety check)
        if (arenasInWaitingPeriod.contains(arenaName)) {
            cancelWaitingPeriod(arenaName);
        }

        // Check if we can start a new match
        checkAndStartMatch(arenaName);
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
