package com.gamingoasis.minigames.framework.util;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Manages saving and restoring arena world state for all minigames
 */
public class ArenaStateManager {
    private static final String SAVE_DIR = "arenas/saved";
    private static final int DEFAULT_BUFFER = 10;

    /**
     * Checks if a saved state exists for the arena
     */
    public boolean hasSavedState(Arena arena) {
        Path saveFile = getSaveFile(arena);
        return saveFile != null && Files.exists(saveFile);
    }

    /**
     * Saves the current arena state to file
     * @param async If true, save asynchronously. If false, save synchronously (blocking).
     */
    public void saveArenaState(Arena arena, MinigamePlugin plugin, boolean async) {
        int[] bounds = getArenaBounds(arena);
        if (bounds == null) {
            plugin.getLogger().warning("Cannot save arena state: no bounds for " + arena.getName());
            return;
        }

        int minX = bounds[0];
        int maxX = bounds[1];
        int minZ = bounds[2];
        int maxZ = bounds[3];

        Runnable saveTask = () -> {
            try {
                Path saveFile = getSaveFile(arena);
                if (saveFile == null) {
                    plugin.getLogger().warning("Cannot save arena state: could not get save file for " + arena.getName());
                    return;
                }
                Files.createDirectories(saveFile.getParent());

                World world = arena.getWorld();
                if (world == null) {
                    plugin.getLogger().warning("Cannot save arena state: world is null for " + arena.getName());
                    return;
                }

                // Determine Y range - save a reasonable height above and below
                Object dqYObj = arena.getCustomData("dq_y");
                @SuppressWarnings("unchecked")
                int dqY = (dqYObj != null) ? (Integer) dqYObj : 0;
                int minY = Math.min(dqY - 20, 0); // Save 20 blocks below DQ or to bedrock
                int maxY = 320; // Maximum build height

                try (DataOutputStream out = new DataOutputStream(
                        new BufferedOutputStream(Files.newOutputStream(saveFile)))) {
                    // Write header
                    out.writeUTF("ARENA_STATE");
                    out.writeInt(1); // Version

                    // Write bounds
                    out.writeInt(minX);
                    out.writeInt(maxX);
                    out.writeInt(minZ);
                    out.writeInt(maxZ);
                    out.writeInt(minY);
                    out.writeInt(maxY);

                    // Write blocks
                    int blockCount = 0;
                    for (int x = minX; x <= maxX; x++) {
                        for (int z = minZ; z <= maxZ; z++) {
                            for (int y = minY; y <= maxY; y++) {
                                Block block = world.getBlockAt(x, y, z);
                                BlockData blockData = block.getBlockData();
                                
                                // Write block data as string (Bukkit's BlockData.toString())
                                out.writeUTF(blockData.getAsString());
                                blockCount++;
                            }
                        }
                    }

                    plugin.getLogger().info("Saved arena state for " + arena.getName() + 
                            " (" + blockCount + " blocks)");
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.SEVERE, 
                        "Failed to save arena state for " + arena.getName(), e);
            }
        };

        if (async) {
            CompletableFuture.runAsync(saveTask);
        } else {
            saveTask.run();
        }
    }

    /**
     * Saves the current arena state to file asynchronously
     */
    public void saveArenaState(Arena arena, MinigamePlugin plugin) {
        saveArenaState(arena, plugin, true);
    }

