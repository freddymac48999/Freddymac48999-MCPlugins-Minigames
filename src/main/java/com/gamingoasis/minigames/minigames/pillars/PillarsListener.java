package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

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
            
            // This should rarely fire now since we intercept death in onEntityDamage
            // Keep as a fallback safety net in case something slips through
            
            // Check if player was already eliminated (from damage interception)
            if (!pillarsMatch.isAlive(player)) {
                // Already handled by damage interception, just ensure cleanup
                event.setKeepInventory(true);
                event.setKeepLevel(true);
                event.getDrops().clear();
                
                // Ensure they're teleported if they somehow still got here
                org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                    if (player.isOnline()) {
                        org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
                        if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                            teleportToWorldSpawn(player);
                            player.spigot().respawn();
                        }
                    }
                });
                return;
            }
            
            // Fallback: If death event still fires (shouldn't happen), handle it
            event.setKeepInventory(true);
            event.setKeepLevel(true);
            event.getDrops().clear();
            
            // Reset fall distance immediately to prevent any fall damage from accumulating
            player.setFallDistance(0);
            
            // Eliminate player
            pillarsMatch.eliminatePlayer(player);
            
            // Set up continuous monitoring to ensure player leaves arena world
            org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
            
            // Teleport to world spawn immediately (no delay to avoid death screen)
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (!pillarsMatch.isAlive(player) && player.isOnline()) {
                    teleportToWorldSpawn(player);
                    // Force respawn to skip death screen
                    player.spigot().respawn();
                }
            });
            
            // Additional check after respawn completes - ensure they're not in arena world
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!pillarsMatch.isAlive(player) && player.isOnline() && arenaWorld != null) {
                    if (player.getWorld().equals(arenaWorld)) {
                        teleportToWorldSpawn(player);
                    }
                }
            }, 5L);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            // If player is eliminated, respawn them at world spawn
            if (!pillarsMatch.isAlive(player)) {
                // Clear pillars items and restore original inventory
                player.getInventory().clear();
                player.getInventory().setArmorContents(null);
                pillarsMatch.restorePlayerInventory(player);
                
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
                    // Fallback to first online world
                    spawnLocation = org.bukkit.Bukkit.getWorlds().get(0).getSpawnLocation();
                }
                
                // CRITICAL: Set respawn location to world spawn (not arena world)
                event.setRespawnLocation(spawnLocation);
                
                // Also ensure they're teleported immediately after respawn (in case respawn location doesn't work)
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!pillarsMatch.isAlive(player) && player.isOnline()) {
                        org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
                        if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                            teleportToWorldSpawn(player);
                        }
                    }
                }, 1L);
                
                // Additional check after a few ticks to catch any edge cases
                org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (!pillarsMatch.isAlive(player) && player.isOnline()) {
                        org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
                        if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                            teleportToWorldSpawn(player);
                        }
                    }
                }, 10L);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            // If player is eliminated, teleport them to world spawn if they're still in the arena world
            if (!pillarsMatch.isAlive(player)) {
                org.bukkit.World arenaWorld = pillarsMatch.getArena().getWorld();
                if (arenaWorld != null && player.getWorld().equals(arenaWorld)) {
                    teleportToWorldSpawn(player);
                }
                return;
            }
            
            if (pillarsMatch.getState() != com.gamingoasis.minigames.framework.match.MatchState.IN_PROGRESS) {
                return;
            }

            // Get dq_y from arena
            Object dqYObj = match.getArena().getCustomData("dq_y");
            int dqY = (dqYObj != null) ? (Integer) dqYObj : 0;

            double playerY = player.getLocation().getY();

            // Handle void fall - eliminate player
            if (playerY < dqY) {
                // Normal elimination - eliminate first, then teleport to prevent fall damage
                pillarsMatch.eliminatePlayer(player);
                teleportToWorldSpawn(player);
            }
        }
    }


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
        
        // Teleport to the main server world "world" spawn, not the pillars arena world
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfig();
        String spawnWorldName = config.getString("settings.default_spawn_world", "world");
        org.bukkit.Location spawnLocation;
        
        // Get spawn location from the "world" world (main server world)
        org.bukkit.World worldWorld = org.bukkit.Bukkit.getWorld(spawnWorldName);
        if (worldWorld != null) {
            spawnLocation = worldWorld.getSpawnLocation();
        } else {
            // Fallback to first online world if "world" doesn't exist
            spawnLocation = org.bukkit.Bukkit.getWorlds().get(0).getSpawnLocation();
        }
        
        // Clear items acquired from pillars match (keep original inventory)
        // We'll restore the saved inventory after clearing pillars items
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        
        // Reset fall distance to prevent accumulated fall damage from applying
        player.setFallDistance(0);
        
        // Track that player is being teleported to prevent fall damage
        BaseMatch match = matchManager.getMatch(player);
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            pillarsMatch.setTeleportingPlayer(player, true);
            
            // Restore player's original inventory
            pillarsMatch.restorePlayerInventory(player);
        }
        
        player.teleport(spawnLocation);
        
        // Reset fall distance again after teleport as a safety measure
        org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.setFallDistance(0);
                // Ensure fire is still out
                player.setFireTicks(0);
            }
        }, 1L);
        
        // Re-enable fall damage check after a brief delay (but keep protection for eliminated players)
        if (match instanceof PillarsMatch) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(plugin, () -> {
                ((PillarsMatch) match).setTeleportingPlayer(player, false);
            }, 5L);
        }
    }

    // No restrictions on block breaking/placing in Pillars matches

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onEntityDamage(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getEntity();
        BaseMatch match = matchManager.getMatch(player);
        
        if (match instanceof PillarsMatch) {
            PillarsMatch pillarsMatch = (PillarsMatch) match;
            
            // Check if this damage would kill the player
            double finalHealth = player.getHealth() - event.getFinalDamage();
            if (finalHealth <= 0 && pillarsMatch.isAlive(player)) {
                // Intercept death - prevent death screen from appearing
                event.setCancelled(true);
                
                // Eliminate player before teleporting
                pillarsMatch.eliminatePlayer(player);
                
                // Immediately teleport and reset state (synchronously to prevent death screen)
                teleportToWorldSpawn(player);
                
                // Force respawn to ensure no death screen appears
                player.spigot().respawn();
                
                return; // Don't process further damage logic
            }
            
            // Void damage will be handled by move event for elimination check
            if (event.getCause() == EntityDamageEvent.DamageCause.VOID) {
                // Set damage to 0 to prevent void kill message, but player will be eliminated by move event
                event.setDamage(0);
                return;
            }
            
            // Disable fall damage for eliminated players or players being teleported
            if (event.getCause() == EntityDamageEvent.DamageCause.FALL) {
                if (!pillarsMatch.isAlive(player) || pillarsMatch.isTeleportingPlayer(player)) {
                    event.setCancelled(true);
                }
            }
            
            // All other damage types are fully allowed (non-fatal damage)
        }
    }
}
