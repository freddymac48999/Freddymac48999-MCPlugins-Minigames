package com.gamingoasis.minigames.framework.stats;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * PlaceholderAPI expansion for Minigame Framework
 * Provides placeholders for player statistics and arena availability
 */
public class MinigamesPlaceholderExpansion extends PlaceholderExpansion {
    private final StatsManager statsManager;
    private final MinigameRegistry minigameRegistry;
    private final ArenaManager arenaManager;
    
    public MinigamesPlaceholderExpansion(StatsManager statsManager, MinigameRegistry minigameRegistry, ArenaManager arenaManager) {
        this.statsManager = statsManager;
        this.minigameRegistry = minigameRegistry;
        this.arenaManager = arenaManager;
    }
    
    @Override
    public @NotNull String getIdentifier() {
        return "minigames";
    }
    
    @Override
    public @NotNull String getAuthor() {
        return "GamingOasis";
    }
    
    @Override
    public @NotNull String getVersion() {
        return "1.0.0";
    }
    
    @Override
    public boolean persist() {
        return true; // This is required or else PlaceholderAPI will unregister the expansion on reload
    }
    
    @Override
    public @Nullable String onPlaceholderRequest(Player player, @NotNull String params) {
        // Handle top player placeholders first (these don't require the requesting player)
        // Format: %minigames_<minigame>_top_<rank>_name% or %minigames_<minigame>_top_<rank>_wins%
        for (Minigame minigame : minigameRegistry.getAllMinigames()) {
            String minigameName = minigame.getName();
            String topPrefix = minigameName + "_top_";
            if (params.startsWith(topPrefix)) {
                String topRest = params.substring(topPrefix.length());
                String[] topParts = topRest.split("_");
                if (topParts.length >= 2) {
                    try {
                        int rank = Integer.parseInt(topParts[0]);
                        String topStat = topParts[1];
                        
                        if (rank >= 1 && rank <= 20) {
                            return getTopPlayerStat(minigameName, rank, topStat);
                        }
                    } catch (NumberFormatException e) {
                        // Invalid rank number, continue to other checks
                    }
                }
            }
        }
        
        if (player == null) {
            return "0"; // Return default if player is null
        }
        
        // Handle total wins
        if (params.equalsIgnoreCase("total_wins")) {
            return String.valueOf(statsManager.getTotalWins(player.getUniqueId()));
        }
        
        // Handle minigame-specific stats: %minigames_<minigame>_wins% or %minigames_<minigame>_kills%
        String[] parts = params.split("_", 3);
        if (parts.length >= 2) {
            String minigameName = parts[0];
            String statType = parts[1];
            
            // Check if this is a wins or kills placeholder
            if (statType.equalsIgnoreCase("wins")) {
                return String.valueOf(statsManager.getWins(player.getUniqueId(), minigameName));
            } else if (statType.equalsIgnoreCase("kills")) {
                return String.valueOf(statsManager.getKills(player.getUniqueId(), minigameName));
            }
            
            // Handle arena availability placeholders: %minigames_<minigame>_<arenaType>_arenas_<available|in_use|total>%
            if (parts.length >= 3 && statType.startsWith("type")) {
                // Format: minigame_typeX_arenas_available or minigame_typeX_arenas_in_use or minigame_typeX_arenas_total
                String arenaTypeAndRest = parts[1] + "_" + parts[2];
                String[] arenaParts = arenaTypeAndRest.split("_arenas_");
                
                if (arenaParts.length == 2) {
                    String arenaType = arenaParts[0]; // e.g., "type1"
                    String arenaStat = arenaParts[1]; // e.g., "available", "in_use", "total"
                    
                    return getArenaCount(minigameName, arenaType, arenaStat);
                }
            }
        }
        
        // Try alternative parsing for arena placeholders: %minigames_<minigame>_<arenaType>_arenas_<stat>%
        // Handle cases where minigame name might contain underscores
        for (Minigame minigame : minigameRegistry.getAllMinigames()) {
            String minigameName = minigame.getName();
            if (params.startsWith(minigameName + "_")) {
                String rest = params.substring(minigameName.length() + 1);
                
                // Check for arena placeholders
                if (rest.contains("_arenas_")) {
                    String[] arenaParts = rest.split("_arenas_");
                    if (arenaParts.length == 2) {
                        String arenaType = arenaParts[0];
                        String arenaStat = arenaParts[1];
                        return getArenaCount(minigameName, arenaType, arenaStat);
                    }
                }
                
                // Check for wins/kills
                if (rest.equalsIgnoreCase("wins")) {
                    return String.valueOf(statsManager.getWins(player.getUniqueId(), minigameName));
                } else if (rest.equalsIgnoreCase("kills")) {
                    return String.valueOf(statsManager.getKills(player.getUniqueId(), minigameName));
                }
                
                // Check for top player placeholders: %minigames_<minigame>_top_<rank>_name% or %minigames_<minigame>_top_<rank>_wins%
                if (rest.startsWith("top_")) {
                    String topRest = rest.substring(4); // Remove "top_"
                    String[] topParts = topRest.split("_");
                    if (topParts.length >= 2) {
                        try {
                            int rank = Integer.parseInt(topParts[0]);
                            String topStat = topParts[1];
                            
                            if (rank >= 1 && rank <= 20) {
                                return getTopPlayerStat(minigameName, rank, topStat);
                            }
                        } catch (NumberFormatException e) {
                            // Invalid rank number
                        }
                    }
                }
            }
        }
        
        return "0"; // Default return for unknown placeholders
    }
    
    /**
     * Gets arena count for a specific minigame, arena type, and stat type
     */
    private String getArenaCount(String minigameName, String arenaType, String arenaStat) {
        Minigame minigame = minigameRegistry.getMinigame(minigameName);
        if (minigame == null) {
            return "0";
        }
        
        List<Arena> arenas = arenaManager.getArenasOfType(minigameName, arenaType, minigame);
        if (arenas == null || arenas.isEmpty()) {
            return "0";
        }
        
        if (arenaStat.equalsIgnoreCase("total")) {
            return String.valueOf(arenas.size());
        } else if (arenaStat.equalsIgnoreCase("available")) {
            long available = arenas.stream().filter(arena -> !arena.isInUse()).count();
            return String.valueOf(available);
        } else if (arenaStat.equalsIgnoreCase("in_use") || arenaStat.equalsIgnoreCase("inuse")) {
            long inUse = arenas.stream().filter(Arena::isInUse).count();
            return String.valueOf(inUse);
        }
        
        return "0";
    }
    
    /**
     * Gets top player statistic (name or wins) for a specific minigame and rank
     */
    private String getTopPlayerStat(String minigameName, int rank, String statType) {
        List<StatsManager.TopPlayerEntry> topPlayers = statsManager.getTopPlayersByWins(minigameName, 20);
        
        // Rank is 1-indexed, list is 0-indexed
        int index = rank - 1;
        if (index < 0 || index >= topPlayers.size()) {
            return ""; // No player at this rank
        }
        
        StatsManager.TopPlayerEntry entry = topPlayers.get(index);
        
        if (statType.equalsIgnoreCase("name")) {
            // Get player name from UUID
            OfflinePlayer offlinePlayer = Bukkit.getOfflinePlayer(entry.playerId);
            if (offlinePlayer != null && offlinePlayer.getName() != null) {
                return offlinePlayer.getName();
            }
            return "Unknown";
        } else if (statType.equalsIgnoreCase("wins")) {
            return String.valueOf(entry.wins);
        }
        
        return "";
    }
}
