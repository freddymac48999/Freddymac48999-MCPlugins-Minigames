package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import com.gamingoasis.minigames.framework.util.ExitHandler;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.*;

public class PillarsMatch extends BaseMatch {
    private static final int COUNTDOWN_SECONDS = 3;

    private final MinigamePlugin plugin;
    private final ItemPoolManager itemPoolManager;
    private final PillarsMinigame pillarsMinigame;
    private RoundMode activeMode;
    private BukkitTask countdownTask;
    private BukkitTask itemDistributionTask;
    private BukkitTask lavaRiseTask;
    private LavaRiser lavaRiser;
    private List<UUID> alivePlayers = new ArrayList<>();
    private double originalBorderSize;
    private org.bukkit.Location originalBorderCenter;
    private org.bukkit.Difficulty originalDifficulty;

    public PillarsMatch(Arena arena, List<Player> players, MinigamePlugin plugin, ItemPoolManager itemPoolManager, PillarsMinigame pillarsMinigame) {
        super(arena, players, 
              plugin.getExitHandler(), 
              plugin.getInventoryManager(), 
              plugin.getTeleportManager(), 
              plugin.getCountdownManager());
        this.plugin = plugin;
        this.itemPoolManager = itemPoolManager;
        this.pillarsMinigame = pillarsMinigame;
        for (Player player : players) {
            this.alivePlayers.add(player.getUniqueId());
        }
    }

    @Override
    public void start() {
        setState(MatchState.STARTING);

        // Save arena state on first match if not already saved (synchronously so restore can use it)
        if (!ArenaStateManager.hasSavedState(arena)) {
            ArenaStateManager.saveArenaState(arena, plugin, false);
        }

        // Restore arena state before match starts
        ArenaStateManager.restoreArenaState(arena, plugin);

        // Save original world border state
        org.bukkit.World world = arena.getWorld();
        org.bukkit.WorldBorder border = world.getWorldBorder();
        originalBorderSize = border.getSize();
        originalBorderCenter = border.getCenter().clone();

        // Save original difficulty and set to NORMAL (allows damage and hunger)
        originalDifficulty = world.getDifficulty();
        world.setDifficulty(org.bukkit.Difficulty.NORMAL);

        // Set world border around arena
        setWorldBorder();

        // Clear inventories and teleport players to spawns (uses InventoryManager and TeleportManager)
        teleportPlayersToSpawns();

        // Start countdown
        startCountdown();
    }
    

    private void setWorldBorder() {
        ArenaBounds bounds = ArenaBounds.fromCustomData(arena.getCustomData());
        if (bounds == null) {
            return;
        }

        org.bukkit.World world = arena.getWorld();
        org.bukkit.WorldBorder border = world.getWorldBorder();
        
        // Center at arena center
        border.setCenter(bounds.getCenterX(), bounds.getCenterZ());
        
        // Size: larger dimension + 20 blocks (10 blocks buffer each side)
        double size = bounds.getLargerDimension() + 20;
        border.setSize(size);
    }

    private void startCountdown() {
        List<Player> onlinePlayers = getOnlinePlayers();
        
        // Select random mode before countdown (so we can show it in fight message)
        activeMode = selectRandomMode();
        String modeName = formatModeName(activeMode);
        
        countdownTask = countdownManager.startCountdown(
            onlinePlayers, 
            COUNTDOWN_SECONDS, 
            "§a§lFIGHT!", 
            "§7Gamemode: " + modeName,
            () -> {
                // Countdown complete - start the match
                setState(MatchState.IN_PROGRESS);
                startTime = System.currentTimeMillis();
                
                // Send mode message to players
                for (Player player : onlinePlayers) {
                    player.sendMessage("§6§lPillars of Fortune §7- Gamemode: " + modeName);
                }

                // Apply mode-specific setup
                applyModeEffects();
                
                // Start item distribution
                startItemDistribution();
            }
        );
    }

