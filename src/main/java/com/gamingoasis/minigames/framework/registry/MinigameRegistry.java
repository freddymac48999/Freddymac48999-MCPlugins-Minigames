package com.gamingoasis.minigames.framework.registry;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.arena.ArenaManager;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import org.bukkit.entity.Player;

import java.util.*;

public class MinigameRegistry {
    private final Map<String, Minigame> minigames;
    private final ArenaManager arenaManager;
    private final MatchManager matchManager;

    public MinigameRegistry(ArenaManager arenaManager, MatchManager matchManager) {
        this.minigames = new HashMap<>();
        this.arenaManager = arenaManager;
        this.matchManager = matchManager;
    }

    /**
     * Registers a minigame
     */
    public void register(Minigame minigame) {
        String name = minigame.getName();
        if (minigames.containsKey(name)) {
            throw new IllegalArgumentException("Minigame with name '" + name + "' is already registered");
        }
        
        minigames.put(name, minigame);
        minigame.onEnable();
        minigame.loadArenas();
    }

    /**
     * Unregisters a minigame
     */
    public void unregister(String name) {
        Minigame minigame = minigames.remove(name);
        if (minigame != null) {
            minigame.onDisable();
        }
    }

    /**
     * Gets a minigame by name
     */
    public Minigame getMinigame(String name) {
        return minigames.get(name);
    }

    /**
     * Gets a minigame by command name
     */
    public Minigame getMinigameByCommand(String commandName) {
        for (Minigame minigame : minigames.values()) {
            if (minigame.getCommandName().equalsIgnoreCase(commandName)) {
                return minigame;
            }
        }
        return null;
    }

    /**
     * Gets all registered minigames
     */
    public Collection<Minigame> getAllMinigames() {
        return Collections.unmodifiableCollection(minigames.values());
    }

    /**
     * Starts a match for a minigame type
     */
    public void startMatch(String minigameType, List<Player> players) {
        Minigame minigame = getMinigame(minigameType);
        if (minigame == null) {
            return;
        }

        // Get an available arena
        Arena arena = arenaManager.getAvailableArena(minigameType);
        if (arena == null) {
            // No arena available, return players or notify them
            return;
        }

        // Assign the arena
        arenaManager.assignArena(arena);

        // Create the match
        BaseMatch match = minigame.createMatch(arena, players);
        matchManager.registerMatch(match);

        // Start the match (which will handle countdown and teleportation)
        match.start();
    }

    /**
     * Called when a match ends to release the arena
     */
    public void onMatchEnd(BaseMatch match) {
        matchManager.unregisterMatch(match);
        arenaManager.releaseArena(match.getArena());
    }
}
