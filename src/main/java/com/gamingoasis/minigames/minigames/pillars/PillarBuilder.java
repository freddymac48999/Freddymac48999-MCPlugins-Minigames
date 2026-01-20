package com.gamingoasis.minigames.minigames.pillars;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper class to create and remove bedrock pillars
 */
public class PillarBuilder {
    private final List<Location> pillarBlocks;
    private final World world;

    public PillarBuilder(World world) {
        this.world = world;
        this.pillarBlocks = new ArrayList<>();
    }

    /**
     * Creates a bedrock pillar at the specified location
     * @param spawnLocation The top of the pillar (where player spawns)
     * @param voidY The Y level below which elimination occurs
     * @param pillarHeight Height of the pillar from voidY
     */
    public void createPillar(Location spawnLocation, int voidY, int pillarHeight) {
        int topY = spawnLocation.getBlockY();
        int bottomY = Math.max(voidY, topY - pillarHeight);
        
        int x = spawnLocation.getBlockX();
        int z = spawnLocation.getBlockZ();
        
        // Create vertical column of bedrock
        for (int y = bottomY; y <= topY; y++) {
            Location blockLocation = new Location(world, x, y, z);
            Block block = blockLocation.getBlock();
            block.setType(Material.BEDROCK, false);
            pillarBlocks.add(blockLocation);
        }
    }

    /**
     * Creates pillars for all spawn locations
     * @param spawnLocations List of spawn locations
     * @param voidY The Y level below which elimination occurs
     * @param pillarHeight Height of each pillar
     */
    public void createPillars(List<Location> spawnLocations, int voidY, int pillarHeight) {
        for (Location spawn : spawnLocations) {
            createPillar(spawn, voidY, pillarHeight);
        }
    }

    /**
     * Removes all created pillars by setting blocks to AIR
     */
    public void removePillars() {
        for (Location location : pillarBlocks) {
            Block block = location.getBlock();
            if (block.getType() == Material.BEDROCK) {
                block.setType(Material.AIR, false);
            }
        }
        pillarBlocks.clear();
    }

    /**
     * Gets the list of all pillar block locations
     * @return List of pillar block locations
     */
    public List<Location> getPillarBlocks() {
        return new ArrayList<>(pillarBlocks);
    }
}
