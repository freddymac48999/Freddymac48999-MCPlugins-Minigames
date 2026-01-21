package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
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
import org.bukkit.event.player.PlayerRespawnEvent;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class SumoListener implements Listener {
    private final MatchManager matchManager;
    private final MinigameRegistry registry;
    private final MinigamePlugin plugin;
    // Track players being teleported to prevent fall damage
    private final Set<UUID> teleportingPlayers = new HashSet<>();

    public SumoListener(MatchManager matchManager, MinigameRegistry registry, MinigamePlugin plugin) {
        this.matchManager = matchManager;
        this.registry = registry;
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Reset fall distance immediately to prevent any fall damage from accumulating
            player.setFallDistance(0);
            
            // Find winner (other player)
            Player winner = null;
            for (Player other : match.getOnlinePlayers()) {
                if (!other.equals(player) && other.isOnline()) {
                    winner = other;
                    break;
                }
            }
            
            // Teleport to world spawn before ending match to prevent fall damage
            teleportToWorldSpawn(player);
            
            match.end(winner);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            // Reset fall distance to prevent fall damage on respawn
            player.setFallDistance(0);
            
            // Get world spawn from config
            org.bukkit.configuration.file.FileConfiguration config = plugin.getConfig();
            String spawnWorldName = config.getString("settings.default_spawn_world", "world");
            org.bukkit.Location spawnLocation;
            
            org.bukkit.World worldWorld = org.bukkit.Bukkit.getWorld(spawnWorldName);
            if (worldWorld != null) {
                spawnLocation = worldWorld.getSpawnLocation();
            } else {
                // Fallback to first online world if available
                java.util.List<org.bukkit.World> worlds = org.bukkit.Bukkit.getWorlds();
                if (!worlds.isEmpty()) {
                    spawnLocation = worlds.get(0).getSpawnLocation();
                } else {
                    // No worlds available - use player's current world as last resort
                    spawnLocation = player.getWorld().getSpawnLocation();
                }
            }
            
            // Set respawn location to world spawn (not arena world)
            event.setRespawnLocation(spawnLocation);
            
            // Also ensure they're teleported immediately after respawn (in case respawn location doesn't work)
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    org.bukkit.World arenaWorld = match.getArena().getWorld();
                    if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                        teleportToWorldSpawn(player);
                    }
                }
            }, 1L);
            
            // Additional check after a few ticks to catch any edge cases
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    org.bukkit.World arenaWorld = match.getArena().getWorld();
                    if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                        teleportToWorldSpawn(player);
                    }
                }
            }, 10L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof SumoMatch) {
            if (match.getState() != com.gamingoasis.minigames.framework.match.MatchState.IN_PROGRESS) {
                return;
            }

            // Get DQ height from arena config
            java.util.Map<String, Object> platformData = (java.util.Map<String, Object>) match.getArena().getCustomData("platform");
            if (platformData != null) {
                int dqY = (Integer) platformData.getOrDefault("dq_y", 0);
                
                // Check if player fell below disqualification height
                if (player.getLocation().getY() < dqY) {
                    // Reset fall distance immediately to prevent fall damage
                    player.setFallDistance(0);
                    
                    // Find winner (other player)
                    Player winner = null;
                    for (Player other : match.getOnlinePlayers()) {
                        if (!other.equals(player) && other.isOnline()) {
                            winner = other;
                            break;
                        }
                    }
                    
                    // Teleport to world spawn before ending match to prevent fall damage
                    teleportToWorldSpawn(player);
                    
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
            // Void damage will be handled by move event, but prevent damage message
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                event.setDamage(0);
                return;
            }
            
            // Disable fall damage for players being teleported
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                if (teleportingPlayers.contains(player.getUniqueId())) {
                    event.setCancelled(true);
                }
            }
        }
    }

    /**
     * Teleports a player to world spawn and resets their state
     * Similar to PillarsListener's teleportToWorldSpawn method
     */
    private void teleportToWorldSpawn(Player player) {
        // Clear all player states BEFORE teleporting
        // Clear all potion effects
        for (org.bukkit.potion.PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        
        // Extinguish fire
        player.setFireTicks(0);
        
        // Reset food and saturation
        player.setFoodLevel(20);
        player.setSaturation(20);
        
        // Reset health to max
        player.setHealth(player.getMaxHealth());
        
        // Teleport to the main server world spawn, not the sumo arena world
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfig();
        String spawnWorldName = config.getString("settings.default_spawn_world", "world");
        org.bukkit.Location spawnLocation;
        
        // Get spawn location from the main world
        org.bukkit.World worldWorld = org.bukkit.Bukkit.getWorld(spawnWorldName);
        if (worldWorld != null) {
            spawnLocation = worldWorld.getSpawnLocation();
        } else {
            // Fallback to first online world if available
            java.util.List<org.bukkit.World> worlds = org.bukkit.Bukkit.getWorlds();
            if (!worlds.isEmpty()) {
                spawnLocation = worlds.get(0).getSpawnLocation();
            } else {
                // No worlds available - use player's current world as last resort
                spawnLocation = player.getWorld().getSpawnLocation();
            }
        }
        
        // Reset fall distance to prevent accumulated fall damage from applying
        player.setFallDistance(0);
        
        // Track that player is being teleported to prevent fall damage
        teleportingPlayers.add(player.getUniqueId());
        
        player.teleport(spawnLocation);
        
        // Reset fall distance again after teleport as a safety measure
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.setFallDistance(0);
                // Ensure fire is still out
                player.setFireTicks(0);
            }
        }, 1L);
        
        // Remove teleporting flag after a brief delay
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            teleportingPlayers.remove(player.getUniqueId());
        }, 5L);
    }
}
