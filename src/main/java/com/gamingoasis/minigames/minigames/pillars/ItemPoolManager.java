package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.MinigamePlugin;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.logging.Level;

/**
 * Manages the item pool for Pillars of Fortune minigame
 */
public class ItemPoolManager {
    private final MinigamePlugin plugin;
    private final String itemPoolFile;
    private List<Material> itemPool;
    private final Random random;

    public ItemPoolManager(MinigamePlugin plugin, String itemPoolFile) {
        this.plugin = plugin;
        this.itemPoolFile = itemPoolFile;
        this.random = new Random();
        this.itemPool = new ArrayList<>();
        loadItemPool();
    }

    /**
     * Loads the item pool from the configuration file
     */
    public void loadItemPool() {
        itemPool.clear();
        
        try {
            FileConfiguration config = plugin.getConfigManager().getConfig(itemPoolFile);
            List<String> itemNames = config.getStringList("items");
            
            for (String itemName : itemNames) {
                try {
                    Material material = Material.valueOf(itemName.toUpperCase().trim());
                    itemPool.add(material);
                } catch (IllegalArgumentException e) {
                    plugin.getLogger().warning("Invalid item material in item pool: " + itemName);
                }
            }
            
            if (itemPool.isEmpty()) {
                plugin.getLogger().warning("Item pool is empty! Add items to " + itemPoolFile);
            } else {
                plugin.getLogger().info("Loaded " + itemPool.size() + " items into the item pool");
            }
        } catch (Exception e) {
            plugin.getLogger().log(Level.SEVERE, "Error loading item pool from " + itemPoolFile, e);
        }
    }

    /**
     * Gets a random item from the pool
     * @return A random ItemStack, or null if pool is empty
     */
    public ItemStack getRandomItem() {
        if (itemPool.isEmpty()) {
            return null;
        }
        
        Material material = itemPool.get(random.nextInt(itemPool.size()));
        return new ItemStack(material, 1);
    }

    /**
     * Gets a list of random items for shuffling
     * @param count Number of items to get
     * @return List of random ItemStacks
     */
    public List<ItemStack> getRandomItems(int count) {
        List<ItemStack> items = new ArrayList<>();
        
        if (itemPool.isEmpty()) {
            return items;
        }
        
        for (int i = 0; i < count; i++) {
            Material material = itemPool.get(random.nextInt(itemPool.size()));
            items.add(new ItemStack(material, 1));
        }
        
        return items;
    }

    /**
     * Reloads the item pool from disk
     */
    public void reload() {
        // Reload the config file first
        plugin.getConfigManager().reloadConfig(itemPoolFile);
        loadItemPool();
    }

    /**
     * Gets the current item pool size
     * @return Number of items in the pool
     */
    public int getPoolSize() {
        return itemPool.size();
    }
}
