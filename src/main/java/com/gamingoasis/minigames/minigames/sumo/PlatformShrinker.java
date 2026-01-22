package com.gamingoasis.minigames.minigames.sumo;

import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

import java.util.HashMap;
import java.util.Map;

public class PlatformShrinker {
    private final Arena arena;
    private final int originalMinX;
    private final int originalMaxX;
    private final int originalMinZ;
    private final int originalMaxZ;
    private final int floorY;
    private int shrinkIteration;
    
    // Store original block states for restoration
    private final Map<String, Material> originalBlocks;
    private boolean originalBlocksCaptured;

    public PlatformShrinker(Arena arena, Map<String, Object> platformData) {
        this.arena = arena;
        
        // Safely extract integer values, handling different numeric types
        this.originalMinX = safeGetInt(platformData, "min_x", 0);
        this.originalMaxX = safeGetInt(platformData, "max_x", 0);
        this.originalMinZ = safeGetInt(platformData, "min_z", 0);
        this.originalMaxZ = safeGetInt(platformData, "max_z", 0);
        this.floorY = safeGetInt(platformData, "floor_y", 0);
        this.shrinkIteration = 0;
        this.originalBlocks = new HashMap<>();
        this.originalBlocksCaptured = false;
        
        // Debug info
        org.bukkit.Bukkit.getLogger().info("PlatformShrinker initialized: X[" + originalMinX + "-" + originalMaxX + "] Z[" + originalMinZ + "-" + originalMaxZ + "] Y:" + floorY);
        
        // Capture original block states
        captureOriginalBlocks();
    }
    
    /**
     * Captures the original block states of the entire platform area
     */
    private void captureOriginalBlocks() {
        World world = arena.getWorld();
        if (world == null) {
            return;
        }
        
        // Get fresh world reference
        org.bukkit.World freshWorld = org.bukkit.Bukkit.getWorld(world.getName());
        if (freshWorld == null) {
            return;
        }
        world = freshWorld;
        
        // Ensure chunks are loaded
        world.getChunkAt(originalMinX >> 4, originalMinZ >> 4).load(true);
        world.getChunkAt(originalMaxX >> 4, originalMaxZ >> 4).load(true);
        
        // Capture all blocks in the platform area (floor_y and floor_y + 1)
        for (int x = originalMinX; x <= originalMaxX; x++) {
            for (int z = originalMinZ; z <= originalMaxZ; z++) {
                // Store floor level block
                Block block = world.getBlockAt(x, floorY, z);
                String key = x + "," + floorY + "," + z;
                originalBlocks.put(key, block.getType());
                
                // Store block above if it exists
                Block blockAbove = world.getBlockAt(x, floorY + 1, z);
                String keyAbove = x + "," + (floorY + 1) + "," + z;
                originalBlocks.put(keyAbove, blockAbove.getType());
            }
        }
        
        originalBlocksCaptured = true;
        org.bukkit.Bukkit.getLogger().info("Captured " + originalBlocks.size() + " original block states for platform restoration");
    }
    
    /**
     * Restores the platform to its original state
     */
    public void restorePlatform() {
        if (!originalBlocksCaptured || originalBlocks.isEmpty()) {
            org.bukkit.Bukkit.getLogger().warning("Cannot restore platform - original blocks not captured");
            return;
        }
        
        World world = arena.getWorld();
        if (world == null) {
            return;
        }
        
        // Get fresh world reference
        org.bukkit.World freshWorld = org.bukkit.Bukkit.getWorld(world.getName());
        if (freshWorld == null) {
            org.bukkit.Bukkit.getLogger().warning("Cannot restore platform - world not loaded");
            return;
        }
        world = freshWorld;
        
        // Verify we're on main thread
        if (!org.bukkit.Bukkit.isPrimaryThread()) {
            org.bukkit.Bukkit.getLogger().warning("Platform restoration must be called from main thread");
            return;
        }
        
        // Ensure chunks are loaded
        world.getChunkAt(originalMinX >> 4, originalMinZ >> 4).load(true);
        world.getChunkAt(originalMaxX >> 4, originalMaxZ >> 4).load(true);
        
        int blocksRestored = 0;
        
        // Restore all original blocks
        for (Map.Entry<String, Material> entry : originalBlocks.entrySet()) {
            String[] coords = entry.getKey().split(",");
            int x = Integer.parseInt(coords[0]);
            int y = Integer.parseInt(coords[1]);
            int z = Integer.parseInt(coords[2]);
            Material originalType = entry.getValue();
            
            Block block = world.getBlockAt(x, y, z);
            
            // Only restore if block is currently air (was removed during match)
            if (block.getType() == Material.AIR || block.getType() == Material.VOID_AIR || block.getType() == Material.CAVE_AIR) {
                try {
                    block.setType(originalType);
                    blocksRestored++;
                } catch (Exception e) {
                    org.bukkit.Bukkit.getLogger().warning("Failed to restore block at " + x + "," + y + "," + z + ": " + e.getMessage());
                }
            }
        }
        
        org.bukkit.Bukkit.getLogger().info("Restored " + blocksRestored + " blocks in arena " + arena.getName());
    }