    /**
     * Restores arena state from saved file
     */
    public void restoreArenaState(Arena arena, MinigamePlugin plugin) {
        Path saveFile = getSaveFile(arena);
        if (saveFile == null || !Files.exists(saveFile)) {
            // No saved state yet - will be saved after first match
            return;
        }

        int[] bounds = getArenaBounds(arena);
        if (bounds == null) {
            plugin.getLogger().warning("Cannot restore arena state: no bounds for " + arena.getName());
            return;
        }

        World world = arena.getWorld();
        if (world == null) {
            plugin.getLogger().warning("Cannot restore arena state: world is null for " + arena.getName());
            return;
        }

        int minX = bounds[0];
        int maxX = bounds[1];
        int minZ = bounds[2];
        int maxZ = bounds[3];

        // Clean up all entities (mobs, dropped items, projectiles, etc.) within arena bounds
        cleanupEntities(world, minX, maxX, minZ, maxZ, plugin);

        // Clear all fluid blocks (lava and water, source and flowing) before restoring saved state
        // This ensures flowing fluids don't persist after restoration
        // Extend the clearing area beyond bounds to catch fluids that spread outside
        Object dqYObj = arena.getCustomData("dq_y");
        @SuppressWarnings("unchecked")
        int dqY = (dqYObj != null) ? (Integer) dqYObj : 0;
        int minY = Math.min(dqY - 20, -64); // Clear 20 blocks below DQ or to bedrock
        int maxY = 320; // Maximum build height
        
        // Add large buffer around arena bounds to catch flowing fluids that spread outside
        int fluidBuffer = 25; // Clear fluids 25 blocks outside arena bounds (increased for safety)
        int clearMinX = minX - fluidBuffer;
        int clearMaxX = maxX + fluidBuffer;
        int clearMinZ = minZ - fluidBuffer;
        int clearMaxZ = maxZ + fluidBuffer;
        
        int fluidsCleared = 0;
        for (int x = clearMinX; x <= clearMaxX; x++) {
            for (int z = clearMinZ; z <= clearMaxZ; z++) {
                for (int y = minY; y <= maxY; y++) {
                    Block block = world.getBlockAt(x, y, z);
                    Material type = block.getType();
                    // Clear both lava and water (source and flowing)
                    if (type == Material.LAVA || type == Material.WATER) {
                        block.setType(Material.AIR);
                        fluidsCleared++;
                    }
                }
            }
        }
        
        if (fluidsCleared > 0) {
            plugin.getLogger().info("Cleared " + fluidsCleared + " fluid blocks (including flowing) before restoration");
        }

        try (DataInputStream in = new DataInputStream(
                new BufferedInputStream(Files.newInputStream(saveFile)))) {
            
            // Read header
            String header = in.readUTF();
            if (!header.equals("ARENA_STATE") && !header.equals("PILLARS_ARENA_STATE")) {
                // Support both old and new headers for migration
                plugin.getLogger().warning("Invalid arena state file for " + arena.getName() + " (header: " + header + ")");
                return;
            }

            int version = in.readInt();
            if (version != 1) {
                plugin.getLogger().warning("Unsupported arena state version " + version + 
                        " for " + arena.getName());
                return;
            }

            // Read bounds (should match, but verify)
            int savedMinX = in.readInt();
            int savedMaxX = in.readInt();
            int savedMinZ = in.readInt();
            int savedMaxZ = in.readInt();
            int savedMinY = in.readInt();
            int savedMaxY = in.readInt();

            // Restore blocks
            int blockCount = 0;
            for (int x = savedMinX; x <= savedMaxX; x++) {
                for (int z = savedMinZ; z <= savedMaxZ; z++) {
                    for (int y = savedMinY; y <= savedMaxY; y++) {
                        String blockDataString = in.readUTF();
                        try {
                            BlockData blockData = Bukkit.createBlockData(blockDataString);
                            Block block = world.getBlockAt(x, y, z);
                            block.setBlockData(blockData);
                            blockCount++;
                        } catch (IllegalArgumentException e) {
                            plugin.getLogger().warning("Invalid block data at " + x + "," + y + "," + z + 
                                    ": " + blockDataString);
                        }
                    }
                }
            }

            plugin.getLogger().info("Restored arena state for " + arena.getName() + 
                    " (" + blockCount + " blocks)");
            
            // Clear fluids again after restoration to catch any that might have been restored or generated
            // Use the same buffer area as before
            int fluidsClearedAfter = 0;
            for (int x = clearMinX; x <= clearMaxX; x++) {
                for (int z = clearMinZ; z <= clearMaxZ; z++) {
                    for (int y = minY; y <= maxY; y++) {
                        Block block = world.getBlockAt(x, y, z);
                        Material type = block.getType();
                        // Clear both lava and water (source and flowing)
                        if (type == Material.LAVA || type == Material.WATER) {
                            block.setType(Material.AIR);
                            fluidsClearedAfter++;
                        }
                    }
                }
            }
            
            if (fluidsClearedAfter > 0) {
                plugin.getLogger().info("Cleared " + fluidsClearedAfter + " additional fluid blocks after restoration");
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, 
                    "Failed to restore arena state for " + arena.getName(), e);
        }
    }

