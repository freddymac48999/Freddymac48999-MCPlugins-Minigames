package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.listeners.BaseMatchListener;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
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
            
            // Find winner (other player) - Sumo's winner determination logic
            Player winner = null;
            for (Player other : match.getOnlinePlayers()) {
                if (!other.equals(player) && other.isOnline()) {
                    winner = other;
                    break;
                }
            }
            
            // End match with winner (exit handling done by match.end())
            sumoMatch.end(winner);
            return true; // Match ended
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
            if (match.getState() != com.gamingoasis.minigames.framework.match.MatchState.IN_PROGRESS) {
                return;
            }

            // Get DQ height from platform data (Sumo-specific)
            @SuppressWarnings("unchecked")
            java.util.Map<String, Object> platformData = (java.util.Map<String, Object>) match.getArena().getCustomData("platform");
            if (platformData != null) {
                @SuppressWarnings("unchecked")
                int dqY = (Integer) platformData.getOrDefault("dq_y", 0);
                
                // Check if player fell below disqualification height
                if (player.getLocation().getY() < dqY) {
                    // Eliminate player (calls our eliminatePlayer method which ends the match)
                    eliminatePlayer(player, match);
                    // Exit handler will be called by eliminatePlayer -> match.end()
                }
            } else {
                // Fall back to base class DQ height check
                super.onPlayerMove(event);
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
