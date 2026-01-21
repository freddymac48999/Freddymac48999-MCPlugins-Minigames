package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.Bukkit;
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
        super(arena, players, 
              plugin.getExitHandler(), 
              plugin.getInventoryManager(), 
              plugin.getTeleportManager(), 
              plugin.getCountdownManager());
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
        
        countdownTask = countdownManager.startCountdown(onlinePlayers, COUNTDOWN_SECONDS, () -> {
            // Countdown complete - start the match
            setState(MatchState.IN_PROGRESS);
            startTime = System.currentTimeMillis();
            
            // Start platform shrinking after delay
            startPlatformShrinking();
        });
    }

    private void startPlatformShrinking() {
        // Get platform data from arena
        @SuppressWarnings("unchecked")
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

        // Send end messages and exit players (using framework helper)
        sendEndMessagesAndExit(winner);

        // Note: Platform restoration removed - each arena has its own world, no need to restore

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
