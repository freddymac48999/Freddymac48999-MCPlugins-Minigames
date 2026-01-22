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

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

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
            int queueSize = queueManager.getQueueSize(minigame.getName());
            player.sendMessage("§7- §e" + minigame.getDisplayName() + " §7(" + minigame.getCommandName() + ")");
            player.sendMessage("  §7Players in queue: §a" + queueSize);
            player.sendMessage("  §7Required players: §a" + minigame.getRequiredPlayers());
        }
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

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // First argument: list, reload, win, or minigame names
            completions.add("list");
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
            // More admin commands can be added here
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
                int required = com.gamingoasis.minigames.minigames.pillars.PillarsConfig.getRequiredPlayers(arenaName);
                player.sendMessage("§aYou have joined " + arenaName + " queue!");
                player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + required);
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
            }
        } else if (args.length == 3 && args[1].equalsIgnoreCase("join")) {
            completions.add("type1");
            completions.add("type2");
            completions.add("type3");
            completions.add("type4");
        } else if (args.length == 3 && args[1].equalsIgnoreCase("create")) {
            // No completions for arena name (user must type it)
        } else if (args.length == 4 && args[1].equalsIgnoreCase("create")) {
            completions.add("type1");
            completions.add("type2");
            completions.add("type3");
            completions.add("type4");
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

    private boolean handleSumoCommand(Player player, SumoMinigame sumo, String[] args) {
        if (args.length == 1) {
            // Show sumo-specific help
            player.sendMessage("§6=== Sumo Arena ===");
            player.sendMessage("§7/mg sumo join <type> - Join an arena queue");
            player.sendMessage("§7  Types: type1 (1v1), type2 (4 FFA)");
            player.sendMessage("§7/mg sumo leave - Leave queue");
            if (player.hasPermission("minigames.admin") || player.isOp()) {
                player.sendMessage("§7/mg sumo create <name> <type> - Create arena config");
            }
            return true;
        }

        String action = args[1].toLowerCase();

        // Admin commands
        if (player.hasPermission("minigames.admin") || player.isOp()) {
            if (action.equals("create")) {
                return handleSumoCreate(player, args);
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
                int required = com.gamingoasis.minigames.minigames.sumo.SumoConfig.getRequiredPlayers(arenaType);
                player.sendMessage("§aYou have joined " + arenaType + " queue!");
                player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + required);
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
            }
        } else if (args.length == 3 && args[1].equalsIgnoreCase("join")) {
            completions.add("type1");
            completions.add("type2");
        } else if (args.length == 3 && args[1].equalsIgnoreCase("create")) {
            // No completions for arena name (user must type it)
        } else if (args.length == 4 && args[1].equalsIgnoreCase("create")) {
            completions.add("type1");
            completions.add("type2");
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
}
