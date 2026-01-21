package com.gamingoasis.minigames.framework.minigame;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.match.BaseMatch;
import org.bukkit.command.Command;
import org.bukkit.entity.Player;

import java.util.List;

public interface Minigame {
    /**
     * Returns the unique identifier for this minigame (e.g., "sumo")
     */
    String getName();

    /**
     * Returns the display name for this minigame (e.g., "Sumo Arena")
     */
    String getDisplayName();

    /**
     * Returns the command name for this minigame (e.g., "sumo")
     */
    String getCommandName();

    /**
     * Returns the number of players required to start a match
     */
    int getRequiredPlayers();

    /**
     * Creates a new match instance for this minigame
     * @param arena The arena to use for this match
     * @param players The players participating in the match
     * @return A new match instance
     */
    BaseMatch createMatch(Arena arena, List<Player> players);

    /**
     * Loads arena configurations for this minigame
     */
    void loadArenas();

    /**
     * Returns the configuration file path for this minigame
     */
    String getConfigFile();

    /**
     * Called when the minigame is enabled (setup listeners, etc.)
     */
    void onEnable();

    /**
     * Called when the minigame is disabled (cleanup resources)
     */
    void onDisable();

    /**
     * Returns any custom commands this minigame wants to register
     * @return List of commands, or empty list if none
     */
    default List<Command> getCommands() {
        return List.of();
    }

    /**
     * Determines the arena type from an arena (e.g., based on spawn count)
     * @param arena The arena to determine the type for
     * @return The arena type string (e.g., "type1", "type2"), or null if unable to determine
     */
    default String getArenaType(Arena arena) {
        return null;
    }

    /**
     * Returns all valid arena types for this minigame
     * @return List of arena type strings (e.g., ["type1", "type2"])
     */
    default List<String> getArenaTypes() {
        return List.of();
    }

    /**
     * Gets the minimum number of players required to start a match for a specific arena type
     * @param arenaType The arena type (e.g., "type1")
     * @return The required number of players, or 0 if not applicable
     */
    default int getRequiredPlayers(String arenaType) {
        return 0;
    }

    /**
     * Gets the maximum number of players that can participate in a match for a specific arena type
     * @param arenaType The arena type (e.g., "type1")
     * @return The maximum number of players, or 0 if not applicable
     */
    default int getMaxPlayers(String arenaType) {
        return 0;
    }

    /**
     * Returns whether an arena type requires a waiting period after minimum players join
     * @param arenaType The arena type (e.g., "type1")
     * @return true if a waiting period is needed, false otherwise
     */
    default boolean needsWaitingPeriod(String arenaType) {
        return false;
    }
}
