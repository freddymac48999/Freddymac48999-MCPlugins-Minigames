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
}
