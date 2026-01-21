package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.arena.Arena;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Level;

/**
 * Manages saving and restoring arena world state
 */
public class ArenaStateManager {
    private static final String SAVE_DIR = "arenas/saved";

    /**
     * Checks if a saved state exists for the arena
     */
    public static boolean hasSavedState(Arena arena) {
        Path saveFile = getSaveFile(arena);
        return Files.exists(saveFile);
    }

    /**
     * Saves the current arena state to file
     * @param async If true, save asynchronously. If false, save synchronously (blocking).
     */
    public static void saveArenaState(Arena arena, MinigamePlugin plugin, boolean async) {
        ArenaBounds bounds = ArenaBounds.fromCustomData(arena.getCustomData());
        if (bounds == null) {
            plugin.getLogger().warning("Cannot save arena state: no bounds for " + arena.getName());
            return;
        }

        Runnable saveTask = () -> {
            try {
                Path saveFile = getSaveFile(arena);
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
                    out.writeUTF("PILLARS_ARENA_STATE");
                    out.writeInt(1); // Version

                    // Write bounds
                    out.writeInt(bounds.getMinX());
                    out.writeInt(bounds.getMaxX());
                    out.writeInt(bounds.getMinZ());
                    out.writeInt(bounds.getMaxZ());
                    out.writeInt(minY);
                    out.writeInt(maxY);

                    // Write blocks
                    int blockCount = 0;
                    for (int x = bounds.getMinX(); x <= bounds.getMaxX(); x++) {
                        for (int z = bounds.getMinZ(); z <= bounds.getMaxZ(); z++) {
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
    public static void saveArenaState(Arena arena, MinigamePlugin plugin) {
        saveArenaState(arena, plugin, true);
    }

    /**
     * Restores arena state from saved file
     */
    public static void restoreArenaState(Arena arena, MinigamePlugin plugin) {
        Path saveFile = getSaveFile(arena);
        if (!Files.exists(saveFile)) {
            // No saved state yet - will be saved after first match
            return;
        }

        ArenaBounds bounds = ArenaBounds.fromCustomData(arena.getCustomData());
        if (bounds == null) {
            plugin.getLogger().warning("Cannot restore arena state: no bounds for " + arena.getName());
            return;
        }

        World world = arena.getWorld();
        if (world == null) {
            plugin.getLogger().warning("Cannot restore arena state: world is null for " + arena.getName());
            return;
        }

        // Clean up all entities (mobs, dropped items, projectiles, etc.) within arena bounds
        cleanupEntities(world, bounds, plugin);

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
        int clearMinX = bounds.getMinX() - fluidBuffer;
        int clearMaxX = bounds.getMaxX() + fluidBuffer;
        int clearMinZ = bounds.getMinZ() - fluidBuffer;
        int clearMaxZ = bounds.getMaxZ() + fluidBuffer;
        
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
            if (!header.equals("PILLARS_ARENA_STATE")) {
                plugin.getLogger().warning("Invalid arena state file for " + arena.getName());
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
     * Removes all entities within the arena bounds (with expanded buffer to catch mobs outside)
     */
    private static void cleanupEntities(World world, ArenaBounds bounds, MinigamePlugin plugin) {
        if (bounds == null || world == null) {
            return;
        }

        // Get Y range - clean entities in a reasonable height range
        // We'll check from bedrock to max height to catch everything
        int minY = -64; // Minimum Y in modern Minecraft
        int maxY = 320; // Maximum build height

        // Expand bounds with buffer to catch mobs that wandered outside arena
        int entityBuffer = 25; // Same buffer as fluid clearing
        int clearMinX = bounds.getMinX() - entityBuffer;
        int clearMaxX = bounds.getMaxX() + entityBuffer;
        int clearMinZ = bounds.getMinZ() - entityBuffer;
        int clearMaxZ = bounds.getMaxZ() + entityBuffer;

        int entityCount = 0;
        for (Entity entity : world.getEntities()) {
            // Skip players - they should already be teleported out
            if (entity.getType() == EntityType.PLAYER) {
                continue;
            }

            org.bukkit.Location loc = entity.getLocation();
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

    private static Path getSaveFile(Arena arena) {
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
