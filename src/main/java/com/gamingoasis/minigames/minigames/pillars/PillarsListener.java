package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.listeners.BaseMatchListener;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Listener for Pillars minigame
 * Extends BaseMatchListener for common event handling
 * Allows block breaking/placing (game-specific rule)
 */
public class PillarsListener extends BaseMatchListener {
    // Track last attacker for kill tracking (cleared after a short delay)
    private final Map<UUID, UUID> lastAttacker;
    
    public PillarsListener(MatchManager matchManager, MinigamePlugin plugin, ExitHandler exitHandler) {
        super(matchManager, plugin, exitHandler);
        this.lastAttacker = new HashMap<>();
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
            
            // Track kill if there was an attacker
            UUID victimId = player.getUniqueId();
            UUID attackerId = lastAttacker.remove(victimId);
            if (attackerId != null && plugin.getStatsManager() != null) {
                Player attacker = plugin.getServer().getPlayer(attackerId);
                if (attacker != null && attacker.isOnline()) {
                    String minigameName = match.getArena().getMinigameType();
                    if (minigameName != null) {
                        plugin.getStatsManager().addKill(attackerId, minigameName);
                    }
                }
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
    
    /**
     * Tracks the last attacker for kill tracking
     * Overrides base damage handler to capture attacker information
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamageByEntity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }
        
        Player victim = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(victim);
        
        if (match instanceof PillarsMatch && handlesMatch(match)) {
            // Track attacker if it's a player
            if (event.getDamager() instanceof Player) {
                Player attacker = (Player) event.getDamager();
                // Only track if attacker is in the same match
                if (matchManager.getMatch(attacker) == match) {
                    lastAttacker.put(victim.getUniqueId(), attacker.getUniqueId());
                    
                    // Clear attacker after 5 seconds (in case elimination doesn't happen immediately)
                    plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
                        lastAttacker.remove(victim.getUniqueId());
                    }, 100L); // 5 seconds = 100 ticks
                }
            }
        }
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
