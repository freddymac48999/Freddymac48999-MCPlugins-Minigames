package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.match.MatchState;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;

public class PillarsListener implements Listener {
    private final MatchManager matchManager;
    private final MinigamePlugin plugin;

    public PillarsListener(MatchManager matchManager, MinigamePlugin plugin) {
        this.matchManager = matchManager;
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            // Prevent drops and keep inventory
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Eliminate player
            if (pillarsMatch.isPlayerAlive(player)) {
                pillarsMatch.eliminatePlayer(player);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (!(match instanceof PillarsMatch)) {
            return;
        }
        
        PillarsMatch pillarsMatch = (PillarsMatch) match;
        
        if (match.getState() != MatchState.IN_PROGRESS) {
            return;
        }
        
        // Check if player is still alive
        if (!pillarsMatch.isPlayerAlive(player)) {
            return;
        }
        
        // Get void Y from arena
        int voidY = (Integer) match.getArena().getCustomData().getOrDefault("void_y", 0);
        
        // Check if player fell below void threshold
        if (player.getLocation().getY() < voidY) {
            RoundMode mode = pillarsMatch.getActiveMode();
            
            if (mode == RoundMode.VOID_TELEPORT) {
                handleVoidTeleport(player, pillarsMatch);
            } else {
                // Normal elimination
                pillarsMatch.eliminatePlayer(player);
            }
        }
    }

    private void handleVoidTeleport(Player player, PillarsMatch match) {
        if (!match.canTeleport(player)) {
            // Still on cooldown, eliminate anyway
            match.eliminatePlayer(player);
            return;
        }
        
        // Teleport back to pillar
        Location pillarSpawn = match.getPlayerPillarSpawn(player);
        if (pillarSpawn != null) {
            player.teleport(pillarSpawn);
            
            // Apply penalty
            FileConfiguration config = plugin.getConfig();
            double penaltyDamage = config.getDouble("pillars.modes.VOID_TELEPORT.penalty_damage", 2.0);
            
            if (penaltyDamage > 0) {
                double newHealth = Math.max(0, player.getHealth() - penaltyDamage);
                player.setHealth(newHealth);
                
                // Check if penalty killed player
                if (newHealth <= 0) {
                    match.eliminatePlayer(player);
                    return;
                }
            }
            
            // Set cooldown
            match.setTeleportCooldown(player);
        } else {
            // No pillar spawn found, eliminate
            match.eliminatePlayer(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            // Prevent block breaking during matches
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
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
        
        if (!(match instanceof PillarsMatch)) {
            return;
        }
        
        if (match.getState() != MatchState.IN_PROGRESS && match.getState() != MatchState.STARTING) {
            return;
        }
        
        // Allow damage from combat and lava in RISING_LAVA mode
        // But prevent void damage (handled by move event)
        if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
            event.setCancelled(true);
        }
        
        // In RISING_LAVA mode, allow lava damage
        PillarsMatch pillarsMatch = (PillarsMatch) match;
        if (pillarsMatch.getActiveMode() == RoundMode.RISING_LAVA) {
            if (event.getCause() == EntityDamageEvent.DamageCause.LAVA || 
                event.getCause() == EntityDamageEvent.DamageCause.FIRE ||
                event.getCause() == EntityDamageEvent.DamageCause.FIRE_TICK ||
                event.getCause() == EntityDamageEvent.DamageCause.HOT_FLOOR) {
                // Lava damage is allowed - player will die and be eliminated
                return;
            }
        }
    }
}
