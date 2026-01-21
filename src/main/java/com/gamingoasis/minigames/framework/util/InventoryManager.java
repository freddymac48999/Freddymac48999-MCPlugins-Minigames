package com.gamingoasis.minigames.framework.util;

import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Manages inventory save/restore for all minigames
 * All minigames must clear inventories going in and restore going out
 */
public class InventoryManager {
    private final Map<UUID, ItemStack[]> savedInventories;
    private final Map<UUID, ItemStack[]> savedArmor;
    
    public InventoryManager() {
        this.savedInventories = new HashMap<>();
        this.savedArmor = new HashMap<>();
    }
    
    /**
     * Saves a player's inventory and clears it
     * Called when player enters a match
     * 
     * @param player The player whose inventory to save
     */
    public void saveAndClearInventory(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        
        UUID playerId = player.getUniqueId();
        
        // Save inventory contents
        ItemStack[] contents = player.getInventory().getContents();
        ItemStack[] savedContents = new ItemStack[contents.length];
        for (int i = 0; i < contents.length; i++) {
            savedContents[i] = contents[i] != null ? contents[i].clone() : null;
        }
        savedInventories.put(playerId, savedContents);
        
        // Save armor
        ItemStack[] armor = player.getInventory().getArmorContents();
        ItemStack[] savedArmorContents = new ItemStack[armor.length];
        for (int i = 0; i < armor.length; i++) {
            savedArmorContents[i] = armor[i] != null ? armor[i].clone() : null;
        }
        savedArmor.put(playerId, savedArmorContents);
        
        // Clear inventory
        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
    }
    
    /**
     * Restores a player's saved inventory
     * Called when player leaves a match (win, loss, death, disconnect)
     * 
     * @param player The player whose inventory to restore
     */
    public void restoreInventory(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        
        UUID playerId = player.getUniqueId();
        
        // Restore inventory
        ItemStack[] savedContents = savedInventories.remove(playerId);
        if (savedContents != null) {
            player.getInventory().setContents(savedContents);
        }
        
        // Restore armor
        ItemStack[] savedArmorContents = savedArmor.remove(playerId);
        if (savedArmorContents != null) {
            player.getInventory().setArmorContents(savedArmorContents);
        }
    }
    
    /**
     * Clears a player's saved inventory without restoring
     * Used when player data should be cleaned up
     * 
     * @param player The player whose saved inventory to clear
     */
    public void clearSavedInventory(Player player) {
        if (player == null) {
            return;
        }
        
        UUID playerId = player.getUniqueId();
        savedInventories.remove(playerId);
        savedArmor.remove(playerId);
    }
    
    /**
     * Checks if a player has a saved inventory
     * 
     * @param player The player to check
     * @return true if player has saved inventory
     */
    public boolean hasSavedInventory(Player player) {
        if (player == null) {
            return false;
        }
        
        return savedInventories.containsKey(player.getUniqueId());
    }
    
    /**
     * Clears all saved inventories (used on plugin disable)
     */
    public void clearAll() {
        savedInventories.clear();
        savedArmor.clear();
    }
}
