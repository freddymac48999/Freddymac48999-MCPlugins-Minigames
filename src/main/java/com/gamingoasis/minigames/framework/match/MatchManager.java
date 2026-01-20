package com.gamingoasis.minigames.framework.match;

import org.bukkit.entity.Player;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class MatchManager {
    private final Map<String, BaseMatch> matchesById;
    private final Map<UUID, BaseMatch> matchesByPlayer;

    public MatchManager() {
        this.matchesById = new HashMap<>();
        this.matchesByPlayer = new HashMap<>();
    }

    /**
     * Registers a match
     */
    public void registerMatch(BaseMatch match) {
        matchesById.put(match.getMatchId(), match);
        for (UUID playerId : match.getPlayers()) {
            matchesByPlayer.put(playerId, match);
        }
    }

    /**
     * Unregisters a match
     */
    public void unregisterMatch(BaseMatch match) {
        matchesById.remove(match.getMatchId());
        for (UUID playerId : match.getPlayers()) {
            matchesByPlayer.remove(playerId);
        }
    }

    /**
     * Gets the match a player is currently in
     */
    public BaseMatch getMatch(Player player) {
        return matchesByPlayer.get(player.getUniqueId());
    }

    /**
     * Gets a match by its ID
     */
    public BaseMatch getMatch(String matchId) {
        return matchesById.get(matchId);
    }

    /**
     * Checks if a player is in a match
     */
    public boolean isInMatch(Player player) {
        return matchesByPlayer.containsKey(player.getUniqueId());
    }

    /**
     * Gets all active matches
     */
    public List<BaseMatch> getAllMatches() {
        return List.copyOf(matchesById.values());
    }

    /**
     * Clears all matches
     */
    public void clear() {
        matchesById.clear();
        matchesByPlayer.clear();
    }
}
