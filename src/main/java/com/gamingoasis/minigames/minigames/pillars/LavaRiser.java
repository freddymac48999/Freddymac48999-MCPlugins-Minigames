package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Handles rising lava mechanics for RISING_LAVA mode
 */
public class LavaRiser {
    private final Arena arena;
    private final World world;
    private final int voidY;
    private final List<Location> pillarSpawns;
    private final Map<Location, Material> originalBlocks;
    private int currentLavaY;
    private final int riseInterval; // in ticks
    
    // Calculate bounds from pillar spawns
    private int minX, maxX, minZ, maxZ;

    public LavaRiser(Arena arena, World world, int voidY, List<Location> pillarSpawns, int riseInterval) {
        this.arena = arena;
        this.world = world;
        this.voidY = voidY;
        this.pillarSpawns = pillarSpawns;
        this.riseInterval = riseInterval;
        this.originalBlocks = new HashMap<>();
        this.currentLavaY = voidY;
        
        calculateBounds();
    }

    private void calculateBounds() {
        if (pillarSpawns.isEmpty()) {
            minX = maxX = minZ = maxZ = 0;
            return;
        }
        
        minX = pillarSpawns.get(0).getBlockX();
        maxX = minX;
        minZ = pillarSpawns.get(0).getBlockZ();
        maxZ = minZ;
        
        for (Location spawn : pillarSpawns) {
            int x = spawn.getBlockX();
            int z = spawn.getBlockZ();
            
            // Add some padding around pillars
            int padding = 20;
            
            if (x < minX) minX = x - padding;
            if (x > maxX) maxX = x + padding;
            if (z < minZ) minZ = z - padding;
            if (z > maxZ) maxZ = z + padding;
        }
    }

    /**
     * Rises the lava by one block level
     */
    public void riseLava() {
        currentLavaY++;
        
        // Place lava blocks at current level
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                Location blockLoc = new Location(world, x, currentLavaY, z);
                Block block = blockLoc.getBlock();
                
                // Don't place lava where pillars are (bedrock)
                if (block.getType() != Material.BEDROCK && block.getType() != Material.AIR) {
                    // Store original block if not already stored
                    if (!originalBlocks.containsKey(blockLoc)) {
                        originalBlocks.put(blockLoc, block.getType());
                    }
                    block.setType(Material.LAVA, false);
                }
            }
        }
    }

    /**
     * Restores all original blocks (cleans up lava)
     */
    public void restoreBlocks() {
        for (Map.Entry<Location, Material> entry : originalBlocks.entrySet()) {
            Block block = entry.getKey().getBlock();
            if (block.getType() == Material.LAVA) {
                block.setType(entry.getValue(), false);
            }
        }
        
        // Also remove any remaining lava in the area
        for (int y = voidY; y <= currentLavaY; y++) {
            for (int x = minX; x <= maxX; x++) {
                for (int z = minZ; z <= maxZ; z++) {
                    Location blockLoc = new Location(world, x, y, z);
                    Block block = blockLoc.getBlock();
                    
                    // Remove lava but don't replace bedrock or air
                    if (block.getType() == Material.LAVA) {
                        // Only replace if we have an original block stored
                        if (originalBlocks.containsKey(blockLoc)) {
                            block.setType(originalBlocks.get(blockLoc), false);
                        } else {
                            // If no original stored, assume it was air/void
                            block.setType(Material.AIR, false);
                        }
                    }
                }
            }
        }
        
        originalBlocks.clear();
    }

    /**
     * Gets the current lava Y level
     */
    public int getCurrentLavaY() {
        return currentLavaY;
    }

    /**
     * Gets the rise interval in ticks
     */
    public int getRiseInterval() {
        return riseInterval;
    }
}
