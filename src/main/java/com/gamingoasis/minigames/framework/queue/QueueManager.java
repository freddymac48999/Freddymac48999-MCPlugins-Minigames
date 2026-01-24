package com.gamingoasis.minigames.framework.queue;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.*;

public class QueueManager {
    private static final int WAITING_PERIOD_SECONDS = 30;
    
    private final MinigameRegistry registry;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;
    private final Plugin plugin;
    private final Map<String, Queue<UUID>> queues; // Key format: "minigameType:arenaType"
    private final Map<UUID, String> playerQueues; // Maps player UUID to "minigameType:arenaType"
    
    // Waiting period tracking
    private final Map<String, BukkitTask> waitingTimers; // Key format: "minigameType:arenaType"
    private final Set<String> queuesInWaitingPeriod; // Key format: "minigameType:arenaType"
    private final Map<String, Integer> waitingRemainingTime; // Key format: "minigameType:arenaType"

    public QueueManager(MinigameRegistry registry, ArenaManager arenaManager, MatchManager matchManager, Plugin plugin) {
        this.registry = registry;
        this.arenaManager = arenaManager;
        this.matchManager = matchManager;
        this.plugin = plugin;
        this.queues = new HashMap<>();
        this.playerQueues = new HashMap<>();
        this.waitingTimers = new HashMap<>();
        this.queuesInWaitingPeriod = new HashSet<>();
        this.waitingRemainingTime = new HashMap<>();
    }

    /**
     * Adds a player to a minigame queue (legacy method for backward compatibility)
     * @deprecated Use joinQueue(Player, String, String) instead
     */
    @Deprecated
    public boolean joinQueue(Player player, String minigameType) {
        // For backward compatibility, try to use first arena type if available
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return false;
        }
        
        List<String> arenaTypes = minigame.getArenaTypes();
        if (arenaTypes.isEmpty()) {
            return false;
        }
        
