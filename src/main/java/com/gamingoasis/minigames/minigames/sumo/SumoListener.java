package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;

public class SumoListener implements Listener {
    private final MatchManager matchManager;
    private final MinigameRegistry registry;

    public SumoListener(MatchManager matchManager, MinigameRegistry registry) {
        this.matchManager = matchManager;
        this.registry = registry;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Find winner (other player)
            Player winner = null;
            for (Player other : match.getOnlinePlayers()) {
                if (!other.equals(player) && other.isOnline()) {
                    winner = other;
                    break;
                }
            }
            
            match.end(winner);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            // Get DQ height from arena config
            java.util.Map<String, Object> platformData = (java.util.Map<String, Object>) match.getArena().getCustomData("platform");
            if (platformData != null) {
                int dqY = (Integer) platformData.getOrDefault("dq_y", 0);
                
                // Check if player fell below disqualification height
                if (player.getLocation().getY() < dqY) {
                    // Find winner (other player)
                    Player winner = null;
                    for (Player other : match.getOnlinePlayers()) {
                        if (!other.equals(player) && other.isOnline()) {
                            winner = other;
                            break;
                        }
                    }
                    
                    match.end(winner);
                }
            }
        }
    }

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

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            // Allow damage in sumo matches (knockback is part of the game)
            // But prevent fall damage if desired, or void damage
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                // Void damage will be handled by move event, but prevent damage message
                event.setDamage(0);
            }
        }
    }
}
