package com.gamingoasis.minigames.minigames.pillars;

import com.gamingoasis.minigames.framework.config.ConfigManager;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.logging.Level;

/**
 * Manages the item pool loaded from an external file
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
     */
    public void loadItemPool() {
        FileConfiguration config = configManager.getConfig(itemPoolFile);
        itemPool.clear();

        List<String> itemStrings = config.getStringList("items");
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
            plugin.getLogger().info("Loaded " + itemPool.size() + " items into the pool");
        }
    }

    /**
     * Gets a random item from the pool
     */
    public ItemStack getRandomItem() {
        if (itemPool.isEmpty()) {
            return null;
        }
        Material material = itemPool.get(random.nextInt(itemPool.size()));
        return new ItemStack(material, 1);
    }

    /**
     * Gets multiple random items from the pool
     */
    public List<ItemStack> getRandomItems(int count) {
        List<ItemStack> items = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ItemStack item = getRandomItem();
            if (item != null) {
                items.add(item);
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
