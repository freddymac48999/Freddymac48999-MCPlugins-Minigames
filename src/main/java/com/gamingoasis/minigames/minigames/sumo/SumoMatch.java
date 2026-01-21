package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;
import java.util.Map;

public class SumoMatch extends BaseMatch {
    private static final int COUNTDOWN_SECONDS = 3;
    private static final int DEFAULT_SHRINK_START_DELAY = 30; // seconds
    private static final int DEFAULT_SHRINK_INTERVAL = 5; // seconds

    private final MinigamePlugin plugin;
    private final SumoMinigame sumoMinigame;
    private PlatformShrinker platformShrinker;
    private BukkitTask countdownTask;
    private BukkitTask shrinkTask;

    public SumoMatch(Arena arena, List<Player> players, MinigamePlugin plugin, SumoMinigame sumoMinigame) {
        super(arena, players);
        this.plugin = plugin;
        this.sumoMinigame = sumoMinigame;
    }

    @Override
    public void start() {
        setState(MatchState.STARTING);

        // Teleport players to spawns
        teleportPlayersToSpawns();

        // Start countdown
        startCountdown();
    }

    private void startCountdown() {
        List<Player> onlinePlayers = getOnlinePlayers();
        
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int countdown = COUNTDOWN_SECONDS;

            @Override
            public void run() {
                if (countdown > 0) {
                    // Send countdown message and sound
                    String message = "§6§l" + countdown;
                    for (Player player : onlinePlayers) {
                        player.sendTitle(message, "", 0, 20, 10);
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.0f);
                    }
                    countdown--;
                } else {
                    // Start the match
                    setState(MatchState.IN_PROGRESS);
                    startTime = System.currentTimeMillis();
                    
                    for (Player player : onlinePlayers) {
                        player.sendTitle("§a§lFIGHT!", "", 0, 20, 20);
                        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.0f);
                    }

                    // Start platform shrinking after delay
                    startPlatformShrinking();
                    
                    countdownTask.cancel();
                }
            }
        }, 0L, 20L); // Every second
    }

    private void startPlatformShrinking() {
        // Get platform data from arena
        Map<String, Object> platformData = (Map<String, Object>) arena.getCustomData("platform");
        if (platformData == null) {
            plugin.getLogger().warning("No platform data found for arena " + arena.getName() + " - platform shrinking disabled");
            return; // No platform data, skip shrinking
        }

        // Get config values
        FileConfiguration config = plugin.getConfig();
        int shrinkStartDelaySeconds = config.getInt("sumo.shrink_start_delay", DEFAULT_SHRINK_START_DELAY);
        int shrinkIntervalSeconds = config.getInt("sumo.shrink_interval", DEFAULT_SHRINK_INTERVAL);
        long shrinkStartDelayTicks = shrinkStartDelaySeconds * 20L;
        long shrinkIntervalTicks = shrinkIntervalSeconds * 20L;

        platformShrinker = new PlatformShrinker(arena, platformData);
        plugin.getLogger().info("Platform shrinking will start in " + shrinkStartDelaySeconds + " seconds for arena " + arena.getName());
        
        // Schedule shrinking start message
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (getState() == MatchState.IN_PROGRESS) {
                List<Player> onlinePlayers = getOnlinePlayers();
                for (Player player : onlinePlayers) {
                    player.sendTitle("§c§lPLATFORM SHRINKING!", "§7The ground is disappearing!", 0, 40, 20);
                    player.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.0f, 0.8f);
                }
            }
        }, shrinkStartDelayTicks);
        
        // Start shrinking after delay
        shrinkTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (getState() == MatchState.IN_PROGRESS) {
                plugin.getLogger().info("Shrinking platform (iteration " + platformShrinker.getShrinkIteration() + ")");
                platformShrinker.shrinkPlatform();
            } else {
                if (shrinkTask != null) {
                    shrinkTask.cancel();
                }
            }
        }, shrinkStartDelayTicks, shrinkIntervalTicks);
    }

    @Override
    public void end(Player winner) {
        if (getState() == MatchState.ENDING) {
            return; // Already ending
        }

        setState(MatchState.ENDING);

        // Cancel tasks
        if (countdownTask != null) {
            countdownTask.cancel();
        }
        if (shrinkTask != null) {
            shrinkTask.cancel();
        }

        // Send end messages
        List<Player> onlinePlayers = getOnlinePlayers();
        if (winner != null) {
            for (Player player : onlinePlayers) {
                if (player.equals(winner)) {
                    player.sendTitle("§a§lVICTORY!", "§7You won the match!", 0, 60, 20);
                } else {
                    player.sendTitle("§c§lDEFEAT", "§7Better luck next time!", 0, 60, 20);
                }
            }
        }

        // Restore platform before teleporting players
        if (platformShrinker != null) {
            plugin.getLogger().info("Restoring platform for arena " + arena.getName());
            platformShrinker.restorePlatform();
        }

        // Teleport players back to spawn
        if (!onlinePlayers.isEmpty()) {
            // Reset all player states before teleporting
            for (Player player : onlinePlayers) {
                // Clear all potion effects
                for (org.bukkit.potion.PotionEffect effect : player.getActivePotionEffects()) {
                    player.removePotionEffect(effect.getType());
                }
                
                // Extinguish fire
                player.setFireTicks(0);
                
                // Reset food and saturation
                player.setFoodLevel(20);
                player.setSaturation(20);
                player.setExhaustion(0);
                
                // Reset health to max
                player.setHealth(player.getMaxHealth());
                
                // Reset fall distance to prevent fall damage
                player.setFallDistance(0);
            }
            
            FileConfiguration config = plugin.getConfig();
            String spawnWorldName = config.getString("settings.default_spawn_world", "world");
            Location spawnLocation;
            
            if (Bukkit.getWorld(spawnWorldName) != null) {
                spawnLocation = Bukkit.getWorld(spawnWorldName).getSpawnLocation();
            } else {
                // Fallback to first online player's world if default spawn world doesn't exist
                spawnLocation = onlinePlayers.get(0).getWorld().getSpawnLocation();
            }
            
            teleportPlayersToSpawn(spawnLocation);
            
            // Reset fall distance and ensure fire is out again after teleport as a safety measure
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (Player player : onlinePlayers) {
                    if (player.isOnline()) {
                        player.setFallDistance(0);
                        player.setFireTicks(0);
                        // Ensure health is still max
                        if (player.getHealth() < player.getMaxHealth()) {
                            player.setHealth(player.getMaxHealth());
                        }
                    }
                }
            }, 1L);
        }

        // Delay notification to ensure arena is fully released
        // Notify registry to release arena and unregister match
        plugin.getMinigameRegistry().onMatchEnd(this);
        
        // Notify SumoMinigame that arena is available to trigger queue check
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sumoMinigame != null) {
                sumoMinigame.onArenaAvailable(arena.getName());
            }
        }, 5L); // Small delay to ensure arena is released
    }

    public PlatformShrinker getPlatformShrinker() {
        return platformShrinker;
    }
}
