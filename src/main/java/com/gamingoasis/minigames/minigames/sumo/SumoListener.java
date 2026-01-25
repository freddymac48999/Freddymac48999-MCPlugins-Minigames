package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.listeners.BaseMatchListener;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.match.MatchState;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;

/**
 * Listener for Sumo minigame
 * Extends BaseMatchListener for common event handling
 * Adds game-specific block interaction rules
 */
public class SumoListener extends BaseMatchListener {
    
    public SumoListener(MatchManager matchManager, MinigamePlugin plugin, ExitHandler exitHandler) {
        super(matchManager, plugin, exitHandler);
    }
    
    @Override
    protected boolean handlesMatch(BaseMatch match) {
        return match instanceof SumoMatch;
    }
    
    @Override
    protected boolean eliminatePlayer(Player player, BaseMatch match) {
        if (match instanceof SumoMatch) {
            SumoMatch sumoMatch = (SumoMatch) match;
            sumoMatch.eliminatePlayer(player);
            return match.getState() == MatchState.ENDING;
        }
        return false;
    }

    // Death, respawn, and damage handling are now in BaseMatchListener
    // We override onPlayerMove to handle Sumo's specific DQ height check from platform data
    @Override
    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(org.bukkit.event.player.PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch && handlesMatch(match)) {
            SumoMatch sumoMatch = (SumoMatch) match;
            if (match.getState() != MatchState.IN_PROGRESS) {
                return;
            }

            // Eliminated but still in arena (e.g. teleport delay) - exit and skip DQ check
            if (!sumoMatch.isInRemaining(player)) {
                org.bukkit.World arenaWorld = sumoMatch.getArena().getWorld();
                if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.ELIMINATION, match);
                }
                return;
            }

            // Get DQ height from platform data (Sumo-specific)
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> platformData = (java.util.Map<String, Object>) match.getArena().getCustomData("platform");
            if (platformData == null) {
                // Platform data is required for Sumo - arena is misconfigured
                // Don't attempt fallback DQ checks as Sumo stores dq_y in platform map, not top level
                plugin.getLogger().warning("Sumo arena " + match.getArena().getName() + " is missing platform data - DQ height check disabled");
                return;
            }
            
            // Extract dq_y from platform data, handling null values and different numeric types
            Object dqYObj = platformData.get("dq_y");
            int dqY;
            if (dqYObj == null) {
                // Key missing or value is null - use default
                dqY = 0;
                plugin.getLogger().warning("Sumo arena " + match.getArena().getName() + " platform data missing dq_y - using default 0");
            } else {
                // Safely convert to int, handling different numeric types (Integer, Long, Double, etc.)
                try {
                    if (dqYObj instanceof Number) {
                        dqY = ((Number) dqYObj).intValue();
                    } else if (dqYObj instanceof String) {
                        dqY = Integer.parseInt((String) dqYObj);
                    } else {
                        plugin.getLogger().warning("Sumo arena " + match.getArena().getName() + " platform dq_y is not a number (type: " + dqYObj.getClass().getSimpleName() + ") - using default 0");
                        dqY = 0;
                    }
                } catch (NumberFormatException e) {
                    plugin.getLogger().warning("Sumo arena " + match.getArena().getName() + " platform dq_y cannot be parsed as integer - using default 0");
                    dqY = 0;
                }
            }
            
            // Check if player fell below disqualification height
            if (player.getLocation().getY() < dqY) {
                boolean matchEnded = eliminatePlayer(player, match);
                if (!matchEnded) {
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.ELIMINATION, match);
                }
            }
        }
    }
    
    // Game-specific: Block interaction rules (Sumo blocks building)
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            // Prevent block breaking during matches
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            // Prevent block placing during matches
            event.setCancelled(true);
        }
    }
}
