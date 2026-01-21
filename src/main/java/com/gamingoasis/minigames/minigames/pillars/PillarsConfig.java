package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.config.ArenaConfig;
import com.gamingoasis.minigames.framework.config.ConfigManager;

import java.util.List;

/**
 * Configuration loader for Pillars of Fortune minigame arenas
 */
public class PillarsConfig {
    private static final String CONFIG_FILE = "arenas/pillars.yml";
    private static final String MINIGAME_TYPE = "pillars";

    private final ArenaConfig arenaConfig;

    public PillarsConfig(ConfigManager configManager) {
        this.arenaConfig = new ArenaConfig(configManager, CONFIG_FILE);
    }

    /**
     * Loads all Pillars arenas from configuration
     */
    public List<Arena> loadArenas() {
        return arenaConfig.loadArenas(MINIGAME_TYPE);
    }

    public String getConfigFile() {
        return CONFIG_FILE;
    }

    /**
     * Gets the expected player count for an arena name
     */
    public static int getRequiredPlayers(String arenaName) {
        switch (arenaName) {
            case "arena1":
                return 8;
            case "arena2":
                return 2;
            case "arena3":
                return 16;
            default:
                return 0;
        }
    }
}
