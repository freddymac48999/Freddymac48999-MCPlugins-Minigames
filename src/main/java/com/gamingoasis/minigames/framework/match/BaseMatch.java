package com.gamingoasis.minigames.framework.match;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public abstract class BaseMatch {
    protected final String matchId;
    protected final Arena arena;
    protected final List<UUID> players;
    protected MatchState state;
    protected long startTime;

    public BaseMatch(Arena arena, List<Player> players) {
        this.matchId = UUID.randomUUID().toString();
        this.arena = arena;
        this.players = new ArrayList<>();
        for (Player player : players) {
            this.players.add(player.getUniqueId());
        }
        this.state = MatchState.WAITING;
        this.startTime = 0;
    }

    public String getMatchId() {
        return matchId;
    }

    public Arena getArena() {
        return arena;
    }

    public List<UUID> getPlayers() {
        return new ArrayList<>(players);
    }

    public List<Player> getOnlinePlayers() {
        List<Player> online = new ArrayList<>();
        for (UUID uuid : players) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                online.add(player);
            }
        }
        return online;
    }

    public MatchState getState() {
        return state;
    }

    protected void setState(MatchState state) {
        this.state = state;
    }

    public long getStartTime() {
        return startTime;
    }

    /**
     * Called when the match should start
     */
    public abstract void start();

    /**
     * Called when the match should end
     * @param winner The winning player, or null if no winner
     */
    public abstract void end(Player winner);

    /**
     * Called when a player leaves/disconnects
     * @param player The player who left
     */
    public void onPlayerLeave(Player player) {
        if (state == MatchState.IN_PROGRESS || state == MatchState.STARTING) {
            // Determine winner from remaining players
            List<Player> remaining = getOnlinePlayers();
            remaining.remove(player);
            
            if (remaining.size() == 1) {
                end(remaining.get(0));
            } else if (remaining.isEmpty()) {
                end(null);
            }
        }
    }

    /**
     * Teleports all players to their spawn locations
     */
    protected void teleportPlayersToSpawns() {
        List<Location> spawns = arena.getSpawnLocations();
        List<Player> onlinePlayers = getOnlinePlayers();
        
        for (int i = 0; i < onlinePlayers.size() && i < spawns.size(); i++) {
            Player player = onlinePlayers.get(i);
            player.teleport(spawns.get(i));
            // Set full health and hunger when entering arena
            player.setHealth(player.getMaxHealth());
            player.setFoodLevel(20);
            player.setSaturation(20.0f);
            player.setExhaustion(0.0f);
        }
    }

    /**
     * Teleports all players back to world spawn
     */
    protected void teleportPlayersToSpawn(Location spawnLocation) {
        for (Player player : getOnlinePlayers()) {
            if (player.isOnline()) {
                player.teleport(spawnLocation);
            }
        }
    }
}
