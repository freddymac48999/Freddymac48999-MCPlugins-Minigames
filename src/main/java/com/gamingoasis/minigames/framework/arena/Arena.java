package com.gamingoasis.minigames.framework.arena;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class Arena {
    private final String name;
    private final String minigameType;
    private final World world;
    private final List<Location> spawnLocations;
    private final Map<String, Object> customData;
    private boolean inUse;

    public Arena(String name, String minigameType, World world) {
        this.name = name;
        this.minigameType = minigameType;
        this.world = world;
        this.spawnLocations = new ArrayList<>();
        this.customData = new HashMap<>();
        this.inUse = false;
    }

    public String getName() {
        return name;
    }

    public String getMinigameType() {
        return minigameType;
    }

    public World getWorld() {
        return world;
    }

    public List<Location> getSpawnLocations() {
        return new ArrayList<>(spawnLocations);
    }

    public void addSpawnLocation(Location location) {
        this.spawnLocations.add(location);
    }

    public Map<String, Object> getCustomData() {
        return customData;
    }

    public Object getCustomData(String key) {
        return customData.get(key);
    }

    public void setCustomData(String key, Object value) {
        this.customData.put(key, value);
    }

    public boolean isInUse() {
        return inUse;
    }

    public void setInUse(boolean inUse) {
        this.inUse = inUse;
    }
}
