package com.gamingoasis.minigames.framework.commands;

import com.gamingoasis.minigames.MinigamePlugin;
import com.gamingoasis.minigames.framework.match.MatchManager;
import com.gamingoasis.minigames.framework.queue.QueueManager;
import com.gamingoasis.minigames.framework.registry.MinigameRegistry;
import com.gamingoasis.minigames.framework.minigame.Minigame;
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

        // Special handling for pillars (arena-specific queues)
        if (subCommand.equals("pillars")) {
            handlePillarsCommand(player, args);
            return true;
        }

        // Get minigame by command name
        Minigame minigame = registry.getMinigameByCommand(subCommand);
        if (minigame == null) {
            player.sendMessage("§cUnknown minigame: " + subCommand);
            player.sendMessage("§7Use /mg list to see available minigames.");
            return true;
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

    private void handlePillarsCommand(Player player, String[] args) {
        if (args.length < 2) {
            player.sendMessage("§cUsage: /mg pillars <join|leave> [arena]");
            player.sendMessage("§7Example: /mg pillars join arena1");
            return;
        }

        String action = args[1].toLowerCase();

        if (action.equals("join")) {
            if (args.length < 3) {
                player.sendMessage("§cPlease specify an arena: /mg pillars join <arena>");
                player.sendMessage("§7Available arenas: arena1, arena2, arena3");
                return;
            }

            String arenaName = args[2].toLowerCase();
            handlePillarsJoin(player, arenaName);
        } else if (action.equals("leave")) {
            handlePillarsLeave(player);
        } else if (action.equals("reload")) {
            if (!player.hasPermission("minigames.reload") && !player.isOp()) {
                player.sendMessage("§cYou do not have permission to use this command!");
                return;
            }
            handlePillarsReload(player);
        } else {
            player.sendMessage("§cUnknown action: " + action);
            player.sendMessage("§7Available actions: join, leave, reload");
        }
    }

    private void handlePillarsJoin(Player player, String arenaName) {
        if (matchManager.isInMatch(player)) {
            player.sendMessage("§cYou are already in a match!");
            return;
        }

        if (queueManager.isInQueue(player)) {
            player.sendMessage("§cYou are already in a queue!");
            return;
        }

        // Check if arena exists
        com.gamingoasis.minigames.framework.arena.Arena arena = plugin.getArenaManager().getArena(arenaName);
        if (arena == null || !arena.getMinigameType().equals("pillars")) {
            player.sendMessage("§cArena '" + arenaName + "' not found!");
            return;
        }

        // Get required players for this arena
        Minigame minigame = registry.getMinigame("pillars");
        if (minigame instanceof com.gamingoasis.minigames.minigames.pillars.PillarsMinigame) {
            com.gamingoasis.minigames.minigames.pillars.PillarsMinigame pillarsMinigame = 
                    (com.gamingoasis.minigames.minigames.pillars.PillarsMinigame) minigame;
            int requiredPlayers = pillarsMinigame.getRequiredPlayersForArena(arenaName);
            
            String queueKey = "pillars:" + arenaName;
            
            if (queueManager.joinArenaQueue(player, queueKey)) {
                int queueSize = queueManager.getArenaQueueSize(queueKey);
                player.sendMessage("§aYou have joined the Pillars " + arenaName + " queue!");
                player.sendMessage("§7Players in queue: §a" + queueSize + "§7/§a" + requiredPlayers);
                
                // Check if we can start a match
                List<Player> players = queueManager.checkArenaQueue(queueKey, "pillars", requiredPlayers);
                if (players != null) {
                    // Get the specific arena and start match
                    com.gamingoasis.minigames.framework.arena.Arena matchArena = plugin.getArenaManager().getAvailableArena("pillars");
                    if (matchArena != null && matchArena.getName().equals(arenaName)) {
                        plugin.getArenaManager().assignArena(matchArena);
                        com.gamingoasis.minigames.framework.match.BaseMatch match = minigame.createMatch(matchArena, players);
                        matchManager.registerMatch(match);
                        match.start();
                    }
                }
            } else {
                player.sendMessage("§cFailed to join the queue!");
            }
        }
    }

    private void handlePillarsLeave(Player player) {
        String queueKey = queueManager.getPlayerQueue(player);
        if (queueKey != null && queueKey.startsWith("pillars:")) {
            if (queueManager.leaveQueue(player)) {
                String arenaName = queueKey.substring("pillars:".length());
                player.sendMessage("§aYou have left the Pillars " + arenaName + " queue!");
            } else {
                player.sendMessage("§cYou are not in a Pillars queue!");
            }
        } else {
            player.sendMessage("§cYou are not in a Pillars queue!");
        }
    }

    private void handlePillarsReload(Player player) {
        player.sendMessage("§7Reloading Pillars configuration...");
        try {
            // Reload item pool
            Minigame minigame = registry.getMinigame("pillars");
            if (minigame instanceof com.gamingoasis.minigames.minigames.pillars.PillarsMinigame) {
                ((com.gamingoasis.minigames.minigames.pillars.PillarsMinigame) minigame).reloadItemPool();
            }
            
            // Reload arenas
            plugin.reloadConfigs();
            player.sendMessage("§aPillars configuration reloaded successfully!");
        } catch (Exception e) {
            player.sendMessage("§cError reloading configuration: " + e.getMessage());
            plugin.getLogger().severe("Error reloading Pillars configuration: " + e.getMessage());
            e.printStackTrace();
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> completions = new ArrayList<>();

        if (args.length == 1) {
            // First argument: list, reload, or minigame names
            completions.add("list");
            if (sender.hasPermission("minigames.reload") || sender.isOp()) {
                completions.add("reload");
            }
            for (Minigame minigame : registry.getAllMinigames()) {
                completions.add(minigame.getCommandName());
            }
        } else if (args.length == 2) {
            // Second argument: actions if a minigame was selected
            if (args[0].equalsIgnoreCase("pillars")) {
                completions.add("join");
                completions.add("leave");
                if (sender.hasPermission("minigames.reload") || sender.isOp()) {
                    completions.add("reload");
                }
            } else {
                Minigame minigame = registry.getMinigameByCommand(args[0]);
                if (minigame != null) {
                    completions.add("join");
                    completions.add("leave");
                }
            }
        } else if (args.length == 3) {
            // Third argument: arena names for pillars join
            if (args[0].equalsIgnoreCase("pillars") && args[1].equalsIgnoreCase("join")) {
                // Get available pillars arenas
                for (com.gamingoasis.minigames.framework.arena.Arena arena : 
                        plugin.getArenaManager().getArenas("pillars")) {
                    completions.add(arena.getName());
                }
            }
        }

        String current = args[args.length - 1].toLowerCase();
        return completions.stream()
                .filter(s -> s.toLowerCase().startsWith(current))
                .collect(Collectors.toList());
    }
}