    /**
     * Gets arena bounds from customData or calculates from spawn locations
     * @return int array [minX, maxX, minZ, maxZ] or null if cannot determine
     */
    private int[] getArenaBounds(Arena arena) {
        // Try to get from customData first
        Object boundsObj = arena.getCustomData("arena_bounds");
        if (boundsObj instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> bounds = (Map<String, Object>) boundsObj;
            Integer minX = (Integer) bounds.get("min_x");
            Integer maxX = (Integer) bounds.get("max_x");
            Integer minZ = (Integer) bounds.get("min_z");
            Integer maxZ = (Integer) bounds.get("max_z");
            if (minX != null && maxX != null && minZ != null && maxZ != null) {
                return new int[]{minX, maxX, minZ, maxZ};
            }
        }
        
        // Fallback: calculate from spawn locations
        List<Location> spawns = arena.getSpawnLocations();
        if (spawns == null || spawns.isEmpty()) {
            return null;
        }
        
        int minX = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE;
        int minZ = Integer.MAX_VALUE;
        int maxZ = Integer.MIN_VALUE;
        
        for (Location spawn : spawns) {
            int x = spawn.getBlockX();
            int z = spawn.getBlockZ();
            minX = Math.min(minX, x);
            maxX = Math.max(maxX, x);
            minZ = Math.min(minZ, z);
            maxZ = Math.max(maxZ, z);
        }
        
        // Add buffer
        return new int[]{minX - DEFAULT_BUFFER, maxX + DEFAULT_BUFFER, minZ - DEFAULT_BUFFER, maxZ + DEFAULT_BUFFER};
    }

    /**
     * Removes all entities within the arena bounds (with expanded buffer to catch mobs outside)
     */
    private void cleanupEntities(World world, int minX, int maxX, int minZ, int maxZ, MinigamePlugin plugin) {
        if (world == null) {
            return;
        }

        // Get Y range - clean entities in a reasonable height range
        // We'll check from bedrock to max height to catch everything
        int minY = -64; // Minimum Y in modern Minecraft
        int maxY = 320; // Maximum build height

        // Expand bounds with buffer to catch mobs that wandered outside arena
        int entityBuffer = 25; // Same buffer as fluid clearing
        int clearMinX = minX - entityBuffer;
        int clearMaxX = maxX + entityBuffer;
        int clearMinZ = minZ - entityBuffer;
        int clearMaxZ = maxZ + entityBuffer;

        int entityCount = 0;
        for (Entity entity : world.getEntities()) {
            // Skip players - they should already be teleported out
            if (entity.getType() == EntityType.PLAYER) {
                continue;
            }

            Location loc = entity.getLocation();
            int x = loc.getBlockX();
            int y = loc.getBlockY();
            int z = loc.getBlockZ();

            // Check if entity is within expanded arena bounds
            if (x >= clearMinX && x <= clearMaxX &&
                z >= clearMinZ && z <= clearMaxZ &&
                y >= minY && y <= maxY) {
                entity.remove();
                entityCount++;
            }
        }

        if (entityCount > 0) {
            plugin.getLogger().info("Cleaned up " + entityCount + " entities in arena (including " + entityBuffer + " block buffer)");
        }
    }

    private Path getSaveFile(Arena arena) {
        MinigamePlugin plugin = (MinigamePlugin) Bukkit.getPluginManager()
                .getPlugin("MinigameFramework");
        if (plugin == null) {
            return null;
        }

        File dataFolder = plugin.getDataFolder();
        String worldName = arena.getWorld().getName();
        String fileName = arena.getName() + "_" + worldName + ".dat";
        
        return new File(dataFolder, SAVE_DIR + "/" + arena.getName() + "/" + fileName).toPath();
    }
}
