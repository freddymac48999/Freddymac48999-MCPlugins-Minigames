package com.gamingoasis.minigames.framework.arena;

import com.gamingoasis.minigames.framework.minigame.Minigame;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class ArenaManager {
    private final Map<String, List<Arena>> arenasByType;

    public ArenaManager() {
        this.arenasByType = new HashMap<>();
    }

    /**
     * Registers an arena for a specific minigame type
     */
    public void registerArena(Arena arena) {
        String type = arena.getMinigameType();
        arenasByType.computeIfAbsent(type, k -> new ArrayList<>()).add(arena);
    }

    /**
     * Gets the best available arena for a minigame type
     * @param minigameType The type of minigame
     * @return The first available arena, or null if none available
     */
    public Arena getAvailableArena(String minigameType) {
        List<Arena> arenas = arenasByType.get(minigameType);
        if (arenas == null) {
            return null;
        }

        for (Arena arena : arenas) {
            if (!arena.isInUse()) {
                return arena;
            }
        }
        return null;
    }

    /**
     * Assigns an arena to a match (marks it as in-use)
     */
    public void assignArena(Arena arena) {
        arena.setInUse(true);
    }

    /**
     * Releases an arena (marks it as available)
     */
    public void releaseArena(Arena arena) {
        arena.setInUse(false);
    }

    /**
     * Gets all arenas for a minigame type
     */
    public List<Arena> getArenas(String minigameType) {
        return new ArrayList<>(arenasByType.getOrDefault(minigameType, new ArrayList<>()));
    }

    /**
     * Gets a specific arena by name for a minigame type
     */
    public Arena getArena(String minigameType, String arenaName) {
        List<Arena> arenas = arenasByType.get(minigameType);
        if (arenas == null) {
            return null;
        }

        for (Arena arena : arenas) {
            if (arena.getName().equals(arenaName)) {
                return arena;
            }
        }
        return null;
    }

    /**
     * Clears all registered arenas
     */
    public void clear() {
        arenasByType.clear();
    }

    /**
     * Gets all arenas of a specific type for a minigame
     * @param minigameType The type of minigame
     * @param arenaType The arena type (e.g., "type1", "type2")
     * @param minigame The minigame instance to determine arena types
     * @return List of arenas matching the specified type
     */
    public List<Arena> getArenasOfType(String minigameType, String arenaType, Minigame minigame) {
        List<Arena> allArenas = getArenas(minigameType);
        List<Arena> matchingArenas = new ArrayList<>();
        
        for (Arena arena : allArenas) {
            String arenaTypeForArena = minigame.getArenaType(arena);
            if (arenaType != null && arenaType.equals(arenaTypeForArena)) {
                matchingArenas.add(arena);
            }
        }
        
        return matchingArenas;
    }

    /**
     * Finds the first available arena of a specific type for a minigame
     * @param minigameType The type of minigame
     * @param arenaType The arena type (e.g., "type1", "type2")
     * @param minigame The minigame instance to determine arena types
     * @return The first available arena of the specified type, or null if none available
     */
    public Arena getAvailableArenaOfType(String minigameType, String arenaType, Minigame minigame) {
        List<Arena> arenas = getArenasOfType(minigameType, arenaType, minigame);
        
        for (Arena arena : arenas) {
            if (!arena.isInUse()) {
                return arena;
            }
        }
        
        return null;
    }
}
