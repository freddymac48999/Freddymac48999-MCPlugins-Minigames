package com.gamingoasis.minigames.minigames.pillars;

import org.bukkit.Location;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.List;

/**
 * Generates pillar spawn positions in a circle
 */
public class PillarSpawnGenerator {
    
    /**
     * Generates circular spawn positions for pillars
     * @param center The center point of the circle
     * @param radius The radius of the circle
     * @param playerCount Number of players (number of pillars)
     * @param world The world to create locations in
     * @return List of spawn locations evenly spaced in a circle
     */
    public List<Location> generateSpawns(Location center, double radius, int playerCount, World world) {
        List<Location> spawns = new ArrayList<>();
        
        if (playerCount <= 0 || radius <= 0) {
            return spawns;
        }
        
        double angleStep = 360.0 / playerCount;
        
        for (int i = 0; i < playerCount; i++) {
            // Calculate angle in radians
            double angleDegrees = i * angleStep;
            double angleRadians = Math.toRadians(angleDegrees);
            
            // Calculate position
            double x = center.getX() + radius * Math.cos(angleRadians);
            double z = center.getZ() + radius * Math.sin(angleRadians);
            double y = center.getY();
            
            // Calculate yaw to face center (180 degrees from angle)
            float yaw = (float) (angleDegrees + 180.0);
            // Normalize yaw to 0-360
            while (yaw < 0) yaw += 360;
            while (yaw >= 360) yaw -= 360;
            
            Location spawn = new Location(world, x, y, z, yaw, 0.0f);
            spawns.add(spawn);
        }
        
        return spawns;
    }
}
