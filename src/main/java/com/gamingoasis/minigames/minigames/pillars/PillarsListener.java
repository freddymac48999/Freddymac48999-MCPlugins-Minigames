package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.listeners.BaseMatchListener;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.entity.Player;

/**
 * Listener for Pillars minigame
 * Extends BaseMatchListener for common event handling
 * Allows block breaking/placing (game-specific rule)
 */
public class PillarsListener extends BaseMatchListener {
    
    public PillarsListener(MatchManager matchManager, MinigamePlugin plugin, ExitHandler exitHandler) {
        super(matchManager, plugin, exitHandler);
    }
    
    @Override
    protected boolean handlesMatch(BaseMatch match) {
        return match instanceof PillarsMatch;
    }
    
    @Override
    protected boolean eliminatePlayer(Player player, BaseMatch match) {
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            // Check if player is alive before elimination
            boolean wasAlive = pillarsMatch.isAlive(player);
            if (!wasAlive) {
                return false; // Already eliminated
            }
            
            // Call PillarsMatch's elimination logic (may call match.end() if winner found)
            pillarsMatch.eliminatePlayer(player);
            
            // Check if match ended by checking state after elimination
            // If match.end() was called by eliminatePlayer(), state will be ENDING
            boolean matchEnded = (match.getState() == com.gamingoasis.minigames.framework.match.MatchState.ENDING);
            
            // Return true if match ended (exit handling done by match.end())
            // Return false if match continues (BaseMatchListener will call exitHandler)
            return matchEnded;
        }
        return false;
    }

    // Death, respawn, move, and damage handling are now in BaseMatchListener
    // We override onPlayerMove to handle eliminated players still in arena
    @Override
    @org.bukkit.event.EventHandler(priority = org.bukkit.event.EventPriority.HIGH)
    public void onPlayerMove(org.bukkit.event.player.PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch && handlesMatch(match)) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            // If player is eliminated, teleport them to spawn if they're still in the arena world
            if (!pillarsMatch.isAlive(player)) {
                org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
                if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                    exitHandler.exitPlayer(player, ExitHandler.ExitReason.ELIMINATION, match);
                }
                return;
            }
            
            // Use base class for DQ height check
            super.onPlayerMove(event);
        }
    }
    
    // No restrictions on block breaking/placing in Pillars matches (game-specific rule)
}
