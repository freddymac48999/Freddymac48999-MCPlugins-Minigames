package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.*;

/**
 * Manages rising lava mechanics for RISING_LAVA mode
 */
public class LavaRiser {
    private final Arena arena;
    private final ArenaBounds bounds;
    private final int startY;
    private int currentY;
    
    // Store original block states for cleanup
    private final Map<String, Material> originalBlocks;
    private final Set<String> placedLava;

    public LavaRiser(Arena arena, ArenaBounds bounds, int startY) {
        this.arena = arena;
        this.bounds = bounds;
        this.startY = startY;
        this.currentY = startY;
        this.originalBlocks = new HashMap<>();
        this.placedLava = new HashSet<>();
    }

    /**
     * Places lava at the current Y level covering the entire arena bounds area
     */
    public void rise() {
        World world = arena.getWorld();
        if (world == null || bounds == null) {
            return;
        }

        currentY++;

        // Fill entire Y level within arena bounds
        for (int x = bounds.getMinX(); x <= bounds.getMaxX(); x++) {
            for (int z = bounds.getMinZ(); z <= bounds.getMaxZ(); z++) {
                Block block = world.getBlockAt(x, currentY, z);
                String key = x + "," + currentY + "," + z;

                // Store original block if not already stored
                if (!originalBlocks.containsKey(key)) {
                    originalBlocks.put(key, block.getType());
                }

                // Place lava if it's air or a replaceable block
                if (block.getType() == Material.AIR || block.getType().isAir()) {
                    block.setType(Material.LAVA);
                    placedLava.add(key);
                }
            }
        }
    }

    /**
     * Cleans up all placed lava and restores original blocks
     */
    public void cleanup() {
        World world = arena.getWorld();
        if (world == null) {
            return;
        }

        // Remove all placed lava blocks
        for (String key : placedLava) {
            String[] parts = key.split(",");
            int x = Integer.parseInt(parts[0]);
            int y = Integer.parseInt(parts[1]);
            int z = Integer.parseInt(parts[2]);

            Block block = world.getBlockAt(x, y, z);
            if (block.getType() == Material.LAVA) {
                // Restore original block if we have it, otherwise set to air
                Material original = originalBlocks.get(key);
                if (original != null) {
                    block.setType(original);
                } else {
                    block.setType(Material.AIR);
                }
            }
        }

        placedLava.clear();
        originalBlocks.clear();
    }

    public int getCurrentY() {
        return currentY;
    }
}
