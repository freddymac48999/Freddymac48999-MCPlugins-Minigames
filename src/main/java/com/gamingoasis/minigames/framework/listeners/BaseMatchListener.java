package com.gamingoasis.minigames.framework.listeners;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.match.MatchState;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

/**
 * Base listener with common event handlers for all minigames
 * Implements Pillars-style death interception pattern
 * Subclasses can override specific handlers for game-specific behavior
 */
public abstract class BaseMatchListener implements Listener {
    protected final MatchManager matchManager;
    protected final MinigamePlugin plugin;
    protected final ExitHandler exitHandler;
    
    public BaseMatchListener(MatchManager matchManager, MinigamePlugin plugin, ExitHandler exitHandler) {
        this.matchManager = matchManager;
        this.plugin = plugin;
        this.exitHandler = exitHandler;
    }
    
    /**
     * Checks if this listener should handle events for a specific match type
     * Subclasses should override to check for their specific match type
     * 
     * @param match The match to check
     * @return true if this listener handles this match type
     */
    protected abstract boolean handlesMatch(BaseMatch match);
    
    /**
     * Handles player elimination when they should be removed from the game
     * Subclasses should implement game-specific elimination logic
     * 
     * @param player The player to eliminate
     * @param match The match the player is in
     * @return true if the match ended (and exit handling is done by match.end()), false if player was just eliminated (exit handler should be called)
     */
    protected abstract boolean eliminatePlayer(Player player, BaseMatch match);
    
    /**
     * Handles player death event
     * This should rarely fire if death interception works correctly
     * Kept as a fallback safety net
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match != null && handlesMatch(match)) {
            // Keep inventory/level, clear drops
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Reset fall distance immediately
            player.setFallDistance(0);
            
            // Eliminate player (game-specific logic)
            boolean matchEnded = eliminatePlayer(player, match);
            
            // Use exit handler to teleport (if match didn't end, match.end() handles exits)
            if (!matchEnded) {
                exitHandler.exitPlayer(player, ExitHandler.ExitReason.DEATH, match);
                // Force respawn to prevent death screen (only if match didn't end)
                // If match ended, match.end() handles teleportation and we shouldn't override it
                exitHandler.forceRespawn(player);
            }
            // If match ended, don't call forceRespawn - match.end() handles everything
        }
    }
    
    /**
     * Handles player respawn event
     * Should not trigger if death interception works correctly
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match != null && handlesMatch(match)) {
            // Set respawn location to spawn/lobby
            event.setRespawnLocation(exitHandler.getSpawnLocationManager().getSpawnLocation());
            
            // Additional safety check after respawn
            plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline() && match.getArena() != null) {
                    org.bukkit.World arenaWorld = match.getArena().getWorld();
                    if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                        exitHandler.exitPlayer(player, ExitHandler.ExitReason.DEATH, match);
                    }
                }
            }, 1L);
        }
    }
    
    /**
     * Handles entity damage - implements Pillars-style death interception
     * Prevents last damage tick, eliminates player instead of showing death screen
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        
        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match != null && handlesMatch(match)) {
            // Check if this damage would kill the player (Pillars pattern)
            double finalHealth = player.getHealth() - event.getFinalDamage();
            if (finalHealth <= 0) {
                // Intercept death - prevent death screen from appearing
                event.setCancelled(true);
                
                // Eliminate player before teleporting (game-specific logic)
                boolean matchEnded = eliminatePlayer(player, match);
                
                // Use exit handler to teleport and restore inventory (if match didn't end)
                if (!matchEnded) {
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.DEATH, match);
                    // Force respawn to ensure no death screen appears (only if match didn't end)
                    // If match ended, match.end() handles teleportation and we shouldn't override it
                    exitHandler.forceRespawn(player);
                }
                // If match ended, don't call forceRespawn - match.end() handles everything
                
                return; // Don't process further damage logic
            }
            
            // Void damage handling - set to 0, elimination handled by move event
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                event.setDamage(0);
                return;
            }
            
            // Disable fall damage for players being teleported
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                if (exitHandler.isTeleporting(player)) {
                    event.setCancelled(true);
                }
            }
        }
    }
    
    /**
     * Handles player move event - checks for DQ height (void fall)
     * Subclasses can override for additional move checks
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match != null && handlesMatch(match)) {
            if (match.getState() != MatchState.IN_PROGRESS) {
                return;
            }
            
            // Check for DQ height (void fall)
            Object dqYObj = match.getArena().getCustomData("dq_y");
            if (dqYObj != null) {
                int dqY = (Integer) dqYObj;
                
                if (player.getLocation().getY() < dqY) {
                    // Player fell below disqualification height
                    player.setFallDistance(0);
                    
                    // Eliminate player (game-specific logic)
                    boolean matchEnded = eliminatePlayer(player, match);
                    
                    // Use exit handler to teleport (if match didn't end)
                    if (!matchEnded) {
                        exitHandler.exitPlayer(player, ExitHandler.ExitReason.ELIMINATION, match);
                    }
                }
            }
        }
    }
}
