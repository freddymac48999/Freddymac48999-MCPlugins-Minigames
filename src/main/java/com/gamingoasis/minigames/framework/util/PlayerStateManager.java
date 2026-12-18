package com.gamingoasis.minigames.framework.util;

import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;

/**
 * Centralizes all player state reset operations
 */
public class PlayerStateManager {

    /**
     * Max health via the MAX_HEALTH attribute (Damageable#getMaxHealth is deprecated).
     * Falls back to 20 if the attribute is missing.
     */
    public static double getMaxHealth(Player player) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        return attr != null ? attr.getValue() : 20.0;
    }
    
    /**
     * Resets a player's state to default (full health, hunger, no effects, etc.)
     * 
     * @param player The player to reset
     */
    public static void resetPlayerState(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        
        // Clear all potion effects
        for (PotionEffect effect : player.getActivePotionEffects()) {
            player.removePotionEffect(effect.getType());
        }
        
        // Extinguish fire
        player.setFireTicks(0);
        
        // Reset food and saturation
        player.setFoodLevel(20);
        player.setSaturation(20.0f);
        player.setExhaustion(0.0f);
        
        // Reset health to max
        player.setHealth(getMaxHealth(player));
        
        // Reset fall distance to prevent fall damage
        player.setFallDistance(0);
    }
    
    /**
     * Resets a player's state and ensures they're not on fire
     * 
     * @param player The player to reset
     */
    public static void resetPlayerStateSafe(Player player) {
        resetPlayerState(player);
        
        // Additional safety check after a tick
        if (player.isOnline()) {
            org.bukkit.Bukkit.getScheduler().runTaskLater(
                org.bukkit.Bukkit.getPluginManager().getPlugin("MinigameFramework"),
                () -> {
                    if (player.isOnline()) {
                        player.setFallDistance(0);
                        player.setFireTicks(0);
                        // Ensure health is still max
                        if (player.getHealth() < getMaxHealth(player)) {
                            player.setHealth(getMaxHealth(player));
                        }
                    }
                },
                1L
            );
        }
    }
}
