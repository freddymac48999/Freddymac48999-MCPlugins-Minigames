package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchState;
import org.bukkit.Bukkit;
import org.bukkit.Location;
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
    private final WorldManager worldManager;
    private final PillarSpawnGenerator spawnGenerator;
    private final List<Player> alivePlayers;
    private final Map<UUID, Location> playerPillarSpawns;
    private final Map<UUID, Long> voidTeleportCooldowns;
    
    private RoundMode activeMode;
    private PillarBuilder pillarBuilder;
    private LavaRiser lavaRiser;
    private BukkitTask countdownTask;
    private BukkitTask itemDistributionTask;
    private BukkitTask lavaRiseTask;
    
    private int itemIntervalSeconds;
    private int voidY;
    private int pillarHeight;
    private double radius;
    private Location center;
    private Location lobbySpawn;
    private Location spectatorSpawn;
    private List<Location> generatedPillarSpawns;

    public PillarsMatch(Arena arena, List<Player> players, MinigamePlugin plugin, ItemPoolManager itemPoolManager, WorldManager worldManager) {
        super(arena, players);
        this.plugin = plugin;
        this.itemPoolManager = itemPoolManager;
        this.worldManager = worldManager;
        this.spawnGenerator = new PillarSpawnGenerator();
        this.alivePlayers = new ArrayList<>(players);
        this.playerPillarSpawns = new HashMap<>();
        this.voidTeleportCooldowns = new HashMap<>();
        this.generatedPillarSpawns = new ArrayList<>();
        
        // Load arena-specific config
        loadArenaConfig();
    }

    private void loadArenaConfig() {
        FileConfiguration config = plugin.getConfig();
        
        itemIntervalSeconds = config.getInt("pillars.item_interval", 5);
        pillarHeight = config.getInt("pillars.default_pillar_height", 10);
        
        // Load template settings
        @SuppressWarnings("unchecked")
        Map<String, Object> template = (Map<String, Object>) arena.getCustomData().get("template");
        if (template != null) {
            center = (Location) template.get("center");
            if (center == null) {
                center = new Location(arena.getWorld(), 0, 80, 0);
            }
            radius = ((Number) template.getOrDefault("radius", 20.0)).doubleValue();
            voidY = ((Number) template.getOrDefault("void_y", 0)).intValue();
            
            Integer customPillarHeight = (Integer) template.get("pillar_height");
            if (customPillarHeight != null && customPillarHeight > 0) {
                pillarHeight = customPillarHeight;
            }
        } else {
            // Fallback to defaults
            center = new Location(arena.getWorld(), 0, 80, 0);
            radius = 20.0;
            voidY = 0;
        }
        
        // Store void_y in arena customData for easy access by listeners
        arena.setCustomData("void_y", voidY);
        
        lobbySpawn = (Location) arena.getCustomData().get("lobby_spawn");
        spectatorSpawn = (Location) arena.getCustomData().get("spectator_spawn");
    }

    @Override
    public void start() {
        setState(MatchState.STARTING);

        // Reset world to clean state
        worldManager.resetWorld(arena.getWorld());

        // Generate pillar spawns procedurally
        generatePillarSpawns();

        // Create pillars at generated positions
        createPillars();

        // Assign each player to their pillar spawn
        assignPillarSpawns();

        // Teleport players to their pillars
        teleportPlayersToPillars();

        // Start countdown
        startCountdown();
    }

    private void generatePillarSpawns() {
        int requiredPlayers = ((Number) arena.getCustomData().getOrDefault("required_players", 2)).intValue();
        
        // Generate spawns in a circle
        generatedPillarSpawns = spawnGenerator.generateSpawns(center, radius, requiredPlayers, arena.getWorld());
        
        // Add to arena spawn locations for framework compatibility
        for (Location spawn : generatedPillarSpawns) {
            arena.addSpawnLocation(spawn);
        }
    }

    private void createPillars() {
        if (generatedPillarSpawns == null || generatedPillarSpawns.isEmpty()) {
            plugin.getLogger().warning("No pillar spawns generated for arena " + arena.getName());
            return;
        }

        pillarBuilder = new PillarBuilder(arena.getWorld());
        pillarBuilder.createPillars(generatedPillarSpawns, voidY, pillarHeight);
    }

    private void assignPillarSpawns() {
        if (generatedPillarSpawns == null || generatedPillarSpawns.isEmpty()) {
            return;
        }

        List<Player> onlinePlayers = getOnlinePlayers();
        for (int i = 0; i < onlinePlayers.size() && i < generatedPillarSpawns.size(); i++) {
            Player player = onlinePlayers.get(i);
            Location spawn = generatedPillarSpawns.get(i);
            playerPillarSpawns.put(player.getUniqueId(), spawn);
        }
    }

    private void teleportPlayersToPillars() {
        List<Player> onlinePlayers = getOnlinePlayers();
        for (Player player : onlinePlayers) {
            Location spawn = playerPillarSpawns.get(player.getUniqueId());
            if (spawn != null) {
                player.teleport(spawn);
                player.setHealth(player.getMaxHealth());
                player.setFoodLevel(20);
                player.setSaturation(20.0f);
                player.setExhaustion(0.0f);
                player.getInventory().clear();
            }
        }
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
                    // Select mode and start match
                    selectMode();
                    setState(MatchState.IN_PROGRESS);
                    startTime = System.currentTimeMillis();
                    
                    String modeName = getModeDisplayName(activeMode);
                    for (Player player : onlinePlayers) {
                        player.sendTitle("§a§lFIGHT!", "§7Mode: §e" + modeName, 0, 20, 20);
                        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 1.0f, 1.0f);
                    }

                    // Start mode-specific mechanics
                    startModeMechanics();
                    
                    // Start item distribution
                    startItemDistribution();
                    
                    countdownTask.cancel();
                }
            }
        }, 0L, 20L); // Every second
    }

    private void selectMode() {
        FileConfiguration config = plugin.getConfig();
        List<RoundMode> enabledModes = new ArrayList<>();
        List<Integer> weights = new ArrayList<>();
        
        for (RoundMode mode : RoundMode.values()) {
            String modePath = "pillars.modes." + mode.name();
            if (config.getBoolean(modePath + ".enabled", true)) {
                int weight = config.getInt(modePath + ".weight", 1);
                if (weight > 0) {
                    enabledModes.add(mode);
                    weights.add(weight);
                }
            }
        }
        
        if (enabledModes.isEmpty()) {
            activeMode = RoundMode.NORMAL;
            return;
        }
        
        // Weighted random selection
        int totalWeight = weights.stream().mapToInt(Integer::intValue).sum();
        int random = new Random().nextInt(totalWeight);
        
        int currentWeight = 0;
        for (int i = 0; i < enabledModes.size(); i++) {
            currentWeight += weights.get(i);
            if (random < currentWeight) {
                activeMode = enabledModes.get(i);
                return;
            }
        }
        
        activeMode = enabledModes.get(0); // Fallback
    }

    private String getModeDisplayName(RoundMode mode) {
        switch (mode) {
            case NORMAL: return "Normal";
            case RISING_LAVA: return "Rising Lava";
            case VOID_TELEPORT: return "Void Teleport";
            case LOW_GRAVITY: return "Low Gravity";
            case SHUFFLE: return "Shuffle";
            default: return mode.name();
        }
    }

    private void startModeMechanics() {
        switch (activeMode) {
            case RISING_LAVA:
                startRisingLava();
                break;
            case LOW_GRAVITY:
                applyLowGravity();
                break;
        }
    }

    private void startRisingLava() {
        FileConfiguration config = plugin.getConfig();
        int riseIntervalSeconds = config.getInt("pillars.modes.RISING_LAVA.rise_interval", 3);
        
        lavaRiser = new LavaRiser(arena, arena.getWorld(), voidY, 
                generatedPillarSpawns != null ? generatedPillarSpawns : new ArrayList<>(), 
                riseIntervalSeconds * 20);
        
        lavaRiseTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (getState() == MatchState.IN_PROGRESS) {
                lavaRiser.riseLava();
            } else {
                if (lavaRiseTask != null) {
                    lavaRiseTask.cancel();
                }
            }
        }, lavaRiser.getRiseInterval(), lavaRiser.getRiseInterval());
    }

    private void applyLowGravity() {
        // Use SLOW_FALLING for the floaty feel
        PotionEffect slowFalling = new PotionEffect(PotionEffectType.SLOW_FALLING, Integer.MAX_VALUE, 0, false, false);
        
        // Use LEVITATION with negative amplifier for reduced gravity feel
        // Note: LEVITATION with amplifier 255 gives slow falling effect
        // We'll use slow falling as the primary effect
        for (Player player : alivePlayers) {
            if (player.isOnline()) {
                player.addPotionEffect(slowFalling);
            }
        }
    }

    private void startItemDistribution() {
        long intervalTicks = itemIntervalSeconds * 20L;
        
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

    private void distributeItems() {
        if (activeMode == RoundMode.SHUFFLE) {
            shuffleInventories();
        } else {
            giveItems();
        }
    }

    private void giveItems() {
        for (Player player : new ArrayList<>(alivePlayers)) {
            if (!player.isOnline()) {
                continue;
            }
            
            ItemStack item = itemPoolManager.getRandomItem();
            if (item != null) {
                if (player.getInventory().firstEmpty() == -1) {
                    // Inventory full, drop at player location
                    player.getWorld().dropItemNaturally(player.getLocation(), item);
                } else {
                    player.getInventory().addItem(item);
                }
            }
        }
    }

    private void shuffleInventories() {
        for (Player player : new ArrayList<>(alivePlayers)) {
            if (!player.isOnline()) {
                continue;
            }
            
            // Clear hotbar
            for (int i = 0; i < 9; i++) {
                player.getInventory().setItem(i, null);
            }
            
            // Fill hotbar with random items
            List<ItemStack> items = itemPoolManager.getRandomItems(9);
            for (int i = 0; i < Math.min(items.size(), 9); i++) {
                player.getInventory().setItem(i, items.get(i));
            }
        }
    }

    public void eliminatePlayer(Player player) {
        if (!alivePlayers.contains(player)) {
            return;
        }
        
        alivePlayers.remove(player);
        
        // Teleport to spectator spawn
        if (spectatorSpawn != null) {
            player.teleport(spectatorSpawn);
        }
        
        // Clear effects
        player.getActivePotionEffects().clear();
        
        // Check for winner
        if (alivePlayers.size() <= 1) {
            Player winner = alivePlayers.isEmpty() ? null : alivePlayers.get(0);
            end(winner);
        }
    }

    public RoundMode getActiveMode() {
        return activeMode;
    }

    public boolean isPlayerAlive(Player player) {
        return alivePlayers.contains(player);
    }

    public Location getPlayerPillarSpawn(Player player) {
        return playerPillarSpawns.get(player.getUniqueId());
    }

    public boolean canTeleport(Player player) {
        UUID uuid = player.getUniqueId();
        if (!voidTeleportCooldowns.containsKey(uuid)) {
            return true;
        }
        
        FileConfiguration config = plugin.getConfig();
        int cooldownSeconds = config.getInt("pillars.modes.VOID_TELEPORT.cooldown_seconds", 5);
        long cooldownMillis = cooldownSeconds * 1000L;
        
        return System.currentTimeMillis() - voidTeleportCooldowns.get(uuid) >= cooldownMillis;
    }

    public void setTeleportCooldown(Player player) {
        voidTeleportCooldowns.put(player.getUniqueId(), System.currentTimeMillis());
    }

    @Override
    public void end(Player winner) {
        if (getState() == MatchState.ENDING) {
            return;
        }

        setState(MatchState.ENDING);

        // Cancel tasks
        if (countdownTask != null) {
            countdownTask.cancel();
        }
        if (itemDistributionTask != null) {
            itemDistributionTask.cancel();
        }
        if (lavaRiseTask != null) {
            lavaRiseTask.cancel();
        }

        // Send end messages
        List<Player> allPlayers = getOnlinePlayers();
        if (winner != null) {
            for (Player player : allPlayers) {
                if (player.equals(winner)) {
                    player.sendTitle("§a§lVICTORY!", "§7You won the match!", 0, 60, 20);
                } else {
                    player.sendTitle("§c§lDEFEAT", "§7Better luck next time!", 0, 60, 20);
                }
            }
        }

        // Clean up
        cleanup();

        // Teleport players back
        Location teleportLocation = lobbySpawn;
        if (teleportLocation == null) {
            FileConfiguration config = plugin.getConfig();
            String spawnWorldName = config.getString("settings.default_spawn_world", "world");
            if (Bukkit.getWorld(spawnWorldName) != null) {
                teleportLocation = Bukkit.getWorld(spawnWorldName).getSpawnLocation();
            } else if (!allPlayers.isEmpty()) {
                teleportLocation = allPlayers.get(0).getWorld().getSpawnLocation();
            }
        }
        
        if (teleportLocation != null && !allPlayers.isEmpty()) {
            teleportPlayersToSpawn(teleportLocation);
        }

        // Clear effects from all players
        for (Player player : allPlayers) {
            player.getActivePotionEffects().clear();
        }

        // Notify registry to release arena and unregister match
        plugin.getMinigameRegistry().onMatchEnd(this);
    }

    private void cleanup() {
        // Remove pillars (though world reset will clear these anyway)
        if (pillarBuilder != null) {
            pillarBuilder.removePillars();
        }
        
        // Clean up lava
        if (lavaRiser != null) {
            lavaRiser.restoreBlocks();
        }
        
        // Reset world for next match (clears all blocks and entities)
        worldManager.resetWorld(arena.getWorld());
        
        // Clear generated spawns
        generatedPillarSpawns.clear();
    }

    public LavaRiser getLavaRiser() {
        return lavaRiser;
    }
}
