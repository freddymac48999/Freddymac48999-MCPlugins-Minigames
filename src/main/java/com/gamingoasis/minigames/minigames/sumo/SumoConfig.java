package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.framework.arena.Arena;
import com.gamingoasis.minigames.framework.config.ArenaConfig;
import com.gamingoasis.minigames.framework.config.ConfigManager;

import java.util.List;

/**
 * Configuration loader for Sumo minigame arenas
 */
public class SumoConfig {
    private static final String CONFIG_FILE = "arenas/sumo.yml";
    private static final String MINIGAME_TYPE = "sumo";

    private final ArenaConfig arenaConfig;

    public SumoConfig(ConfigManager configManager) {
        this.arenaConfig = new ArenaConfig(configManager, CONFIG_FILE);
    }

    /**
     * Loads all Sumo arenas from configuration
     */
    public List<Arena> loadArenas() {
        return arenaConfig.loadArenas(MINIGAME_TYPE);
    }

    public String getConfigFile() {
        return CONFIG_FILE;
    }
}
