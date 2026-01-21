package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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
    private RoundMode activeMode;
    private BukkitTask countdownTask;
    private BukkitTask itemDistributionTask;
    private BukkitTask lavaRiseTask;
    private LavaRiser lavaRiser;
    private Map<UUID, Long> voidTeleportCooldowns = new HashMap<>();
    private Set<UUID> teleportingPlayers = new HashSet<>();
    private List<UUID> alivePlayers = new ArrayList<>();

    public PillarsMatch(Arena arena, List<Player> players, MinigamePlugin plugin, ItemPoolManager itemPoolManager) {
        super(arena, players);
        this.plugin = plugin;
        this.itemPoolManager = itemPoolManager;
        for (Player player : players) {
            this.alivePlayers.add(player.getUniqueId());
        }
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
                    String message = "§6§l" + countdown;
                    for (Player player : onlinePlayers) {
                        player.sendTitle(message, "", 0, 20, 10);
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0f, 1.0f);
                    }
                    countdown--;
                } else {
                    setState(MatchState.IN_PROGRESS);
                    startTime = System.currentTimeMillis();
                    
                    // Select random mode
                    activeMode = selectRandomMode();
                    
                    String modeName = formatModeName(activeMode);
                    for (Player player : onlinePlayers) {
                        player.sendTitle("§a§lFIGHT!", "§7Gamemode: " + modeName, 0, 40, 40);
                        player.sendMessage("§6§lPillars of Fortune §7- Gamemode: " + modeName);
                        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.0f);
                    }

                    // Apply mode-specific setup
                    applyModeEffects();
                    
                    // Start item distribution
                    startItemDistribution();
                    
                    countdownTask.cancel();
                }
            }
        }, 0L, 20L);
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
            case VOID_TELEPORT:
                return "§5Void Teleport";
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
        int startY = (Integer) arena.getCustomData().getOrDefault("dq_y", 0);
        List<Location> spawns = arena.getSpawnLocations();
        lavaRiser = new LavaRiser(arena, spawns, startY);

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
        if (item == null) {
            return;
        }

        // Try to add to inventory, drop if full
        HashMap<Integer, ItemStack> excess = player.getInventory().addItem(item);
        if (!excess.isEmpty()) {
            // Drop excess items at player location
            for (ItemStack excessItem : excess.values()) {
                player.getWorld().dropItem(player.getLocation(), excessItem);
            }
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
            player.getInventory().setItem(i, items.get(i));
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

    public boolean canVoidTeleport(Player player) {
        if (activeMode != RoundMode.VOID_TELEPORT) {
            return false;
        }

        Long lastTeleport = voidTeleportCooldowns.get(player.getUniqueId());
        if (lastTeleport == null) {
            return true;
        }

        FileConfiguration config = plugin.getConfig();
        int cooldownSeconds = config.getInt("pillars.modes.VOID_TELEPORT.cooldown_seconds", 5);
        long cooldownMs = cooldownSeconds * 1000L;
        
        return (System.currentTimeMillis() - lastTeleport) >= cooldownMs;
    }

    public void setVoidTeleportCooldown(Player player) {
        voidTeleportCooldowns.put(player.getUniqueId(), System.currentTimeMillis());
    }

    public void setTeleportingPlayer(Player player, boolean teleporting) {
        if (teleporting) {
            teleportingPlayers.add(player.getUniqueId());
        } else {
            teleportingPlayers.remove(player.getUniqueId());
        }
    }

    public boolean isTeleportingPlayer(Player player) {
        return teleportingPlayers.contains(player.getUniqueId());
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

        // Teleport players back to spawn
        if (!onlinePlayers.isEmpty()) {
            FileConfiguration config = plugin.getConfig();
            String spawnWorldName = config.getString("settings.default_spawn_world", "world");
            Location spawnLocation;
            
            if (Bukkit.getWorld(spawnWorldName) != null) {
                spawnLocation = Bukkit.getWorld(spawnWorldName).getSpawnLocation();
            } else {
                spawnLocation = onlinePlayers.get(0).getWorld().getSpawnLocation();
            }
            
            teleportPlayersToSpawn(spawnLocation);
        }

        // Notify registry to release arena and unregister match
        plugin.getMinigameRegistry().onMatchEnd(this);
    }
}
