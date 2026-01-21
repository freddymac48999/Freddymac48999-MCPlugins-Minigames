package com.gamingoasis.minigames.framework.queue;

import com.gamingoasis.minigames.framework.minigame.Minigame;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import org.bukkit.entity.Player;

import java.util.*;

public class QueueManager {
    private final MinigameRegistry registry;
    private final Map<String, Queue<UUID>> queues;
    private final Map<UUID, String> playerQueues;

    public QueueManager(MinigameRegistry registry) {
        this.registry = registry;
        this.queues = new HashMap<>();
        this.playerQueues = new HashMap<>();
    }

    /**
     * Adds a player to a minigame queue
     */
    public boolean joinQueue(Player player, String minigameType) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return false;
        }

        UUID playerId = player.getUniqueId();
        
        // Check if player is already in a queue
        if (playerQueues.containsKey(playerId)) {
            return false;
        }

        // Check if player is already in a match
        // (This check should be done by the caller using MatchManager)

        queues.computeIfAbsent(minigameType, k -> new LinkedList<>()).offer(playerId);
        playerQueues.put(playerId, minigameType);

        // Check if we have enough players to start
        checkAndStartMatch(minigameType);

        return true;
    }

    /**
     * Removes a player from any queue they're in
     */
    public boolean leaveQueue(Player player) {
        UUID playerId = player.getUniqueId();
        String minigameType = playerQueues.remove(playerId);
        
        if (minigameType != null) {
            Queue<UUID> queue = queues.get(minigameType);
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
        return playerQueues.containsKey(player.getUniqueId());
    }

    /**
     * Gets the queue size for a minigame type
     */
    public int getQueueSize(String minigameType) {
        Queue<UUID> queue = queues.get(minigameType);
        return queue != null ? queue.size() : 0;
    }

    /**
     * Checks if a match can be started and starts it if so
     */
    private void checkAndStartMatch(String minigameType) {
        Minigame minigame = registry.getMinigame(minigameType);
        if (minigame == null) {
            return;
        }

        Queue<UUID> queue = queues.get(minigameType);
        if (queue == null) {
            return;
        }

        int requiredPlayers = minigame.getRequiredPlayers();
        
        while (queue.size() >= requiredPlayers) {
            List<Player> players = new ArrayList<>();
            List<UUID> polledPlayerIds = new ArrayList<>();
            List<UUID> onlinePlayerIds = new ArrayList<>();
            List<UUID> offlinePlayerIds = new ArrayList<>();
            
            // Get required number of players
            for (int i = 0; i < requiredPlayers; i++) {
                UUID playerId = queue.poll();
                if (playerId != null) {
                    polledPlayerIds.add(playerId);
                    Player player = org.bukkit.Bukkit.getPlayer(playerId);
                    // Only add online players to the match
                    if (player != null && player.isOnline()) {
                        players.add(player);
                        onlinePlayerIds.add(playerId);
                    } else {
                        offlinePlayerIds.add(playerId);
                    }
                }
            }

            // Only remove from playerQueues and start match if we have enough online players
            if (players.size() == requiredPlayers) {
                // Remove all polled players from playerQueues since they're being added to a match
                for (UUID playerId : polledPlayerIds) {
                    playerQueues.remove(playerId);
                }
                registry.startMatch(minigameType, players);
            } else {
                // Not enough online players - requeue online players and remove offline players
                // Remove offline players from playerQueues (they're gone and can't requeue)
                for (UUID playerId : offlinePlayerIds) {
                    playerQueues.remove(playerId);
                }
                // Requeue online players so they can match later (keep them in playerQueues)
                for (UUID playerId : onlinePlayerIds) {
                    queue.offer(playerId);
                    // playerQueues mapping is already correct, no need to modify
                }
            }
        }
    }

    /**
     * Clears all queues
     */
    public void clear() {
        queues.clear();
        playerQueues.clear();
    }
}
