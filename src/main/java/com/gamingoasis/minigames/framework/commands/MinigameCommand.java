package com.gamingoasis.minigames.framework.commands;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.queue.QueueManager;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import com.gamingoasis.minigames.framework.minigame.Minigame;
import com.gamingoasis.minigames.minigames.pillars.PillarsMinigame;
import com.gamingoasis.minigames.minigames.sumo.SumoMinigame;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.bukkit.Location;
import org.bukkit.configuration.file.FileConfiguration;

public class MinigameCommand implements CommandExecutor, TabCompleter {
    private final MinigameRegistry registry;
    private final QueueManager queueManager;
    private final MatchManager matchManager;
    private final MinigamePlugin plugin;

    public MinigameCommand(MinigamePlugin plugin, MinigameRegistry registry, QueueManager queueManager, MatchManager matchManager) {
        this.plugin = plugin;
        this.registry = registry;
        this.queueManager = queueManager;
        this.matchManager = matchManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendUsage(sender);
            return true;
        }

        String subCommand = args[0].toLowerCase();

        if (subCommand.equals("reload")) {
            handleReload(sender);
            return true;
        }

        if (!(sender instanceof Player)) {
            sender.sendMessage("§cThis command can only be used by players!");
            return true;
        }

        Player player = (Player) sender;

        if (subCommand.equals("list")) {
            listMinigames(player);
            return true;
        }
        
        // Universal leave command
        if (subCommand.equals("leave")) {
            handleUniversalLeave(player);
            return true;
        }
        
        // Universal win command (admin only)
        if (subCommand.equals("win")) {
            if (!sender.hasPermission("minigames.admin") && !sender.isOp()) {
                sender.sendMessage("§cYou do not have permission to use this command!");
                return true;
            }
            return handleWinCommand(sender, args);
        }

        // Get minigame by command name
        Minigame minigame = registry.getMinigameByCommand(subCommand);
        if (minigame == null) {
            player.sendMessage("§cUnknown minigame: " + subCommand);
            player.sendMessage("§7Use /mg list to see available minigames.");
            return true;
        }

        // Handle pillars-specific commands
        if (minigame instanceof PillarsMinigame) {
            return handlePillarsCommand(player, (PillarsMinigame) minigame, args);
        }

        // Handle sumo-specific commands
        if (minigame instanceof SumoMinigame) {
            return handleSumoCommand(player, (SumoMinigame) minigame, args);
        }

        if (args.length == 1) {
            // Default to join
            handleJoin(player, minigame);
            return true;
        }

        String action = args[1].toLowerCase();

        switch (action) {
            case "join":
                handleJoin(player, minigame);
                break;
            case "leave":
                handleLeave(player, minigame);
                break;
            default:
                player.sendMessage("§cUnknown action: " + action);
                player.sendMessage("§7Available actions: join, leave");
                break;
        }

