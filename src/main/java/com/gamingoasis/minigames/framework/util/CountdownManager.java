package com.gamingoasis.minigames.framework.util;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.List;

/**
 * Reusable countdown system for match starts
 */
public class CountdownManager {
    private final Plugin plugin;
    
    public CountdownManager(Plugin plugin) {
        this.plugin = plugin;
    }
    
    /**
     * Starts a countdown for players
     * 
     * @param players The players to show countdown to
     * @param seconds The number of seconds to countdown
     * @param onComplete Runnable to execute when countdown completes
     * @return The BukkitTask for the countdown (can be cancelled)
     */
    public BukkitTask startCountdown(List<Player> players, int seconds, Runnable onComplete) {
        final BukkitTask[] taskRef = new BukkitTask[1];
        taskRef[0] = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int countdown = seconds;
            
            @Override
            public void run() {
                if (countdown > 0) {
                    // Send countdown message and sound
                    String message = "§6§l" + countdown;
                    for (Player player : players) {
                        if (player != null && player.isOnline()) {
                            player.sendTitle(message, "", 0, 20, 10);
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.0f);
                        }
                    }
                    countdown--;
                } else {
                    // Countdown complete
                    for (Player player : players) {
                        if (player != null && player.isOnline()) {
                            player.sendTitle("§a§lFIGHT!", "", 0, 20, 20);
                            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.0f);
                        }
                    }
                    
                    // Execute completion callback
                    if (onComplete != null) {
                        onComplete.run();
                    }
                    
                    // Cancel the task to prevent infinite loop
                    if (taskRef[0] != null) {
                        taskRef[0].cancel();
                    }
                }
            }
        }, 0L, 20L); // Every second
        return taskRef[0];
    }
    
    /**
     * Starts a countdown with custom fight message
     * 
     * @param players The players to show countdown to
     * @param seconds The number of seconds to countdown
     * @param fightMessage The message to show when countdown completes (can be null for default)
     * @param fightSubtitle The subtitle to show when countdown completes (can be null)
     * @param onComplete Runnable to execute when countdown completes
     * @return The BukkitTask for the countdown (can be cancelled)
     */
    public BukkitTask startCountdown(List<Player> players, int seconds, String fightMessage, String fightSubtitle, Runnable onComplete) {
        final BukkitTask[] taskRef = new BukkitTask[1];
        taskRef[0] = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            private int countdown = seconds;
            
            @Override
            public void run() {
                if (countdown > 0) {
                    // Send countdown message and sound
                    String message = "§6§l" + countdown;
                    for (Player player : players) {
                        if (player != null && player.isOnline()) {
                            player.sendTitle(message, "", 0, 20, 10);
                            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.0f);
                        }
                    }
                    countdown--;
                } else {
                    // Countdown complete
                    String finalMessage = fightMessage != null ? fightMessage : "§a§lFIGHT!";
                    String finalSubtitle = fightSubtitle != null ? fightSubtitle : "";
                    
                    for (Player player : players) {
                        if (player != null && player.isOnline()) {
                            player.sendTitle(finalMessage, finalSubtitle, 0, 40, 40);
                            player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.0f);
                        }
                    }
                    
                    // Execute completion callback
                    if (onComplete != null) {
                        onComplete.run();
                    }
                    
                    // Cancel the task to prevent infinite loop
                    if (taskRef[0] != null) {
                        taskRef[0].cancel();
                    }
                }
            }
        }, 0L, 20L); // Every second
        return taskRef[0];
    }
}