    private RoundMode selectRandomMode() {
        FileConfiguration config = plugin.getConfig();
        Map<RoundMode, Integer> weights = new HashMap<>();
        int totalWeight = 0;

        for (RoundMode mode : RoundMode.values()) {
            String path = "pillars.modes." + mode.name();
            boolean enabled = config.getBoolean(path + ".enabled", true);
            if (enabled) {
                int weight = config.getInt(path + ".weight", 1);
                weights.put(mode, weight);
                totalWeight += weight;
            }
        }

        if (totalWeight == 0) {
            return RoundMode.NORMAL; // Default fallback
        }

        int random = new Random().nextInt(totalWeight);
        int current = 0;

        for (Map.Entry<RoundMode, Integer> entry : weights.entrySet()) {
            current += entry.getValue();
            if (random < current) {
                return entry.getKey();
            }
        }

        return RoundMode.NORMAL;
    }

    private String formatModeName(RoundMode mode) {
        switch (mode) {
            case NORMAL:
                return "§eNormal";
            case RISING_LAVA:
                return "§cRising Lava";
            case LOW_GRAVITY:
                return "§bLow Gravity";
            case SHUFFLE:
                return "§6Shuffle";
            default:
                return mode.name();
        }
    }

    private void applyModeEffects() {
        switch (activeMode) {
            case LOW_GRAVITY:
                for (Player player : getOnlinePlayers()) {
                    if (alivePlayers.contains(player.getUniqueId())) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP, Integer.MAX_VALUE, 3, false, false));
                    }
                }
                break;
            case RISING_LAVA:
                startLavaRising();
                break;
        }
    }

    private void startItemDistribution() {
        FileConfiguration config = plugin.getConfig();
        
        // Use different intervals for SHUFFLE mode vs normal mode
        int intervalSeconds;
        if (activeMode == RoundMode.SHUFFLE) {
            intervalSeconds = config.getInt("pillars.shuffle_interval", 10);
        } else {
            intervalSeconds = config.getInt("pillars.item_interval", 5);
        }
        long intervalTicks = intervalSeconds * 20L;

        itemDistributionTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (getState() != MatchState.IN_PROGRESS) {
                if (itemDistributionTask != null) {
                    itemDistributionTask.cancel();
                }
                return;
            }

            distributeItems();
        }, intervalTicks, intervalTicks);
    }

    private void startLavaRising() {
        FileConfiguration config = plugin.getConfig();
        int riseIntervalSeconds = config.getInt("pillars.modes.RISING_LAVA.rise_interval", 3);
        long riseIntervalTicks = riseIntervalSeconds * 20L;

        // Initialize lava riser starting FROM the DQ height
        @SuppressWarnings("unchecked")
        int startY = (Integer) arena.getCustomData().getOrDefault("dq_y", 0);
        ArenaBounds bounds = ArenaBounds.fromCustomData(arena.getCustomData());
        if (bounds == null) {
            plugin.getLogger().warning("No arena bounds found for arena " + arena.getName() + " - lava rising disabled");
            return;
        }
        lavaRiser = new LavaRiser(arena, bounds, startY);

        lavaRiseTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (getState() != MatchState.IN_PROGRESS) {
                if (lavaRiseTask != null) {
                    lavaRiseTask.cancel();
                }
                return;
            }

            if (lavaRiser != null) {
                lavaRiser.rise();
            }
        }, riseIntervalTicks, riseIntervalTicks);
    }

    private void distributeItems() {
        List<Player> alive = getAlivePlayers();
        
        if (alive.size() <= 1) {
            // Game should end, this will be handled by elimination checks
            return;
        }

        for (Player player : alive) {
            if (activeMode == RoundMode.SHUFFLE) {
                shuffleInventory(player);
            } else {
                giveItem(player);
            }
        }
    }

    private void giveItem(Player player) {
        ItemStack item = itemPoolManager.getRandomItem();
        if (item == null || item.getType() == Material.AIR) {
            // Invalid item, skip this distribution
            return;
        }

        try {
            // Validate item is still valid before giving
            if (item.getType() == null || item.getAmount() <= 0) {
                return;
            }

            // Try to add to inventory, drop if full
            HashMap<Integer, ItemStack> excess = player.getInventory().addItem(item);
            if (!excess.isEmpty()) {
                // Drop excess items at player location
                for (ItemStack excessItem : excess.values()) {
                    if (excessItem != null && excessItem.getType() != Material.AIR) {
                        player.getWorld().dropItem(player.getLocation(), excessItem);
                    }
                }
            }
        } catch (Exception e) {
            // If item can't be given for any reason, just skip it and continue
            plugin.getLogger().fine("Could not give item to player " + player.getName() + ": " + e.getMessage());
        }
    }

    private void shuffleInventory(Player player) {
        // Clear hotbar (slots 0-8)
        for (int i = 0; i < 9; i++) {
            player.getInventory().setItem(i, null);
        }

        // Fill hotbar with random items
        List<ItemStack> items = itemPoolManager.getRandomItems(9);
        for (int i = 0; i < Math.min(items.size(), 9); i++) {
            ItemStack item = items.get(i);
            // Validate item before setting it
            if (item != null && item.getType() != null && item.getType() != Material.AIR && item.getAmount() > 0) {
                try {
                    player.getInventory().setItem(i, item);
                } catch (Exception e) {
                    // If item can't be set for any reason, skip this slot
                    plugin.getLogger().fine("Could not set item in slot " + i + " for player " + player.getName() + ": " + e.getMessage());
                }
            }
        }
    }

    public void eliminatePlayer(Player player) {
        if (!alivePlayers.contains(player.getUniqueId())) {
            return; // Already eliminated
        }

        alivePlayers.remove(player.getUniqueId());

        // Remove effects
        player.removePotionEffect(PotionEffectType.JUMP);

        // Check for winner
        List<Player> remaining = getAlivePlayers();
        if (remaining.size() == 1) {
            end(remaining.get(0));
        } else if (remaining.isEmpty()) {
            end(null);
        }
    }

    public List<Player> getAlivePlayers() {
        List<Player> alive = new ArrayList<>();
        for (UUID uuid : alivePlayers) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                alive.add(player);
            }
        }
        return alive;
    }

    public boolean isAlive(Player player) {
        return alivePlayers.contains(player.getUniqueId());
    }

    public RoundMode getActiveMode() {
        return activeMode;
    }

    public void setLavaRiser(LavaRiser lavaRiser) {
        this.lavaRiser = lavaRiser;
    }

    public void setLavaRiseTask(BukkitTask task) {
        this.lavaRiseTask = task;
    }

    @Override
    public void end(Player winner) {
        if (getState() == MatchState.ENDING) {
            return;
        }

        setState(MatchState.ENDING);

        // Cancel all tasks
        if (countdownTask != null) {
            countdownTask.cancel();
        }
        if (itemDistributionTask != null) {
            itemDistributionTask.cancel();
        }
        if (lavaRiseTask != null) {
            lavaRiseTask.cancel();
        }

        // Clean up mode-specific effects
        for (Player player : getOnlinePlayers()) {
            player.removePotionEffect(PotionEffectType.JUMP);
        }

        // Clean up lava if present
        if (lavaRiser != null) {
            lavaRiser.cleanup();
        }

        // Restore original world border
        restoreWorldBorder();

        // Send end messages and exit players (using framework helper)
        sendEndMessagesAndExit(winner);

        // Delay world reset to ensure all delayed teleport checks complete
        // Longest delay in PillarsListener is 10 ticks, so wait 15 ticks to be safe
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            // Restore arena world state after all player teleport checks have completed
            ArenaStateManager.restoreArenaState(arena, plugin);
            
            // Notify registry to release arena and unregister match
            plugin.getMinigameRegistry().onMatchEnd(this);
            
            // Notify PillarsMinigame that arena is available to trigger queue check
            if (pillarsMinigame != null) {
                pillarsMinigame.onArenaAvailable(arena.getName());
            }
        }, 15L);
    }

    private void restoreWorldBorder() {
        org.bukkit.World world = arena.getWorld();
        if (world == null) {
            return;
        }

        org.bukkit.WorldBorder border = world.getWorldBorder();
        if (originalBorderCenter != null) {
            border.setCenter(originalBorderCenter);
        }
        border.setSize(originalBorderSize);
        
        // Restore original difficulty
        if (originalDifficulty != null) {
            world.setDifficulty(originalDifficulty);
        }
    }
}