        // Use first arena type as default
        return joinQueue(player, minigameType, arenaTypes.get(0));
    }

    /**
     * Adds a player to a minigame queue for a specific arena type
     * @param player The player to add to the queue
     * @param minigameType The minigame type (e.g., "sumo", "pillars")
     * @param arenaType The arena type (e.g., "type1", "type2")
     * @return true if successfully added to queue, false otherwise
     */
    public boolean joinQueue(Player player, String minigameType, String arenaType) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return false;
        }

        // Validate arena type
        if (!minigame.getArenaTypes().contains(arenaType)) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        
        // Check if player is already in a queue
        if (playerQueues.containsKey(playerId)) {
            return false;
        }

        // Check if player is already in a match
        // (This check should be done by the caller using MatchManager)

        String queueKey = minigameType + ":" + arenaType;
        queues.computeIfAbsent(queueKey, k -> new LinkedList<>()).offer(playerId);
        playerQueues.put(playerId, queueKey);

        // If waiting period is active, notify joining player and show remaining time
        if (queuesInWaitingPeriod.contains(queueKey)) {
            Integer remaining = waitingRemainingTime.get(queueKey);

            player.sendMessage("§6You joined the queue! Waiting for match to start...");

            if (remaining != null && remaining > 0) {
                player.sendMessage("§7Match starting in " + remaining + " seconds...");
            } else {
                player.sendMessage("§7Match will start soon - waiting for additional players to join.");
            }
        }

        // Notify other players in queue of updated size (joiner already got join messages)
        notifyQueueSize(queueKey, playerId);

        // Check if we have enough players to start
        checkAndStartMatch(minigameType, arenaType);

        return true;
    }

    /**
     * Removes a player from any queue they're in
     */
    public boolean leaveQueue(Player player) {
        UUID playerId = player.getUniqueId();
        String queueKey = playerQueues.remove(playerId);
        
        if (queueKey != null) {
            Queue<UUID> queue = queues.get(queueKey);
            if (queue != null) {
                queue.remove(playerId);
                notifyQueueSize(queueKey);
                return true;
            }
        }
        return false;
    }

    /**
     * Checks if a player is in a queue
     */
    public boolean isInQueue(Player player) {
        return playerQueues.containsKey(player.getUniqueId());
    }

    /**
     * Gets the queue size for a minigame type (legacy method for backward compatibility)
     * @deprecated Use getQueueSize(String, String) instead
     */
    @Deprecated
    public int getQueueSize(String minigameType) {
        // Sum up all arena type queues for this minigame
        int total = 0;
        for (String queueKey : queues.keySet()) {
            if (queueKey.startsWith(minigameType + ":")) {
                Queue<UUID> queue = queues.get(queueKey);
                if (queue != null) {
                    total += queue.size();
                }
            }
        }
        return total;
    }

    /**
     * Gets the queue size for a specific minigame and arena type
     * @param minigameType The minigame type (e.g., "sumo", "pillars")
     * @param arenaType The arena type (e.g., "type1", "type2")
     * @return The number of players in the queue
     */
    public int getQueueSize(String minigameType, String arenaType) {
        String queueKey = minigameType + ":" + arenaType;
        Queue<UUID> queue = queues.get(queueKey);
        return queue != null ? queue.size() : 0;
    }

    /**
     * Gets which queue a player is in
     * @param player The player to check
     * @return The queue key (minigameType:arenaType) or null if not in queue
     */
    public String getPlayerQueue(Player player) {
        return playerQueues.get(player.getUniqueId());
    }

    /**
     * Sends the current queue size to all players in the queue.
     * @param excludePlayerId If non-null, do not send to this player (e.g. they just joined/left and already know)
     */
    private void notifyQueueSize(String queueKey, UUID excludePlayerId) {
        Queue<UUID> queue = queues.get(queueKey);
        if (queue == null || queue.isEmpty()) {
            return;
        }
        int idx = queueKey.indexOf(':');
        if (idx <= 0 || idx >= queueKey.length() - 1) {
            return;
        }
        String minigameType = queueKey.substring(0, idx);
        String arenaType = queueKey.substring(idx + 1);
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return;
        }
        int queueSize = queue.size();
        int maxPlayers = minigame.getMaxPlayers(arenaType);
        int requiredPlayers = minigame.getRequiredPlayers(arenaType);
        String msg = "§7Players in queue: " + queueSize + "/" + maxPlayers + " (starts with " + requiredPlayers + " players)";
        for (UUID playerId : new ArrayList<>(queue)) {
            if (excludePlayerId != null && playerId.equals(excludePlayerId)) {
                continue;
            }
            Player p = Bukkit.getPlayer(playerId);
            if (p != null && p.isOnline()) {
                p.sendMessage(msg);
            }
        }
    }

    private void notifyQueueSize(String queueKey) {
        notifyQueueSize(queueKey, null);
    }

    /**
     * Checks if a match can be started and starts it if so
     * @param minigameType The minigame type
     * @param arenaType The arena type
     */
    private void checkAndStartMatch(String minigameType, String arenaType) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return;
        }

        String queueKey = minigameType + ":" + arenaType;
        Queue<UUID> queue = queues.get(queueKey);
        if (queue == null) {
            return;
        }

        int requiredPlayers = minigame.getRequiredPlayers(arenaType);
        if (requiredPlayers == 0) {
            return;
        }

        // Check if we have minimum players
        if (queue.size() < requiredPlayers) {
            return;
        }

        // Find first available arena of this type
        Arena arena = arenaManager.getAvailableArenaOfType(minigameType, arenaType, minigame);
        
        if (arena == null) {
            // All arenas of this type are full - notify players
            notifyAllArenasFull(minigameType, arenaType, queue);
            return;
        }

        // Handle waiting period for minigames that need it (like Pillars)
        if (minigame.needsWaitingPeriod(arenaType)) {
            // Check if already in waiting period
            if (queuesInWaitingPeriod.contains(queueKey)) {
                // Max players reached during countdown? Cancel countdown and start immediately
                int maxPlayers = minigame.getMaxPlayers(arenaType);
                if (queue.size() >= maxPlayers) {
                    Arena availableArena = arenaManager.getAvailableArenaOfType(minigameType, arenaType, minigame);
                    if (availableArena != null) {
                        cancelWaitingPeriod(queueKey, false);
                        startMatchAfterWaiting(minigameType, arenaType, queue, availableArena, minigame);
                    }
                }
                return;
            }
            
            // Start waiting period
            startWaitingPeriod(minigameType, arenaType, queue, arena, minigame);
            return;
        }

        // Start match immediately
        startMatchImmediately(minigameType, arenaType, queue, arena, minigame);
    }

    /**
     * Starts a match immediately with players from queue
     */
    private void startMatchImmediately(String minigameType, String arenaType, Queue<UUID> queue, Arena arena, Minigame minigame) {
        int requiredPlayers = minigame.getRequiredPlayers(arenaType);
        int maxPlayers = minigame.getMaxPlayers(arenaType);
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
            // Remove all polled players from queue map
            for (UUID playerId : polledPlayerIds) {
                playerQueues.remove(playerId);
            }

            // Assign arena
            arenaManager.assignArena(arena);

            // Create and start match
            BaseMatch match = minigame.createMatch(arena, players);
            matchManager.registerMatch(match);
            match.start();
        } else {
            // Requeue online players
            String queueKey = minigameType + ":" + arenaType;
            for (UUID playerId : polledPlayerIds) {
                Player player = org.bukkit.Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    queue.offer(playerId);
                    playerQueues.put(playerId, queueKey);
                } else {
                    playerQueues.remove(playerId);
                }
            }
        }
    }

    /**
     * Notifies players that all arenas of a type are full
     */
    private void notifyAllArenasFull(String minigameType, String arenaType, Queue<UUID> queue) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return;
        }
        
        List<Arena> arenas = arenaManager.getArenasOfType(minigameType, arenaType, minigame);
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
     * Called when an arena becomes available after a match ends
     * Triggers queue check to start a new match if enough players are waiting
     * @param minigameType The minigame type
     * @param arenaName The arena name that became available
     */
    public void onArenaAvailable(String minigameType, String arenaName) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return;
        }

        Arena arena = arenaManager.getArena(minigameType, arenaName);
        if (arena == null) {
            return;
        }

        String arenaType = minigame.getArenaType(arena);
        if (arenaType == null) {
            return;
        }

        // Check if we can start a new match for this arena type
        checkAndStartMatch(minigameType, arenaType);
    }

    /**
     * Starts a waiting period for an arena type that requires it
     */
    private void startWaitingPeriod(String minigameType, String arenaType, Queue<UUID> queue, Arena arena, Minigame minigame) {
        String queueKey = minigameType + ":" + arenaType;
        
        // Mark queue as in waiting period
        queuesInWaitingPeriod.add(queueKey);
        
        // Notify players in queue about waiting period
        int queueSize = queue.size();
        int maxPlayers = minigame.getMaxPlayers(arenaType);
        int requiredPlayers = minigame.getRequiredPlayers(arenaType);
        for (UUID playerId : new ArrayList<>(queue)) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null && player.isOnline()) {
                player.sendMessage("§6Waiting 30 seconds for additional players to join...");
                player.sendMessage("§7Players in queue: " + queueSize + "/" + maxPlayers + " (starts with " + requiredPlayers + " players)");
            }
        }
        
        // Initialize remaining time tracking
        waitingRemainingTime.put(queueKey, WAITING_PERIOD_SECONDS);
        
        // Start countdown timer
        int countdownSeconds = WAITING_PERIOD_SECONDS;
        final String finalQueueKey = queueKey;
        final String finalMinigameType = minigameType;
        final String finalArenaType = arenaType;
        final Minigame finalMinigame = minigame;
        
        BukkitTask timer = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int remaining = countdownSeconds;

            @Override
            public void run() {
                // Verify we're still in waiting period
                if (!queuesInWaitingPeriod.contains(finalQueueKey)) {
                    return; // Already cancelled
                }

                Queue<UUID> currentQueue = queues.get(finalQueueKey);
                
                // Check if we still have minimum players
                int requiredPlayers = finalMinigame.getRequiredPlayers(finalArenaType);
                if (currentQueue == null || currentQueue.size() < requiredPlayers) {
                    cancelWaitingPeriod(finalQueueKey);
                    return;
                }

                // Check if we still have an available arena
                Arena currentArena = arenaManager.getAvailableArenaOfType(finalMinigameType, finalArenaType, finalMinigame);
                if (currentArena == null) {
                    cancelWaitingPeriod(finalQueueKey);
                    return;
                }

                // Update remaining time tracking
                waitingRemainingTime.put(finalQueueKey, remaining);

                if (remaining > 0) {
                    // Show countdown every 5 seconds or last 5 seconds; skip 30 since "Waiting 30 seconds..." was already shown
                    if ((remaining <= 5 || remaining % 5 == 0) && remaining < WAITING_PERIOD_SECONDS) {
                        int currentQueueSize = currentQueue.size();
                        int maxPlayers = finalMinigame.getMaxPlayers(finalArenaType);
                        for (UUID playerId : new ArrayList<>(currentQueue)) {
                            Player player = Bukkit.getPlayer(playerId);
                            if (player != null && player.isOnline()) {
                                player.sendMessage("§6Match starting in " + remaining + " seconds...");
                                player.sendMessage("§7Players in queue: " + currentQueueSize + "/" + maxPlayers + " (starts with " + requiredPlayers + " players)");
                            }
                        }
                    }
                    remaining--;
                } else {
                    // Waiting period complete - cancel timer and start match
                    BukkitTask t = waitingTimers.remove(finalQueueKey);
                    if (t != null && !t.isCancelled()) {
                        t.cancel();
                    }
                    queuesInWaitingPeriod.remove(finalQueueKey);
                    waitingRemainingTime.remove(finalQueueKey);

                    startMatchAfterWaiting(finalMinigameType, finalArenaType, currentQueue, currentArena, finalMinigame);
                }
            }
        }, 20L, 20L); // Initial delay 1s so "Match starting in 25" is at 5s (we skip 30, avoid redundancy with "Waiting 30 seconds...")

        waitingTimers.put(queueKey, timer);
    }

    /**
     * Cancels a waiting period.
     * @param queueKey The queue key (minigameType:arenaType)
     * @param notifyPlayers If true, notify players in queue that waiting was cancelled; if false, cancel silently
     */
    private void cancelWaitingPeriod(String queueKey, boolean notifyPlayers) {
        BukkitTask timer = waitingTimers.remove(queueKey);
        if (timer != null && !timer.isCancelled()) {
            timer.cancel();
        }
        queuesInWaitingPeriod.remove(queueKey);
        waitingRemainingTime.remove(queueKey);

        if (!notifyPlayers) {
            return;
        }

        // Resolve minigame/arenaType to include required count in message
        int requiredPlayers = 0;
        int idx = queueKey.indexOf(':');
        if (idx > 0 && idx < queueKey.length() - 1) {
            String minigameType = queueKey.substring(0, idx);
            String arenaType = queueKey.substring(idx + 1);
            Minigame minigame = registry.getMinigame(minigameType);
            if (minigame != null) {
                requiredPlayers = minigame.getRequiredPlayers(arenaType);
            }
        }

        // Notify players in queue that waiting was cancelled
        Queue<UUID> queue = queues.get(queueKey);
        if (queue != null) {
            String msg = requiredPlayers > 0
                ? "§cWaiting period cancelled – need at least " + requiredPlayers + " players."
                : "§cWaiting period cancelled - not enough players in queue.";
            for (UUID playerId : new ArrayList<>(queue)) {
                Player player = Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    player.sendMessage(msg);
                }
            }
        }
    }

    /**
     * Cancels a waiting period and notifies players.
     */
    private void cancelWaitingPeriod(String queueKey) {
        cancelWaitingPeriod(queueKey, true);
    }

    /**
     * Starts a match after waiting period completes, taking all players from queue up to max
     */
    private void startMatchAfterWaiting(String minigameType, String arenaType, Queue<UUID> queue, Arena arena, Minigame minigame) {
        int maxPlayers = minigame.getMaxPlayers(arenaType);
        int requiredPlayers = minigame.getRequiredPlayers(arenaType);
        
        // Verify we still have minimum players
        if (queue.size() < requiredPlayers) {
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
                Player player = Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    players.add(player);
                }
            }
        }

        // Only start if we have at least minimum players
        if (players.size() >= requiredPlayers) {
            // Remove all polled players from queue map
            for (UUID playerId : polledPlayerIds) {
                playerQueues.remove(playerId);
            }

            // Assign arena
            arenaManager.assignArena(arena);

            // Create and start match
            BaseMatch match = minigame.createMatch(arena, players);
            matchManager.registerMatch(match);
            match.start();
        } else {
            // Requeue online players
            String queueKey = minigameType + ":" + arenaType;
            for (UUID playerId : polledPlayerIds) {
                Player player = Bukkit.getPlayer(playerId);
                if (player != null && player.isOnline()) {
                    queue.offer(playerId);
                    playerQueues.put(playerId, queueKey);
                } else {
                    playerQueues.remove(playerId);
                }
            }
        }
    }

    /**
     * Clears all queues and cancels waiting periods
     */
    public void clear() {
        // Cancel all waiting periods
        for (String queueKey : new ArrayList<>(queuesInWaitingPeriod)) {
            cancelWaitingPeriod(queueKey);
        }
        
        queues.clear();
        playerQueues.clear();
    }
}
