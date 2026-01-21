package com.gamingoasis.minigames.minigames.pillars;

import org.bukkit.Location;

import java.util.List;
import java.util.Map;

/**
 * Helper class for calculating and managing arena bounds
 */
public class ArenaBounds {
    private final int minX;
    private final int maxX;
    private final int minZ;
    private final int maxZ;
    private final double centerX;
    private final double centerZ;

    public ArenaBounds(int minX, int maxX, int minZ, int maxZ) {
        this.minX = minX;
        this.maxX = maxX;
        this.minZ = minZ;
        this.maxZ = maxZ;
        this.centerX = (minX + maxX) / 2.0;
        this.centerZ = (minZ + maxZ) / 2.0;
    }

    /**
     * Calculates arena bounds from spawn locations with a buffer
     */
    public static ArenaBounds calculateFromSpawns(List<Location> spawns, int buffer) {
        if (spawns == null || spawns.isEmpty()) {
            throw new IllegalArgumentException("Cannot calculate bounds from empty spawn list");
        }

        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;

        for (Location spawn : spawns) {
            int x = spawn.getBlockX();
            int z = spawn.getBlockZ();

            if (x < minX) minX = x;
            if (x > maxX) maxX = x;
            if (z < minZ) minZ = z;
            if (z > maxZ) maxZ = z;
        }

        // Add buffer
        minX -= buffer;
        maxX += buffer;
        minZ -= buffer;
        maxZ += buffer;

        return new ArenaBounds(minX, maxX, minZ, maxZ);
    }

    /**
     * Loads bounds from arena customData
     */
    public static ArenaBounds fromCustomData(Map<String, Object> customData) {
        if (customData == null) {
            return null;
        }

        Object boundsObj = customData.get("arena_bounds");
        if (!(boundsObj instanceof Map)) {
            return null;
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> bounds = (Map<String, Object>) boundsObj;

        Integer minX = (Integer) bounds.get("min_x");
        Integer maxX = (Integer) bounds.get("max_x");
        Integer minZ = (Integer) bounds.get("min_z");
        Integer maxZ = (Integer) bounds.get("max_z");

        if (minX == null || maxX == null || minZ == null || maxZ == null) {
            return null;
        }

        return new ArenaBounds(minX, maxX, minZ, maxZ);
    }

    /**
     * Saves bounds to a map for storing in customData
     */
    public Map<String, Object> toMap() {
        Map<String, Object> map = new java.util.HashMap<>();
        map.put("min_x", minX);
        map.put("max_x", maxX);
        map.put("min_z", minZ);
        map.put("max_z", maxZ);
        return map;
    }

    public int getMinX() {
        return minX;
    }

    public int getMaxX() {
        return maxX;
    }

    public int getMinZ() {
        return minZ;
    }

    public int getMaxZ() {
        return maxZ;
    }

    public double getCenterX() {
        return centerX;
    }

    public double getCenterZ() {
        return centerZ;
    }

    /**
     * Gets the size of the larger dimension (for world border sizing)
     */
    public double getLargerDimension() {
        return Math.max(maxX - minX, maxZ - minZ);
    }
}
