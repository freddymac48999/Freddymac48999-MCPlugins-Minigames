package com.gamingoasis.minigames.framework.stats;

import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.Plugin;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

/**
 * Manages persistent player statistics storage (wins, kills, etc.)
 * Thread-safe operations with async YAML persistence
 */
public class StatsManager {
    private static final String STATS_FILE = "stats.yml";
    
    private final Plugin plugin;
    private final ConfigManager configManager;
    private final Map<UUID, PlayerStats> statsCache;
    private volatile boolean dirty = false;
    
    public StatsManager(Plugin plugin, ConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.statsCache = new ConcurrentHashMap<>();
        loadStats();
    }
    
    /**
     * Adds a win for a player in a specific minigame
     */
    public void addWin(UUID playerId, String minigameName) {
        PlayerStats stats = getOrCreateStats(playerId);
        stats.addWin(minigameName);
        markDirty();
    }
    
    /**
     * Adds a kill for a player in a specific minigame
     */
    public void addKill(UUID playerId, String minigameName) {
        PlayerStats stats = getOrCreateStats(playerId);
        stats.addKill(minigameName);
        markDirty();
    }
    
    /**
     * Gets the number of wins for a player in a specific minigame
     */
    public int getWins(UUID playerId, String minigameName) {
        PlayerStats stats = statsCache.get(playerId);
        if (stats == null) {
            return 0;
        }
        return stats.getWins(minigameName);
    }
    
    /**
     * Gets the number of kills for a player in a specific minigame
     */
    public int getKills(UUID playerId, String minigameName) {
        PlayerStats stats = statsCache.get(playerId);
        if (stats == null) {
            return 0;
        }
        return stats.getKills(minigameName);
    }
    
    /**
     * Gets the total number of wins across all minigames for a player
     */
    public int getTotalWins(UUID playerId) {
        PlayerStats stats = statsCache.get(playerId);
        if (stats == null) {
            return 0;
        }
        return stats.getTotalWins();
    }
    
    /**
     * Gets the top N players by wins for a specific minigame
     * @param minigameName The minigame name
     * @param limit Maximum number of players to return
     * @return List of top player entries (UUID and wins), sorted by wins descending
     */
    public List<TopPlayerEntry> getTopPlayersByWins(String minigameName, int limit) {
        List<TopPlayerEntry> entries = new ArrayList<>();
        
        for (Map.Entry<UUID, PlayerStats> entry : statsCache.entrySet()) {
            int wins = entry.getValue().getWins(minigameName);
            if (wins > 0) {
                entries.add(new TopPlayerEntry(entry.getKey(), wins));
            }
        }
        
        // Sort by wins descending, then by UUID for consistent ordering
        entries.sort((a, b) -> {
            int winsCompare = Integer.compare(b.wins, a.wins);
            if (winsCompare != 0) {
                return winsCompare;
            }
            return a.playerId.compareTo(b.playerId);
        });
        
        // Return top N
        return entries.stream().limit(limit).collect(Collectors.toList());
    }
    
    /**
     * Represents a top player entry with UUID and win count
     */
    public static class TopPlayerEntry {
        public final UUID playerId;
        public final int wins;
        
        public TopPlayerEntry(UUID playerId, int wins) {
            this.playerId = playerId;
            this.wins = wins;
        }
    }
    
    /**
     * Gets or creates player stats
     */
    private PlayerStats getOrCreateStats(UUID playerId) {
        return statsCache.computeIfAbsent(playerId, k -> new PlayerStats());
    }
    
    /**
     * Marks stats as dirty (needs saving)
     */
    private void markDirty() {
        dirty = true;
    }
    
    /**
     * Loads stats from YAML file
     */
    public void loadStats() {
        try {
            FileConfiguration config = configManager.getConfig(STATS_FILE);
            
            if (!config.contains("players")) {
                return; // No stats yet
            }
            
            statsCache.clear();
            
            for (String uuidString : config.getConfigurationSection("players").getKeys(false)) {
                try {
                    UUID playerId = UUID.fromString(uuidString);
                    PlayerStats stats = new PlayerStats();
                    
                    // Load wins
                    if (config.contains("players." + uuidString + ".wins")) {
                        Map<String, Object> winsMap = config.getConfigurationSection("players." + uuidString + ".wins").getValues(false);
                        for (Map.Entry<String, Object> entry : winsMap.entrySet()) {
                            if (entry.getValue() instanceof Number) {
                                stats.setWins(entry.getKey(), ((Number) entry.getValue()).intValue());
                            }
                        }
                    }
                    
                    // Load kills
                    if (config.contains("players." + uuidString + ".kills")) {
                        Map<String, Object> killsMap = config.getConfigurationSection("players." + uuidString + ".kills").getValues(false);
                        for (Map.Entry<String, Object> entry : killsMap.entrySet()) {
                            if (entry.getValue() instanceof Number) {
                                stats.setKills(entry.getKey(), ((Number) entry.getValue()).intValue());
                            }
                        }
                    }
                    
                    statsCache.put(playerId, stats);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid UUID in stats file: " + uuidString);
                }
            }
            
            plugin.getLogger().info("Loaded stats for " + statsCache.size() + " player(s)");
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to load stats", e);
        }
    }
    
