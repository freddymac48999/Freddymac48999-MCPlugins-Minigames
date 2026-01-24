package com.gamingoasis.minigames.framework.match;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.util.*;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public abstract class BaseMatch {
    protected final String matchId;
    protected final Arena arena;
    protected final List<UUID> players;
    protected MatchState state;
    protected long startTime;
    
    // Framework managers
    protected final ExitHandler exitHandler;
    protected final InventoryManager inventoryManager;
    protected final TeleportManager teleportManager;
    protected final CountdownManager countdownManager;
    protected final ArenaStateManager arenaStateManager;
    protected final MinigamePlugin plugin;

    public BaseMatch(Arena arena, List<Player> players, ExitHandler exitHandler, 
                     InventoryManager inventoryManager, TeleportManager teleportManager, 
                     CountdownManager countdownManager, ArenaStateManager arenaStateManager,
                     MinigamePlugin plugin) {
        this.matchId = UUID.randomUUID().toString();
        this.arena = arena;
        this.players = new ArrayList<>();
        for (Player player : players) {
            this.players.add(player.getUniqueId());
        }
        this.state = MatchState.WAITING;
        this.startTime = 0;
        
        this.exitHandler = exitHandler;
        this.inventoryManager = inventoryManager;
        this.teleportManager = teleportManager;
        this.countdownManager = countdownManager;
        this.arenaStateManager = arenaStateManager;
        this.plugin = plugin;
    }

    public String getMatchId() {
        return matchId;
    }

    public Arena getArena() {
        return arena;
    }

    public List<UUID> getPlayers() {
        return new ArrayList<>(players);
    }

    public List<Player> getOnlinePlayers() {
        List<Player> online = new ArrayList<>();
        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                online.add(player);
            }
        }
        return online;
    }

    public MatchState getState() {
        return state;
    }

    protected void setState(MatchState state) {
        this.state = state;
    }

    public long getStartTime() {
        return startTime;
    }

    /**
     * Called when the match should start
     * Base implementation handles arena state save/restore
     */
    public void start() {
        setState(MatchState.STARTING);
        
        // Save arena state on first match if not already saved (synchronously so restore can use it)
        if (!arenaStateManager.hasSavedState(arena)) {
            arenaStateManager.saveArenaState(arena, plugin, false);
        }
        
        // Restore arena state before match starts
        arenaStateManager.restoreArenaState(arena, plugin);
        
        // Call subclass implementation
        onStart();
    }
    
    /**
     * Called after arena state is saved/restored
     * Subclasses should override this instead of start()
     */
    protected abstract void onStart();

    /**
     * Called when the match should end
     * Base implementation handles arena state restoration
     * @param winner The winning player, or null if no winner
     */
    public void end(Player winner) {
        if (getState() == MatchState.ENDING) {
            return; // Already ending
        }
        
        setState(MatchState.ENDING);
        
        // Track win statistics if there's a winner
        if (winner != null && plugin.getStatsManager() != null) {
            String minigameName = arena.getMinigameType();
            if (minigameName != null) {
                plugin.getStatsManager().addWin(winner.getUniqueId(), minigameName);
            }
        }
        
        // Call subclass implementation first (cleanup, send messages, etc.)
        onEnd(winner);
        
        // Delay world reset to ensure all delayed teleport checks complete
        // Longest delay in listeners is 10 ticks, so wait 15 ticks to be safe
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Restore arena world state after all player teleport checks have completed
            arenaStateManager.restoreArenaState(arena, plugin);
            
            // Notify registry to release arena and unregister match
            plugin.getMinigameRegistry().onMatchEnd(this);
        }, 15L);
    }
    
    /**
     * Called when the match should end
     * Subclasses should override this instead of end()
     * @param winner The winning player, or null if no winner
     */
    protected abstract void onEnd(Player winner);

    /**
     * Called when a player leaves/disconnects
     * Handles offline players correctly by using UUID comparison instead of object equality
     * @param player The player who left (may be offline during PlayerQuitEvent)
     */
    public void onPlayerLeave(Player player) {
        if (state == MatchState.IN_PROGRESS || state == MatchState.STARTING) {
            if (player == null) {
                return;
            }
            
            // Get UUID of leaving player for comparison
            // Player may be offline during PlayerQuitEvent, so we can't rely on object equality
            UUID leavingPlayerId = player.getUniqueId();
            
            // Get online players and filter out the leaving player by UUID
            List<Player> remaining = new ArrayList<>();
            for (Player onlinePlayer : getOnlinePlayers()) {
                // Exclude the leaving player by UUID comparison
                if (!onlinePlayer.getUniqueId().equals(leavingPlayerId)) {
                    remaining.add(onlinePlayer);
                }
            }
            
            // Determine winner from remaining online players
            if (remaining.size() == 1) {
                end(remaining.get(0));
            } else if (remaining.isEmpty()) {
                end(null);
            }
        }
    }

    /**
     * Teleports all players to their arena spawn locations
     * Clears and saves inventories, resets player state
     */
    protected void teleportPlayersToSpawns() {
        List<Player> onlinePlayers = getOnlinePlayers();
        
        // Save and clear inventories for all players
        for (Player player : onlinePlayers) {
            inventoryManager.saveAndClearInventory(player);
        }
        
        // Teleport to arena spawns (resets state automatically)
        teleportManager.teleportToArenaSpawns(onlinePlayers, arena);
    }

    /**
     * Teleports all players to spawn/lobby using exit handler
     * Restores inventories and resets state
     */
    protected void teleportPlayersToSpawn() {
        for (Player player : getOnlinePlayers()) {
            if (player.isOnline()) {
                exitHandler.exitPlayer(player, ExitHandler.ExitReason.LOSS, this);
            }
        }
    }
    
    /**
     * Gets the spawn location from config
     * 
     * @return The spawn location
     */
    protected Location getSpawnLocation() {
        return teleportManager.getSpawnLocation();
    }
    
    /**
     * Signals that a player has lost the match
     * Plugin-level method for minigames to easily signal a loss
     * Restores inventory, resets state, and teleports player to spawn
     * 
     * @param player The player who lost
     */
    protected void signalPlayerLoss(Player player) {
        if (player != null && player.isOnline()) {
            exitHandler.exitPlayer(player, ExitHandler.ExitReason.LOSS, this);
        }
    }
    
    /**
     * Sends the defeat title to a player. Call this when they lose (e.g. at elimination),
     * not at match end.
     *
     * @param player The player who lost
     */
    public void showDefeatToPlayer(Player player) {
        if (player != null && player.isOnline()) {
            player.sendTitle("§c§lDEFEAT", "§7Better luck next time!", 0, 60, 20);
        }
    }

    /**
     * Sends victory/defeat messages to all players and exits them.
     * Defeat is shown when a player loses (at elimination), not here.
     *
     * @param winner The winning player, or null if no winner
     */
    protected void sendEndMessagesAndExit(Player winner) {
        List<Player> onlinePlayers = getOnlinePlayers();
        if (winner != null) {
            for (Player player : onlinePlayers) {
                if (player.equals(winner)) {
                    player.sendTitle("§a§lVICTORY!", "§7You won the match!", 0, 60, 20);
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.WIN, this);
                } else {
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.LOSS, this);
                }
            }
        } else {
            for (Player player : onlinePlayers) {
                exitHandler.exitPlayer(player, ExitHandler.ExitReason.LOSS, this);
            }
        }
    }
}