    /**
     * Shrinks the platform by one layer
     * Removes the outermost ring of blocks, moving inward with each call
     */
    public void shrinkPlatform() {
        shrinkIteration++;
        
        // Calculate which layer to remove (0 = outermost, 1 = next layer in, etc.)
        // On first call (iteration 1): remove layer at offset 0 (original boundaries)
        // On second call (iteration 2): remove layer at offset 1
        int layerOffset = shrinkIteration - 1;
        
        // Calculate the coordinates of the layer to remove
        int removeMinX = originalMinX + layerOffset;
        int removeMaxX = originalMaxX - layerOffset;
        int removeMinZ = originalMinZ + layerOffset;
        int removeMaxZ = originalMaxZ - layerOffset;

        // Calculate current platform size
        int platformWidth = removeMaxX - removeMinX + 1;
        int platformDepth = removeMaxZ - removeMinZ + 1;

        // Stop shrinking if platform is too small - leave at least a small platform for players
        // Stop when smallest dimension is 1 block (leaves at least 1x1 or 1xN platform)
        if (removeMinX > removeMaxX || removeMinZ > removeMaxZ) {
            return; // Platform already gone
        }
        
        // Stop if we're about to remove the last row/column - leave at least 1 block in each dimension
        if (platformWidth <= 1 || platformDepth <= 1) {
            org.bukkit.Bukkit.getLogger().info("Platform shrinking stopped - minimum size reached (" + platformWidth + "x" + platformDepth + ")");
            return;
        }

        World world = arena.getWorld();
        if (world == null) {
            org.bukkit.Bukkit.getLogger().warning("World is null for arena " + arena.getName());
            return;
        }

        // Verify world is loaded and get fresh reference
        org.bukkit.World freshWorld = org.bukkit.Bukkit.getWorld(world.getName());
        if (freshWorld == null) {
            org.bukkit.Bukkit.getLogger().warning("World '" + world.getName() + "' is not loaded!");
            return;
        }
        world = freshWorld;

        org.bukkit.Bukkit.getLogger().info("Removing layer " + layerOffset + ": X[" + removeMinX + "-" + removeMaxX + "] Z[" + removeMinZ + "-" + removeMaxZ + "] at Y:" + floorY + " in world: " + world.getName());
        
        // Verify we're on main thread (required for block modifications)
        if (!org.bukkit.Bukkit.isPrimaryThread()) {
            org.bukkit.Bukkit.getLogger().warning("Platform shrinking called from async thread! This will fail.");
            return;
        }
        
        // Test a few sample blocks first to verify coordinates
        // Also check Y levels around floor_y in case blocks are at different heights
        org.bukkit.block.Block testBlock1 = world.getBlockAt(removeMinX, floorY, removeMinZ);
        org.bukkit.block.Block testBlock1Above = world.getBlockAt(removeMinX, floorY + 1, removeMinZ);
        org.bukkit.block.Block testBlock1Below = world.getBlockAt(removeMinX, floorY - 1, removeMinZ);
        org.bukkit.Bukkit.getLogger().info("Sample block at Corner1[" + removeMinX + "," + floorY + "," + removeMinZ + "]: " + 
            "Y" + floorY + "=" + testBlock1.getType() + 
            ", Y" + (floorY+1) + "=" + testBlock1Above.getType() + 
            ", Y" + (floorY-1) + "=" + testBlock1Below.getType());
        
        int blocksRemoved = 0;
        int blocksChecked = 0;
        int airBlocks = 0;
        
        // Ensure chunks are loaded
        org.bukkit.Chunk chunk1 = world.getChunkAt(removeMinX >> 4, removeMinZ >> 4);
        org.bukkit.Chunk chunk2 = world.getChunkAt(removeMaxX >> 4, removeMaxZ >> 4);
        chunk1.load(true);
        chunk2.load(true);
        org.bukkit.Bukkit.getLogger().info("Chunks loaded: " + chunk1.isLoaded() + ", " + chunk2.isLoaded());
        
        // Remove one complete rectangular ring (all 4 edges)
        
        // Remove North edge (entire row at min_z)
        for (int x = removeMinX; x <= removeMaxX; x++) {
            org.bukkit.block.Block block = world.getBlockAt(x, floorY, removeMinZ);
            blocksChecked++;
            
            // Get block type directly from block (should be current)
            Material blockType = block.getType();
            
            // Remove any non-air block (ice, stone, etc.)
            if (blockType == Material.AIR || blockType == Material.VOID_AIR || blockType == Material.CAVE_AIR) {
                airBlocks++;
            } else {
                // Remove the block - use setBlockData for more reliable changes
                try {
                    org.bukkit.block.data.BlockData airData = Material.AIR.createBlockData();
                    block.setBlockData(airData);
                    blocksRemoved++;
                    org.bukkit.Bukkit.getLogger().info("Removed block at " + x + "," + floorY + "," + removeMinZ + " (was " + blockType + ")");
                } catch (Exception e) {
                    // Fallback to setType if setBlockData fails
                    try {
                        block.setType(Material.AIR);
                        blocksRemoved++;
                        org.bukkit.Bukkit.getLogger().info("Removed block at " + x + "," + floorY + "," + removeMinZ + " (was " + blockType + ")");
                    } catch (Exception e2) {
                        org.bukkit.Bukkit.getLogger().warning("Failed to remove block at " + x + "," + floorY + "," + removeMinZ + ": " + e2.getMessage());
                    }
                }
            }
            // Also remove block above if it exists
            org.bukkit.block.Block blockAbove = world.getBlockAt(x, floorY + 1, removeMinZ);
            Material aboveType = blockAbove.getType();
            if (aboveType != Material.AIR && aboveType != Material.VOID_AIR && aboveType != Material.CAVE_AIR) {
                blockAbove.setType(Material.AIR);
            }
        }
        
        // Remove South edge (entire row at max_z)
        for (int x = removeMinX; x <= removeMaxX; x++) {
            org.bukkit.block.Block block = world.getBlockAt(x, floorY, removeMaxZ);
            blocksChecked++;
            Material blockType = block.getType();
            if (blockType == Material.AIR || blockType == Material.VOID_AIR || blockType == Material.CAVE_AIR) {
                airBlocks++;
            } else {
                try {
                    block.setBlockData(Material.AIR.createBlockData());
                    blocksRemoved++;
                    org.bukkit.Bukkit.getLogger().info("Removed block at " + x + "," + floorY + "," + removeMaxZ + " (was " + blockType + ")");
                } catch (Exception e) {
                    try {
                        block.setType(Material.AIR);
                        blocksRemoved++;
                    } catch (Exception e2) {
                        org.bukkit.Bukkit.getLogger().warning("Failed to remove block at " + x + "," + floorY + "," + removeMaxZ);
                    }
                }
            }
            org.bukkit.block.Block blockAbove = world.getBlockAt(x, floorY + 1, removeMaxZ);
            Material aboveType = blockAbove.getType();
            if (aboveType != Material.AIR && aboveType != Material.VOID_AIR && aboveType != Material.CAVE_AIR) {
                blockAbove.setType(Material.AIR);
            }
        }
        
        // Remove West edge (min_x) - skip corners already removed by North/South edges
        for (int z = removeMinZ + 1; z < removeMaxZ; z++) {
            org.bukkit.block.Block block = world.getBlockAt(removeMinX, floorY, z);
            blocksChecked++;
            Material blockType = block.getType();
            if (blockType == Material.AIR || blockType == Material.VOID_AIR || blockType == Material.CAVE_AIR) {
                airBlocks++;
            } else {
                try {
                    block.setBlockData(Material.AIR.createBlockData());
                    blocksRemoved++;
                    org.bukkit.Bukkit.getLogger().info("Removed block at " + removeMinX + "," + floorY + "," + z + " (was " + blockType + ")");
                } catch (Exception e) {
                    try {
                        block.setType(Material.AIR);
                        blocksRemoved++;
                    } catch (Exception e2) {
                        org.bukkit.Bukkit.getLogger().warning("Failed to remove block at " + removeMinX + "," + floorY + "," + z);
                    }
                }
            }
            org.bukkit.block.Block blockAbove = world.getBlockAt(removeMinX, floorY + 1, z);
            Material aboveType = blockAbove.getType();
            if (aboveType != Material.AIR && aboveType != Material.VOID_AIR && aboveType != Material.CAVE_AIR) {
                blockAbove.setType(Material.AIR);
            }
        }
        
        // Remove East edge (max_x) - skip corners already removed by North/South edges
        for (int z = removeMinZ + 1; z < removeMaxZ; z++) {
            org.bukkit.block.Block block = world.getBlockAt(removeMaxX, floorY, z);
            blocksChecked++;
            Material blockType = block.getType();
            if (blockType == Material.AIR || blockType == Material.VOID_AIR || blockType == Material.CAVE_AIR) {
                airBlocks++;
            } else {
                try {
                    block.setBlockData(Material.AIR.createBlockData());
                    blocksRemoved++;
                    org.bukkit.Bukkit.getLogger().info("Removed block at " + removeMaxX + "," + floorY + "," + z + " (was " + blockType + ")");
                } catch (Exception e) {
                    try {
                        block.setType(Material.AIR);
                        blocksRemoved++;
                    } catch (Exception e2) {
                        org.bukkit.Bukkit.getLogger().warning("Failed to remove block at " + removeMaxX + "," + floorY + "," + z);
                    }
                }
            }
            org.bukkit.block.Block blockAbove = world.getBlockAt(removeMaxX, floorY + 1, z);
            Material aboveType = blockAbove.getType();
            if (aboveType != Material.AIR && aboveType != Material.VOID_AIR && aboveType != Material.CAVE_AIR) {
                blockAbove.setType(Material.AIR);
            }
        }
        
        org.bukkit.Bukkit.getLogger().info("Checked " + blocksChecked + " blocks, removed " + blocksRemoved + ", already air: " + airBlocks + " in layer " + layerOffset);
    }

    public int getShrinkIteration() {
        return shrinkIteration;
    }
    
    /**
     * Safely extracts an integer value from a map, handling different numeric types
     * 
     * @param map The map to extract from
     * @param key The key to look up
     * @param defaultValue The default value if key is missing or invalid
     * @return The integer value, or defaultValue if not found/invalid
     */
    private static int safeGetInt(Map<String, Object> map, String key, int defaultValue) {
        Object value = map.get(key);
        if (value == null) {
            return defaultValue;
        }
        
        try {
            if (value instanceof Number) {
                return ((Number) value).intValue();
            } else if (value instanceof String) {
                return Integer.parseInt((String) value);
            } else {
                org.bukkit.Bukkit.getLogger().warning("Platform data key '" + key + "' is not a number (type: " + value.getClass().getSimpleName() + ") - using default " + defaultValue);
                return defaultValue;
            }
        } catch (NumberFormatException e) {
            org.bukkit.Bukkit.getLogger().warning("Platform data key '" + key + "' cannot be parsed as integer - using default " + defaultValue);
            return defaultValue;
        }
    }
}
