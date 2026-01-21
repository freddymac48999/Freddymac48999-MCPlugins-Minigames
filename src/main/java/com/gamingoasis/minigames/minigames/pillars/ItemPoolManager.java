package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Manages the item pool loaded from an external file
 * Supports both whitelist and blacklist modes
 */
public class ItemPoolManager {
    private static final Random random = new Random();
    
    private final Plugin plugin;
    private final ConfigManager configManager;
    private final String itemPoolFile;
    private List<Material> itemPool;

    public ItemPoolManager(Plugin plugin, ConfigManager configManager, String itemPoolFile) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.itemPoolFile = itemPoolFile;
        this.itemPool = new ArrayList<>();
        loadItemPool();
    }

    /**
     * Loads the item pool from the configuration file
     * Supports both whitelist and blacklist modes based on BlackListedItems config
     */
    public void loadItemPool() {
        FileConfiguration config = configManager.getConfig(itemPoolFile);
        itemPool.clear();

        // Check if blacklist mode is enabled
        boolean blacklistMode = config.getBoolean("BlackListedItems", false);

        if (blacklistMode) {
            // Blacklist mode: Start with all valid item materials, exclude blacklisted ones
            Set<Material> blacklistedMaterials = new HashSet<>();
            
            // Try "Items" (capitalized) first, then fall back to "items" for compatibility
            List<String> blacklistStrings = config.getStringList("Items");
            if (blacklistStrings.isEmpty()) {
                blacklistStrings = config.getStringList("items");
            }
            
            for (String itemString : blacklistStrings) {
                try {
                    Material material = Material.valueOf(itemString.toUpperCase());
                    blacklistedMaterials.add(material);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid material in blacklist: " + itemString);
                }
            }

            // Get all valid item materials
            List<Material> allItemMaterials = getAllValidItemMaterials();
            
            // Remove blacklisted materials and filter to only materials that can create valid ItemStacks
            for (Material material : allItemMaterials) {
                if (!blacklistedMaterials.contains(material)) {
                    // Verify material can create a valid ItemStack before adding
                    try {
                        ItemStack test = new ItemStack(material, 1);
                        if (test != null && test.getType() != Material.AIR && test.getType() == material) {
                            itemPool.add(material);
                        }
                    } catch (Exception e) {
                        // Material can't be an ItemStack, skip it
                        plugin.getLogger().fine("Skipping material " + material + " - cannot create ItemStack");
                    }
                }
            }

            plugin.getLogger().info("Loaded " + itemPool.size() + " items into the pool (blacklist mode, excluded " + 
                    blacklistedMaterials.size() + " items)");
        } else {
            // Whitelist mode: Load items from list (backward compatibility)
            // Try "Items" (capitalized) first, then fall back to "items"
            List<String> itemStrings = config.getStringList("Items");
            if (itemStrings.isEmpty()) {
                itemStrings = config.getStringList("items");
            }
            
            for (String itemString : itemStrings) {
                try {
                    Material material = Material.valueOf(itemString.toUpperCase());
                    itemPool.add(material);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid material in item pool: " + itemString);
                }
            }

            if (itemPool.isEmpty()) {
                plugin.getLogger().warning("Item pool is empty! No items will be distributed.");
            } else {
                plugin.getLogger().info("Loaded " + itemPool.size() + " items into the pool (whitelist mode)");
            }
        }
    }

    /**
     * Gets all materials (items and blocks) - includes everything
     * Blacklisted materials (including air and bedrock) will be filtered out in loadItemPool()
     */
    private List<Material> getAllValidItemMaterials() {
        List<Material> validItems = new ArrayList<>();
        
        // Include all materials - blacklist will filter them
        for (Material material : Material.values()) {
            validItems.add(material);
        }
        
        return validItems;
    }

    /**
     * Gets a random item from the pool
     * If a material can't be converted to an ItemStack, retries with a new random material
     */
    public ItemStack getRandomItem() {
        if (itemPool.isEmpty()) {
            return null;
        }
        
        // Try multiple times to get a valid item (in case some materials can't be ItemStacks)
        int attempts = 0;
        int maxAttempts = 100; // Increased attempts since we want to keep trying
        
        while (attempts < maxAttempts) {
            Material material = itemPool.get(random.nextInt(itemPool.size()));
            try {
                ItemStack item = new ItemStack(material, 1);
                // Verify the ItemStack is valid (not air/null and matches the material)
                if (item != null && item.getType() != Material.AIR && item.getType() == material) {
                    return item;
                }
            } catch (IllegalArgumentException e) {
                // Material can't be converted to ItemStack (e.g., "END_GATEWAY isn't an item")
                // Remove invalid material from pool to avoid future issues
                itemPool.remove(material);
                plugin.getLogger().fine("Removed invalid material from pool: " + material);
                // Continue trying with another material
            } catch (Exception e) {
                // Other exceptions - log and try another material
                plugin.getLogger().fine("Error creating ItemStack for " + material + ": " + e.getMessage());
            }
            attempts++;
        }
        
        // If we couldn't get a valid item after multiple attempts, log and return null
        plugin.getLogger().warning("Could not get valid random item after " + maxAttempts + " attempts");
        return null;
    }

    /**
     * Gets multiple random items from the pool
     * If an item can't be created, retries until a valid item is found
     */
    public List<ItemStack> getRandomItems(int count) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemStack item = getRandomItem();
            if (item != null) {
                items.add(item);
            } else {
                // If we couldn't get an item, try one more time with different logic
                // This handles edge cases where pool might be temporarily empty
                if (!itemPool.isEmpty()) {
                    // Retry once more
                    item = getRandomItem();
                    if (item != null) {
                        items.add(item);
                    }
                }
            }
        }
        return items;
    }

    /**
     * Reloads the item pool from the file
     */
    public void reload() {
        loadItemPool();
    }

    public boolean isEmpty() {
        return itemPool.isEmpty();
    }
}