    /**
     * Saves stats to YAML file (async)
     */
    public void saveStats() {
        if (!dirty) {
            return; // Nothing to save
        }
        
        plugin.getServer().getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                FileConfiguration config = configManager.getConfig(STATS_FILE);
                
                // Clear existing data
                config.set("players", null);
                
                // Save all player stats
                for (Map.Entry<UUID, PlayerStats> entry : statsCache.entrySet()) {
                    String uuidString = entry.getKey().toString();
                    PlayerStats stats = entry.getValue();
                    
                    // Save wins
                    Map<String, Integer> wins = stats.getWinsMap();
                    if (!wins.isEmpty()) {
                        for (Map.Entry<String, Integer> winEntry : wins.entrySet()) {
                            config.set("players." + uuidString + ".wins." + winEntry.getKey(), winEntry.getValue());
                        }
                    }
                    
                    // Save kills
                    Map<String, Integer> kills = stats.getKillsMap();
                    if (!kills.isEmpty()) {
                        for (Map.Entry<String, Integer> killEntry : kills.entrySet()) {
                            config.set("players." + uuidString + ".kills." + killEntry.getKey(), killEntry.getValue());
                        }
                    }
                }
                
                configManager.saveConfig(config, STATS_FILE);
                dirty = false;
                
                plugin.getLogger().fine("Saved stats for " + statsCache.size() + " player(s)");
            } catch (Exception e) {
                plugin.getLogger().log(Level.SEVERE, "Failed to save stats", e);
            }
        });
    }
    
    /**
     * Forces an immediate save (synchronous, use sparingly)
     */
    public void saveStatsSync() {
        if (!dirty) {
            return;
        }
        
        try {
            FileConfiguration config = configManager.getConfig(STATS_FILE);
            
            // Clear existing data
            config.set("players", null);
            
            // Save all player stats
            for (Map.Entry<UUID, PlayerStats> entry : statsCache.entrySet()) {
                String uuidString = entry.getKey().toString();
                PlayerStats stats = entry.getValue();
                
                // Save wins
                Map<String, Integer> wins = stats.getWinsMap();
                if (!wins.isEmpty()) {
                    for (Map.Entry<String, Integer> winEntry : wins.entrySet()) {
                        config.set("players." + uuidString + ".wins." + winEntry.getKey(), winEntry.getValue());
                    }
                }
                
                // Save kills
                Map<String, Integer> kills = stats.getKillsMap();
                if (!kills.isEmpty()) {
                    for (Map.Entry<String, Integer> killEntry : kills.entrySet()) {
                        config.set("players." + uuidString + ".kills." + killEntry.getKey(), killEntry.getValue());
                    }
                }
            }
            
            configManager.saveConfig(config, STATS_FILE);
            dirty = false;
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save stats", e);
        }
    }
    
    /**
     * Internal class to hold player statistics
     */
    private static class PlayerStats {
        private final Map<String, Integer> wins;
        private final Map<String, Integer> kills;
        
        public PlayerStats() {
            this.wins = new HashMap<>();
            this.kills = new HashMap<>();
        }
        
        public void addWin(String minigameName) {
            wins.put(minigameName, wins.getOrDefault(minigameName, 0) + 1);
        }
        
        public void addKill(String minigameName) {
            kills.put(minigameName, kills.getOrDefault(minigameName, 0) + 1);
        }
        
        public int getWins(String minigameName) {
            return wins.getOrDefault(minigameName, 0);
        }
        
        public int getKills(String minigameName) {
            return kills.getOrDefault(minigameName, 0);
        }
        
        public int getTotalWins() {
            return wins.values().stream().mapToInt(Integer::intValue).sum();
        }
        
        public void setWins(String minigameName, int value) {
            wins.put(minigameName, value);
        }
        
        public void setKills(String minigameName, int value) {
            kills.put(minigameName, value);
        }
        
        public Map<String, Integer> getWinsMap() {
            return new HashMap<>(wins);
        }
        
        public Map<String, Integer> getKillsMap() {
            return new HashMap<>(kills);
        }
    }
}