        return true;
    }

    private void sendUsage(CommandSender sender) {
        sender.sendMessage("§6=== Minigame Framework ===");
        sender.sendMessage("§7/mg list - List available minigames");
        sender.sendMessage("§7/mg reload - Reload configuration files (requires permission)");
        if (sender.hasPermission("minigames.admin") || sender.isOp()) {
            sender.sendMessage("§7/mg win <player> - Force a player to win their current match (admin)");
        }
        if (sender instanceof Player) {
            sender.sendMessage("§7/mg leave - Leave your current queue");
            sender.sendMessage("§7/mg <gametype> - Join a minigame queue");
            sender.sendMessage("§7/mg <gametype> join - Join a minigame queue");
            sender.sendMessage("§7/mg <gametype> leave - Leave a minigame queue");
        }
    }

    private void handleReload(CommandSender sender) {
        if (!sender.hasPermission("minigames.reload") && !sender.isOp()) {
            sender.sendMessage("§cYou do not have permission to use this command!");
            return;
        }

        sender.sendMessage("§7Reloading minigame configuration...");
        
        try {
            plugin.reloadConfigs();
            sender.sendMessage("§aConfiguration reloaded successfully!");
        } catch (Exception e) {
            sender.sendMessage("§cError reloading configuration: " + e.getMessage());
            plugin.getLogger().severe("Error reloading configuration: " + e.getMessage());
            e.printStackTrace();
        }
    }
    
    /**
     * Handles the universal win command
     * /mg win <player> - Forces a player to win their current match
     */
    private boolean handleWinCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage("§cUsage: /mg win <player>");
            sender.sendMessage("§7Forces a player to win their current match");
            return true;
        }
        
        String targetName = args[1];
        Player targetPlayer = org.bukkit.Bukkit.getPlayer(targetName);
        
        if (targetPlayer == null || !targetPlayer.isOnline()) {
            sender.sendMessage("§cPlayer '" + targetName + "' is not online!");
            return true;
        }
        
        com.gamingoasis.minigames.framework.match.BaseMatch match = matchManager.getMatch(targetPlayer);
        if (match == null) {
            sender.sendMessage("§cPlayer '" + targetName + "' is not in a match!");
            return true;
        }
        
        // End the match with the target player as winner
        match.end(targetPlayer);
        sender.sendMessage("§aForced " + targetName + " to win their match!");
        targetPlayer.sendMessage("§6You have been declared the winner by an administrator!");
        
        return true;
    }

    private void listMinigames(Player player) {
        List<Minigame> minigames = new ArrayList<>(registry.getAllMinigames());

        if (minigames.isEmpty()) {
            player.sendMessage("§cNo minigames are currently available.");
            return;
        }

        player.sendMessage("§6=== Available Minigames ===");
        for (Minigame minigame : minigames) {
            List<String> types = minigame.getArenaTypes();
            if (types != null && !types.isEmpty()) {
                player.sendMessage("§7- §e" + minigame.getDisplayName() + " §7(" + minigame.getCommandName() + ")");
                String minigameName = minigame.getName();
                for (String arenaType : types) {
                    int queueSize = queueManager.getQueueSize(minigameName, arenaType);
                    int max = minigame.getMaxPlayers(arenaType);
                    int required = minigame.getRequiredPlayers(arenaType);
                    String label = getTypeLabel(arenaType, max);
                    player.sendMessage("    §7" + label + ": §a" + queueSize + "§7/§a" + max + " §7(starts with " + required + " players)");
                }
            } else {
                int queueSize = queueManager.getQueueSize(minigame.getName());
                player.sendMessage("§7- §e" + minigame.getDisplayName() + " §7(" + minigame.getCommandName() + ")");
                player.sendMessage("  §7Players in queue: §a" + queueSize);
                int req = minigame.getRequiredPlayers();
                if (req > 0) {
                    player.sendMessage("  §7Required players: §a" + req);
                }
            }
        }
    }

    private String getTypeLabel(String arenaType, int max) {
        if (max == 2) {
            return arenaType + " (1v1)";
        }
        return arenaType + " (" + max + " FFA)";
    }

    private void handleJoin(Player player, Minigame minigame) {
        if (matchManager.isInMatch(player)) {
            player.sendMessage("§cYou are already in a match!");
            return;
        }

        if (queueManager.isInQueue(player)) {
            player.sendMessage("§cYou are already in a queue!");
            return;
        }

        if (queueManager.joinQueue(player, minigame.getName())) {
            int queueSize = queueManager.getQueueSize(minigame.getName());
            player.sendMessage("§aYou have joined the " + minigame.getDisplayName() + " queue!");
            player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + minigame.getRequiredPlayers());
        } else {
            player.sendMessage("§cFailed to join the queue!");
        }
    }

    private void handleLeave(Player player, Minigame minigame) {
        if (queueManager.leaveQueue(player)) {
            player.sendMessage("§aYou have left the " + minigame.getDisplayName() + " queue!");
        } else {
            player.sendMessage("§cYou are not in the " + minigame.getDisplayName() + " queue!");
        }
    }

    private void handleUniversalLeave(Player player) {
        // First check if player is in a queue
        if (queueManager.isInQueue(player)) {
            if (queueManager.leaveQueue(player)) {
                player.sendMessage("§aYou have left the queue!");
            } else {
                player.sendMessage("§cFailed to leave the queue!");
            }
            return;
        }
        
        // Check if player is in a match
        if (matchManager.isInMatch(player)) {
            com.gamingoasis.minigames.framework.match.BaseMatch match = matchManager.getMatch(player);
            if (match != null) {
                // Use exit handler to restore inventory and teleport player
                plugin.getExitHandler().exitPlayer(player, com.gamingoasis.minigames.framework.util.ExitHandler.ExitReason.LOSS, match);
                
                // Handle player leave logic (winner determination, etc.)
                match.onPlayerLeave(player);
                
                player.sendMessage("§cYou have left the match!");
            } else {
                player.sendMessage("§cYou are not in a match!");
            }
            return;
        }
        
        // Player is not in a queue or match
        player.sendMessage("§cYou are not in a queue or match!");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // First argument: list, leave, reload, win, or minigame names
            completions.add("list");
            completions.add("leave");
            if (sender.hasPermission("minigames.reload") || sender.isOp()) {
                completions.add("reload");
            }
            if (sender.hasPermission("minigames.admin") || sender.isOp()) {
                completions.add("win");
            }
            for (Minigame minigame : registry.getAllMinigames()) {
                completions.add(minigame.getCommandName());
            }
        } else if (args.length == 2) {
            // Second argument: player name for win command, or actions if a minigame was selected
            if (args[0].equalsIgnoreCase("win")) {
                // Suggest online players
                for (Player player : org.bukkit.Bukkit.getOnlinePlayers()) {
                    completions.add(player.getName());
                }
            } else {
                Minigame minigame = registry.getMinigameByCommand(args[0]);
                if (minigame != null) {
                    completions.add("join");
                    completions.add("leave");
                }
            }
        }

        // Handle pillars-specific tab completion
        if (args.length >= 1) {
            Minigame minigame = registry.getMinigameByCommand(args[0]);
            if (minigame instanceof PillarsMinigame) {
                return handlePillarsTabComplete(sender, args);
            }
            if (minigame instanceof SumoMinigame) {
                return handleSumoTabComplete(sender, args);
            }
        }

        String current = args[args.length - 1].toLowerCase();
        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(current))
                .collect(Collectors.toList());
    }

    private boolean handlePillarsCommand(Player player, PillarsMinigame pillars, String[] args) {
        if (args.length == 1) {
            // Show pillars-specific help
            player.sendMessage("§6=== Pillars of Fortune ===");
            player.sendMessage("§7/mg pillars join <type> - Join an arena queue");
            player.sendMessage("§7  Types: type1 (1v1), type2 (4 FFA), type3 (8 FFA), type4 (16 FFA)");
            player.sendMessage("§7/mg pillars leave - Leave queue");
            if (player.hasPermission("minigames.admin") || player.isOp()) {
                player.sendMessage("§7/mg pillars create <name> <type> - Create arena config");
                player.sendMessage("§7/mg pillars reload - Reload item pool");
                player.sendMessage("§7/mg pillars setworld <arenaName> - Set arena world");
                player.sendMessage("§7/mg pillars setspawn <arenaName> <spawnIndex> - Set spawn location");
                player.sendMessage("§7/mg pillars setdqlevel <arenaName> - Set DQ level");
            }
            return true;
        }

        String action = args[1].toLowerCase();

        // Admin commands
        if (player.hasPermission("minigames.admin") || player.isOp()) {
            if (action.equals("reload")) {
                pillars.reloadItemPool();
                player.sendMessage("§aItem pool reloaded!");
                return true;
            }
            if (action.equals("create")) {
                return handlePillarsCreate(player, args);
            }
            if (action.equals("setworld")) {
                return handlePillarsSetWorld(player, args);
            }
            if (action.equals("setspawn")) {
                return handlePillarsSetSpawn(player, args);
            }
            if (action.equals("setdqlevel")) {
                return handlePillarsSetDqLevel(player, args);
            }
        }

        // Player commands
        if (action.equals("join")) {
            if (args.length < 3) {
                player.sendMessage("§cUsage: /mg pillars join <type1|type2|type3|type4>");
                return true;
            }

            String arenaName = args[2].toLowerCase();
            if (!arenaName.equals("type1") && !arenaName.equals("type2") && 
                !arenaName.equals("type3") && !arenaName.equals("type4")) {
                player.sendMessage("§cInvalid arena type! Use: type1 (1v1), type2 (4 FFA), type3 (8 FFA), or type4 (16 FFA)");
                return true;
            }

            if (matchManager.isInMatch(player)) {
                player.sendMessage("§cYou are already in a match!");
                return true;
            }

            if (queueManager.isInQueue(player)) {
                player.sendMessage("§cYou are already in a queue!");
                return true;
            }

            if (queueManager.joinQueue(player, "pillars", arenaName)) {
                int queueSize = queueManager.getQueueSize("pillars", arenaName);
                int required = pillars.getRequiredPlayers(arenaName);
                int max = pillars.getMaxPlayers(arenaName);
                player.sendMessage("§aYou have joined " + arenaName + " queue!");
                player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + max + " §7(starts with " + required + " players)");
            } else {
                player.sendMessage("§cFailed to join the queue!");
            }
            return true;
        }

        if (action.equals("leave")) {
            if (queueManager.leaveQueue(player)) {
                player.sendMessage("§aYou have left the queue!");
            } else {
                player.sendMessage("§cYou are not in a queue!");
            }
            return true;
        }

        player.sendMessage("§cUnknown action: " + action);
        return true;
    }

    private List<String> handlePillarsTabComplete(CommandSender sender, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 2) {
            completions.add("join");
            completions.add("leave");
            if (sender.hasPermission("minigames.admin") || sender.isOp()) {
                completions.add("reload");
                completions.add("create");
                completions.add("setworld");
                completions.add("setspawn");
                completions.add("setdqlevel");
            }
        } else if (args.length == 3) {
            String action = args[1].toLowerCase();
            if (action.equals("join")) {
                completions.add("type1");
                completions.add("type2");
                completions.add("type3");
                completions.add("type4");
            } else if (action.equals("create")) {
                // No completions for arena name (user must type it)
            } else if (action.equals("setworld") || action.equals("setspawn") || action.equals("setdqlevel")) {
                // Suggest arena names
                completions.addAll(getArenaNames("pillars"));
            }
        } else if (args.length == 4 && args[1].equalsIgnoreCase("create")) {
            completions.add("type1");
            completions.add("type2");
            completions.add("type3");
            completions.add("type4");
        } else if (args.length == 4 && args[1].equalsIgnoreCase("setspawn")) {
            // Suggest spawn indices based on arena
            String arenaName = args[2];
            if (arenaExists("pillars", arenaName)) {
                String configFile = getArenaFilePath("pillars", arenaName);
                FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
                List<Map<?, ?>> spawnsList = config.getMapList("spawns");
                int spawnCount = spawnsList.size();
                int maxIndex = getMaxSpawnIndex(spawnCount, false);
                if (maxIndex > 0) {
                    for (int i = 1; i <= maxIndex; i++) {
                        completions.add(String.valueOf(i));
                    }
                }
            }
        }

        String current = args[args.length - 1].toLowerCase();
        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(current))
                .collect(Collectors.toList());
    }

    private boolean handlePillarsCreate(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage("§cUsage: /mg pillars create <ARENANAME> <ARENATYPE>");
            player.sendMessage("§7Arena types: type1 (1v1), type2 (4 FFA), type3 (8 FFA), type4 (16 FFA)");
            return true;
        }

        String arenaName = args[2];
        String arenaType = args[3].toLowerCase();

        // Validate arena type
        int spawnCount;
        switch (arenaType) {
            case "type1":
                spawnCount = 2;  // 1v1
                break;
            case "type2":
                spawnCount = 4;  // 4 FFA
                break;
            case "type3":
                spawnCount = 8;  // 8 FFA
                break;
            case "type4":
                spawnCount = 16; // 16 FFA
                break;
            default:
                player.sendMessage("§cInvalid arena type! Use: type1, type2, type3, or type4");
                return true;
        }

        // Get the arena file path
        String arenasDir = "arenas/pillars";
        String configFile = arenasDir + "/" + arenaName + ".yml";
        
        // Check if arena already exists
        java.io.File arenaFile = new java.io.File(plugin.getDataFolder(), configFile);
        if (arenaFile.exists()) {
            player.sendMessage("§cAn arena with the name '" + arenaName + "' already exists!");
            return true;
        }

        // Create the arena configuration
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfigManager().getConfig(configFile);

        // Set world to empty string (blank)
        config.set("world", "");

        // Create spawns list with default values
        java.util.List<java.util.Map<String, Object>> spawnsList = new java.util.ArrayList<>();
        for (int i = 0; i < spawnCount; i++) {
            java.util.Map<String, Object> spawnMap = new java.util.HashMap<>();
            spawnMap.put("x", 0.0);
            spawnMap.put("y", 0.0);
            spawnMap.put("z", 0.0);
            spawnMap.put("yaw", 0.0);
            spawnMap.put("pitch", 0.0);
            spawnsList.add(spawnMap);
        }
        config.set("spawns", spawnsList);

        // Set dq_y to default 0
        config.set("dq_y", 0);

        // Save the config
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aCreated arena configuration: §e" + arenaName);
        player.sendMessage("§7Type: §e" + arenaType + " §7(" + spawnCount + " spawns)");
        player.sendMessage("§7Edit the config file to set world name and spawn locations:");
        player.sendMessage("§7Location: §eplugins/" + plugin.getName() + "/" + configFile);
        player.sendMessage("§7After editing, use §e/mg reload §7to load the arena.");

        return true;
    }

    private boolean handlePillarsSetWorld(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /mg pillars setworld <arenaName>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("pillars", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String configFile = getArenaFilePath("pillars", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        String worldName = player.getWorld().getName();
        config.set("world", worldName);
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet world for arena §e" + arenaName + " §ato §e" + worldName);
        return true;
    }

    private boolean handlePillarsSetSpawn(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage("§cUsage: /mg pillars setspawn <arenaName> <spawnIndex>");
            player.sendMessage("§7Spawn index: 1-2 for type1, 1-4 for type2, 1-8 for type3, 1-16 for type4");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("pillars", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        int spawnIndex;
        try {
            spawnIndex = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            player.sendMessage("§cInvalid spawn index! Must be a number.");
            return true;
        }

        String configFile = getArenaFilePath("pillars", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        // Get current spawns list
        List<Map<?, ?>> spawnsList = config.getMapList("spawns");
        int spawnCount = spawnsList.size();
        
        // Validate spawn index
        int maxIndex = getMaxSpawnIndex(spawnCount, false);
        if (maxIndex == -1) {
            player.sendMessage("§cInvalid arena configuration! Arena has " + spawnCount + " spawns (expected 2, 4, 8, or 16).");
            return true;
        }
        
        if (spawnIndex < 1 || spawnIndex > maxIndex) {
            player.sendMessage("§cInvalid spawn index! For this arena type, valid range is 1-" + maxIndex);
            return true;
        }

        // Convert 1-based to 0-based
        int listIndex = spawnIndex - 1;
        
        // Ensure spawns list is large enough
        while (spawnsList.size() <= listIndex) {
            Map<String, Object> spawnMap = new java.util.HashMap<>();
            spawnMap.put("x", 0.0);
            spawnMap.put("y", 0.0);
            spawnMap.put("z", 0.0);
            spawnMap.put("yaw", 0.0);
            spawnMap.put("pitch", 0.0);
            spawnsList.add(spawnMap);
        }

        // Get player location and center on block
        Location centeredLoc = centerOnBlock(player.getLocation());
        
        // Update spawn at index
        Map<String, Object> spawnMap = new java.util.HashMap<>();
        spawnMap.put("x", centeredLoc.getX());
        spawnMap.put("y", centeredLoc.getY());
        spawnMap.put("z", centeredLoc.getZ());
        spawnMap.put("yaw", centeredLoc.getYaw());
        spawnMap.put("pitch", centeredLoc.getPitch());
        spawnsList.set(listIndex, spawnMap);
        
        config.set("spawns", spawnsList);
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet spawn §e" + spawnIndex + " §afor arena §e" + arenaName);
        return true;
    }

    private boolean handlePillarsSetDqLevel(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /mg pillars setdqlevel <arenaName>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("pillars", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String configFile = getArenaFilePath("pillars", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        int dqY = (int) Math.floor(player.getLocation().getY()) - 1;
        config.set("dq_y", dqY);
        
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet DQ level for arena §e" + arenaName + " §ato §e" + dqY);
        return true;
    }

    private boolean handleSumoCommand(Player player, SumoMinigame sumo, String[] args) {
        if (args.length == 1) {
            // Show sumo-specific help
            player.sendMessage("§6=== Sumo Arena ===");
            player.sendMessage("§7/mg sumo join <type> - Join an arena queue");
            player.sendMessage("§7  Types: type1 (1v1), type2 (4 FFA)");
            player.sendMessage("§7/mg sumo leave - Leave queue");
            if (player.hasPermission("minigames.admin") || player.isOp()) {
                player.sendMessage("§7/mg sumo create <name> <type> - Create arena config");
                player.sendMessage("§7/mg sumo setworld <arenaName> - Set arena world");
                player.sendMessage("§7/mg sumo setspawn <arenaName> <spawnIndex> - Set spawn location");
                player.sendMessage("§7/mg sumo addcorner <arenaName> <corner1|corner2> - Set corner");
                player.sendMessage("§7/mg sumo setdqlevel <arenaName> - Set DQ level");
                player.sendMessage("§7/mg sumo setfloorlevel <arenaName> - Set floor level");
            }
            return true;
        }

        String action = args[1].toLowerCase();

        // Admin commands
        if (player.hasPermission("minigames.admin") || player.isOp()) {
            if (action.equals("create")) {
                return handleSumoCreate(player, args);
            }
            if (action.equals("setworld")) {
                return handleSumoSetWorld(player, args);
            }
            if (action.equals("setspawn")) {
                return handleSumoSetSpawn(player, args);
            }
            if (action.equals("addcorner")) {
                return handleSumoAddCorner(player, args);
            }
            if (action.equals("setdqlevel")) {
                return handleSumoSetDqLevel(player, args);
            }
            if (action.equals("setfloorlevel")) {
                return handleSumoSetFloorLevel(player, args);
            }
        }

        // Player commands
        if (action.equals("join")) {
            if (args.length < 3) {
                player.sendMessage("§cUsage: /mg sumo join <type1|type2>");
                return true;
            }

            String arenaType = args[2].toLowerCase();
            if (!arenaType.equals("type1") && !arenaType.equals("type2")) {
                player.sendMessage("§cInvalid arena type! Use: type1 (1v1) or type2 (4 FFA)");
                return true;
            }

            if (matchManager.isInMatch(player)) {
                player.sendMessage("§cYou are already in a match!");
                return true;
            }

            if (queueManager.isInQueue(player)) {
                player.sendMessage("§cYou are already in a queue!");
                return true;
            }

            if (queueManager.joinQueue(player, "sumo", arenaType)) {
                int queueSize = queueManager.getQueueSize("sumo", arenaType);
                int required = sumo.getRequiredPlayers(arenaType);
                int max = sumo.getMaxPlayers(arenaType);
                player.sendMessage("§aYou have joined " + arenaType + " queue!");
                player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + max + " §7(starts with " + required + " players)");
            } else {
                player.sendMessage("§cFailed to join the queue!");
            }
            return true;
        }

        if (action.equals("leave")) {
            if (queueManager.leaveQueue(player)) {
                player.sendMessage("§aYou have left the queue!");
            } else {
                player.sendMessage("§cYou are not in a queue!");
            }
            return true;
        }

        player.sendMessage("§cUnknown action: " + action);
        return true;
    }

    private List<String> handleSumoTabComplete(CommandSender sender, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 2) {
            completions.add("join");
            completions.add("leave");
            if (sender.hasPermission("minigames.admin") || sender.isOp()) {
                completions.add("create");
                completions.add("setworld");
                completions.add("setspawn");
                completions.add("addcorner");
                completions.add("setdqlevel");
                completions.add("setfloorlevel");
            }
        } else if (args.length == 3) {
            String action = args[1].toLowerCase();
            if (action.equals("join")) {
                completions.add("type1");
                completions.add("type2");
            } else if (action.equals("create")) {
                // No completions for arena name (user must type it)
            } else if (action.equals("setworld") || action.equals("setspawn") || action.equals("addcorner") || 
                       action.equals("setdqlevel") || action.equals("setfloorlevel")) {
                // Suggest arena names
                completions.addAll(getArenaNames("sumo"));
            }
        } else if (args.length == 4) {
            String action = args[1].toLowerCase();
            if (action.equals("create")) {
                completions.add("type1");
                completions.add("type2");
            } else if (action.equals("setspawn")) {
                // Suggest spawn indices based on arena
                String arenaName = args[2];
                if (arenaExists("sumo", arenaName)) {
                    String configFile = getArenaFilePath("sumo", arenaName);
                    FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
                    List<Map<?, ?>> spawnsList = config.getMapList("spawns");
                    int spawnCount = spawnsList.size();
                    int maxIndex = getMaxSpawnIndex(spawnCount, true);
                    if (maxIndex > 0) {
                        for (int i = 1; i <= maxIndex; i++) {
                            completions.add(String.valueOf(i));
                        }
                    }
                }
            } else if (action.equals("addcorner")) {
                completions.add("corner1");
                completions.add("corner2");
            }
        }

        String current = args[args.length - 1].toLowerCase();
        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(current))
                .collect(Collectors.toList());
    }

    private boolean handleSumoCreate(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage("§cUsage: /mg sumo create <ARENANAME> <ARENATYPE>");
            player.sendMessage("§7Arena types: type1 (1v1), type2 (4 FFA)");
            return true;
        }

        String arenaName = args[2];
        String arenaType = args[3].toLowerCase();

        // Validate arena type
        int spawnCount;
        switch (arenaType) {
            case "type1":
                spawnCount = 2;  // 1v1
                break;
            case "type2":
                spawnCount = 4;  // 4 FFA
                break;
            default:
                player.sendMessage("§cInvalid arena type! Use: type1 or type2");
                return true;
        }

        // Get the arena file path
        String arenasDir = "arenas/sumo";
        String configFile = arenasDir + "/" + arenaName + ".yml";
        
        // Check if arena already exists
        java.io.File arenaFile = new java.io.File(plugin.getDataFolder(), configFile);
        if (arenaFile.exists()) {
            player.sendMessage("§cAn arena with the name '" + arenaName + "' already exists!");
            return true;
        }

        // Create the arena configuration
        org.bukkit.configuration.file.FileConfiguration config = plugin.getConfigManager().getConfig(configFile);

        // Set world to empty string (blank)
        config.set("world", "");

        // Create spawns list with default values
        java.util.List<java.util.Map<String, Object>> spawnsList = new java.util.ArrayList<>();
        for (int i = 0; i < spawnCount; i++) {
            java.util.Map<String, Object> spawnMap = new java.util.HashMap<>();
            spawnMap.put("x", 0.0);
            spawnMap.put("y", 0.0);
            spawnMap.put("z", 0.0);
            spawnMap.put("yaw", 0.0);
            spawnMap.put("pitch", 0.0);
            spawnsList.add(spawnMap);
        }
        config.set("spawns", spawnsList);

        // Create platform section with default values
        org.bukkit.configuration.ConfigurationSection platformSection = config.createSection("platform");
        org.bukkit.configuration.ConfigurationSection corner1Section = platformSection.createSection("corner1");
        corner1Section.set("x", 0);
        corner1Section.set("z", 0);
        org.bukkit.configuration.ConfigurationSection corner2Section = platformSection.createSection("corner2");
        corner2Section.set("x", 0);
        corner2Section.set("z", 0);
        platformSection.set("floor_y", 0);
        platformSection.set("dq_y", 0);

        // Save the config
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aCreated arena configuration: §e" + arenaName);
        player.sendMessage("§7Type: §e" + arenaType + " §7(" + spawnCount + " spawns)");
        player.sendMessage("§7Edit the config file to set world name, spawn locations, and platform:");
        player.sendMessage("§7Location: §eplugins/" + plugin.getName() + "/" + configFile);
        player.sendMessage("§7After editing, use §e/mg reload §7to load the arena.");

        return true;
    }

    private boolean handleSumoSetWorld(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /mg sumo setworld <arenaName>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("sumo", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String configFile = getArenaFilePath("sumo", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        String worldName = player.getWorld().getName();
        config.set("world", worldName);
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet world for arena §e" + arenaName + " §ato §e" + worldName);
        return true;
    }

    private boolean handleSumoSetSpawn(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage("§cUsage: /mg sumo setspawn <arenaName> <spawnIndex>");
            player.sendMessage("§7Spawn index: 1-2 for type1, 1-4 for type2");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("sumo", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        int spawnIndex;
        try {
            spawnIndex = Integer.parseInt(args[3]);
        } catch (NumberFormatException e) {
            player.sendMessage("§cInvalid spawn index! Must be a number.");
            return true;
        }

        String configFile = getArenaFilePath("sumo", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        // Get current spawns list
        List<Map<?, ?>> spawnsList = config.getMapList("spawns");
        int spawnCount = spawnsList.size();
        
        // Validate spawn index
        int maxIndex = getMaxSpawnIndex(spawnCount, true);
        if (maxIndex == -1) {
            player.sendMessage("§cInvalid arena configuration! Arena has " + spawnCount + " spawns (expected 2 or 4).");
            return true;
        }
        
        if (spawnIndex < 1 || spawnIndex > maxIndex) {
            player.sendMessage("§cInvalid spawn index! For this arena type, valid range is 1-" + maxIndex);
            return true;
        }

        // Convert 1-based to 0-based
        int listIndex = spawnIndex - 1;
        
        // Ensure spawns list is large enough
        while (spawnsList.size() <= listIndex) {
            Map<String, Object> spawnMap = new java.util.HashMap<>();
            spawnMap.put("x", 0.0);
            spawnMap.put("y", 0.0);
            spawnMap.put("z", 0.0);
            spawnMap.put("yaw", 0.0);
            spawnMap.put("pitch", 0.0);
            spawnsList.add(spawnMap);
        }

        // Get player location and center on block
        Location centeredLoc = centerOnBlock(player.getLocation());
        
        // Update spawn at index
        Map<String, Object> spawnMap = new java.util.HashMap<>();
        spawnMap.put("x", centeredLoc.getX());
        spawnMap.put("y", centeredLoc.getY());
        spawnMap.put("z", centeredLoc.getZ());
        spawnMap.put("yaw", centeredLoc.getYaw());
        spawnMap.put("pitch", centeredLoc.getPitch());
        spawnsList.set(listIndex, spawnMap);
        
        config.set("spawns", spawnsList);
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet spawn §e" + spawnIndex + " §afor arena §e" + arenaName);
        return true;
    }

    private boolean handleSumoAddCorner(Player player, String[] args) {
        if (args.length < 4) {
            player.sendMessage("§cUsage: /mg sumo addcorner <arenaName> <corner1|corner2>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("sumo", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String corner = args[3].toLowerCase();
        if (!corner.equals("corner1") && !corner.equals("corner2")) {
            player.sendMessage("§cInvalid corner! Use: corner1 or corner2");
            return true;
        }

        String configFile = getArenaFilePath("sumo", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        // Ensure platform section exists
        if (!config.contains("platform")) {
            config.createSection("platform");
        }
        org.bukkit.configuration.ConfigurationSection platformSection = config.getConfigurationSection("platform");
        
        // Ensure corner section exists
        if (!platformSection.contains(corner)) {
            platformSection.createSection(corner);
        }
        org.bukkit.configuration.ConfigurationSection cornerSection = platformSection.getConfigurationSection(corner);
        
        // Get whole block coordinates
        int[] blockCoords = getBlockCoordinates(player.getLocation());
        cornerSection.set("x", blockCoords[0]);
        cornerSection.set("z", blockCoords[2]);
        
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet §e" + corner + " §afor arena §e" + arenaName + " §ato (§e" + blockCoords[0] + ", " + blockCoords[2] + "§a)");
        return true;
    }

    private boolean handleSumoSetDqLevel(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /mg sumo setdqlevel <arenaName>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("sumo", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String configFile = getArenaFilePath("sumo", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        // Ensure platform section exists
        if (!config.contains("platform")) {
            config.createSection("platform");
        }
        org.bukkit.configuration.ConfigurationSection platformSection = config.getConfigurationSection("platform");
        
        int dqY = (int) Math.floor(player.getLocation().getY()) - 1;
        platformSection.set("dq_y", dqY);
        
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet DQ level for arena §e" + arenaName + " §ato §e" + dqY);
        return true;
    }

    private boolean handleSumoSetFloorLevel(Player player, String[] args) {
        if (args.length < 3) {
            player.sendMessage("§cUsage: /mg sumo setfloorlevel <arenaName>");
            return true;
        }

        String arenaName = args[2];
        if (!arenaExists("sumo", arenaName)) {
            player.sendMessage("§cArena '" + arenaName + "' does not exist!");
            return true;
        }

        String configFile = getArenaFilePath("sumo", arenaName);
        FileConfiguration config = plugin.getConfigManager().getConfig(configFile);
        
        // Ensure platform section exists
        if (!config.contains("platform")) {
            config.createSection("platform");
        }
        org.bukkit.configuration.ConfigurationSection platformSection = config.getConfigurationSection("platform");
        
        int floorY = (int) Math.floor(player.getLocation().getY()) - 1;
        platformSection.set("floor_y", floorY);
        
        plugin.getConfigManager().saveConfig(config, configFile);

        player.sendMessage("§aSet floor level for arena §e" + arenaName + " §ato §e" + floorY);
        return true;
    }

    // ========== Helper Methods ==========

    /**
     * Rounds an angle to the nearest 45-degree increment
     * @param angle The angle in degrees
     * @param isYaw True if this is a yaw angle (-180 to 180), false if pitch (-90 to 90)
     * @return The rounded angle
     */
    private float roundAngleTo45(float angle, boolean isYaw) {
        // Normalize angle to valid range
        if (isYaw) {
            // Normalize yaw to -180 to 180
            while (angle > 180) angle -= 360;
            while (angle < -180) angle += 360;
        } else {
            // Normalize pitch to -90 to 90
            if (angle > 90) angle = 90;
            if (angle < -90) angle = -90;
        }
        
        // Round to nearest 45 degrees
        return Math.round(angle / 45.0f) * 45.0f;
    }

    /**
     * Centers X and Z coordinates on the block (adds 0.5), keeps Y as-is
     * @param loc The location to center
     * @return A new Location with centered X/Z coordinates
     */
    private Location centerOnBlock(Location loc) {
        return new Location(
            loc.getWorld(),
            Math.floor(loc.getX()) + 0.5,
            loc.getY(),
            Math.floor(loc.getZ()) + 0.5,
            roundAngleTo45(loc.getYaw(), true),
            roundAngleTo45(loc.getPitch(), false)
        );
    }

    /**
     * Gets whole block coordinates (floors X, Y, Z)
     * @param loc The location
     * @return Array with [floorX, floorY, floorZ]
     */
    private int[] getBlockCoordinates(Location loc) {
        return new int[]{
            (int) Math.floor(loc.getX()),
            (int) Math.floor(loc.getY()),
            (int) Math.floor(loc.getZ())
        };
    }

    /**
     * Gets the arena file path for a given minigame and arena name
     * @param minigameType "sumo" or "pillars"
     * @param arenaName The arena name
     * @return The config file path, or null if invalid
     */
    private String getArenaFilePath(String minigameType, String arenaName) {
        if (!minigameType.equals("sumo") && !minigameType.equals("pillars")) {
            return null;
        }
        return "arenas/" + minigameType + "/" + arenaName + ".yml";
    }

    /**
     * Checks if an arena file exists
     * @param minigameType "sumo" or "pillars"
     * @param arenaName The arena name
     * @return True if the arena file exists
     */
    private boolean arenaExists(String minigameType, String arenaName) {
        String configFile = getArenaFilePath(minigameType, arenaName);
        if (configFile == null) {
            return false;
        }
        File arenaFile = new File(plugin.getDataFolder(), configFile);
        return arenaFile.exists();
    }

    /**
     * Gets the maximum spawn index for a given spawn count
     * @param spawnCount The number of spawns
     * @param isSumo True if Sumo, false if Pillars
     * @return The maximum valid spawn index (1-based), or -1 if invalid
     */
    private int getMaxSpawnIndex(int spawnCount, boolean isSumo) {
        if (isSumo) {
            // Sumo: 2 spawns = type1 (1-2), 4 spawns = type2 (1-4)
            if (spawnCount == 2) return 2;
            if (spawnCount == 4) return 4;
        } else {
            // Pillars: 2 spawns = type1 (1-2), 4 spawns = type2 (1-4), 8 spawns = type3 (1-8), 16 spawns = type4 (1-16)
            if (spawnCount == 2) return 2;
            if (spawnCount == 4) return 4;
            if (spawnCount == 8) return 8;
            if (spawnCount == 16) return 16;
        }
        return -1;
    }

    /**
     * Gets list of arena names for a given minigame type
     * @param minigameType "sumo" or "pillars"
     * @return List of arena names (without .yml extension)
     */
    private List<String> getArenaNames(String minigameType) {
        List<String> arenaNames = new ArrayList<>();
        String arenasDir = "arenas/" + minigameType;
        File dir = new File(plugin.getDataFolder(), arenasDir);
        
        if (dir.exists() && dir.isDirectory()) {
            File[] files = dir.listFiles((d, name) -> name.endsWith(".yml"));
            if (files != null) {
                for (File file : files) {
                    String name = file.getName();
                    arenaNames.add(name.substring(0, name.length() - 4)); // Remove .yml
                }
            }
        }
        
        return arenaNames;
    }
}
