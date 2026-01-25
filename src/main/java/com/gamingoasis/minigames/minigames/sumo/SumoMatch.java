package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SumoMatch extends BaseMatch {
    private static final int COUNTDOWN_SECONDS = 3;
    private static final int DEFAULT_SHRINK_START_DELAY = 30; // seconds
    private static final int DEFAULT_SHRINK_INTERVAL = 5; // seconds

    private final MinigamePlugin plugin;
    private final SumoMinigame sumoMinigame;
    private PlatformShrinker platformShrinker;
    private BukkitTask countdownTask;
    private BukkitTask shrinkTask;
    private final List<UUID> remainingPlayers = new ArrayList<>();

    public SumoMatch(Arena arena, List<Player> players, MinigamePlugin plugin, SumoMinigame sumoMinigame) {
        super(arena, players, 
              plugin.getExitHandler(), 
              plugin.getInventoryManager(), 
              plugin.getTeleportManager(), 
              plugin.getCountdownManager(),
              plugin.getArenaStateManager(),
              plugin);
        this.plugin = plugin;
        this.sumoMinigame = sumoMinigame;
        for (Player p : players) {
            remainingPlayers.add(p.getUniqueId());
        }
    }

    public List<Player> getRemainingPlayers() {
        List<Player> alive = new ArrayList<>();
        for (UUID uuid : remainingPlayers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                alive.add(player);
            }
        }
        return alive;
    }

    public boolean isInRemaining(Player player) {
        return remainingPlayers.contains(player.getUniqueId());
    }

    /**
     * Eliminates a player (knocked off). Shows defeat immediately.
     * Ends match only when at most one player remains.
     *
     * @param player The eliminated player
     * @return true if the match ended, false if match continues
     */
    public boolean eliminatePlayer(Player player) {
        if (!remainingPlayers.contains(player.getUniqueId())) {
            return false;
        }
        remainingPlayers.remove(player.getUniqueId());
        showDefeatToPlayer(player);

        List<Player> remaining = getRemainingPlayers();
        if (remaining.size() == 1) {
            end(remaining.get(0));
            return true;
        }
        if (remaining.isEmpty()) {
            end(null);
            return true;
        }
        return false;
    }

    @Override
    protected void onStart() {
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
    protected void onEnd(Player winner) {
        // Cancel tasks
        if (countdownTask != null) {
            countdownTask.cancel();
        }
        if (shrinkTask != null) {
            shrinkTask.cancel();
        }

        // Send end messages and exit players (using framework helper)
        sendEndMessagesAndExit(winner);

        // Delay notification to ensure arena restoration completes
        // BaseMatch handles arena restoration and registry notification
        // We just need to notify SumoMinigame that arena is available
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sumoMinigame != null) {
                sumoMinigame.onArenaAvailable(arena.getName());
            }
        }, 15L); // Match BaseMatch delay
    }

    public PlatformShrinker getPlatformShrinker() {
        return platformShrinker;
    }
}
