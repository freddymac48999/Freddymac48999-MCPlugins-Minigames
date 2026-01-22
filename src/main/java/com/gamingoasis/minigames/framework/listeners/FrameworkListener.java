package com.gamingoasis.minigames.framework.listeners;

import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.match.MatchState;
import com.gamingoasis.minigames.framework.queue.QueueManager;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import com.gamingoasis.minigames.minigames.pillars.PillarsMatch;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;

public class FrameworkListener implements Listener {
    private final QueueManager queueManager;
    private final MatchManager matchManager;
    private final ExitHandler exitHandler;

    public FrameworkListener(QueueManager queueManager, MatchManager matchManager, ExitHandler exitHandler) {
        this.queueManager = queueManager;
        this.matchManager = matchManager;
        this.exitHandler = exitHandler;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        // Remove player from queue if they're in one
        queueManager.leaveQueue(player);

        // Handle player leaving a match
        BaseMatch match = matchManager.getMatch(player);
        if (match != null) {
            // Always use exit handler to restore inventory and handle cleanup
            // Even if player is not in arena world, they may have disconnected during teleport
            // ExitHandler checks if player is online and handles gracefully
            if (player.isOnline()) {
                exitHandler.exitPlayer(player, ExitHandler.ExitReason.DISCONNECT, match);
            }
            
            // Handle player leave logic (winner determination, etc.)
            // This must be called even if player is offline to determine match winner
            match.onPlayerLeave(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onFoodLevelChange(FoodLevelChangeEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        // Skip protection for Pillars matches - allow hunger
        if (match instanceof PillarsMatch) {
            return;
        }
        
        // Prevent hunger loss if player is in a match (starting or in progress)
        if (match != null && (match.getState() == MatchState.STARTING || match.getState() == MatchState.IN_PROGRESS)) {
            // Keep food level at maximum
            event.setCancelled(true);
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        // Skip all damage protection for Pillars matches - allow all damage types
        if (match instanceof PillarsMatch) {
            return;
        }
        
        // Prevent natural health loss if player is in a match (starting or in progress)
        // But allow PvP damage and other combat-related damage
        if (match != null && (match.getState() == MatchState.STARTING || match.getState() == MatchState.IN_PROGRESS)) {
            EntityDamageEvent.DamageCause cause = event.getCause();
            
            // Block natural damage causes (hunger, fall, fire, etc.) but allow combat
            switch (cause) {
                case STARVATION:
                case FALL:
                case FIRE:
                case FIRE_TICK:
                case LAVA:
                case DROWNING:
                case SUFFOCATION:
                case CONTACT:
                case CRAMMING:
                case DRYOUT:
                case FREEZE:
                case HOT_FLOOR:
                case MELTING:
                case POISON:
                case WITHER:
                    event.setCancelled(true);
                    break;
                // Allow combat-related damage (ENTITY_ATTACK, PROJECTILE, etc.)
                default:
                    break;
            }
        }
    }
}
