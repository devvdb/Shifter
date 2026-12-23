package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.spud114.shifter.story.ShifterStoryManager;
import java.util.List;
import java.util.UUID;
import java.util.Locale;

record RoleCommand(Shifter plugin, ShifterStoryManager storyManager) {
    boolean execute(CommandSender sender, String[] args) {
        String action = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("list")) {
            sender.sendMessage(ChatColor.GOLD.toString() + ChatColor.BOLD + "Shifter Story Roles");
            sender.sendMessage(ChatColor.RED + storyManager.getStoryMasterName() + ChatColor.GRAY + " -> " + ChatColor.WHITE + "STORY_MASTER");
            UUID bearerId = storyManager.getMatrixBearerId();
            if (bearerId != null) {
                sender.sendMessage(ChatColor.LIGHT_PURPLE + storyManager.getPlayerName(bearerId) + ChatColor.GRAY + " -> " + ChatColor.WHITE + "MATRIX_BEARER");
            }
            UUID sniperId = storyManager.getSniperId();
            if (sniperId != null) {
                sender.sendMessage(ChatColor.AQUA + storyManager.getPlayerName(sniperId) + ChatColor.GRAY + " -> " + ChatColor.WHITE + "SNIPER");
            }
            UUID technicianId = storyManager.getTechnicianId();
            if (technicianId != null) {
                sender.sendMessage(ChatColor.AQUA + storyManager.getPlayerName(technicianId) + ChatColor.GRAY + " -> " + ChatColor.WHITE + "TECHNICIAN");
            }
            sender.sendMessage(ChatColor.YELLOW + "Online Survivors:");
            List<Player> survivors = storyManager.getOnlineSurvivors();
            if (survivors.isEmpty()) {
                sender.sendMessage(ChatColor.GRAY + "None online.");
            } else {
                for (Player survivor : survivors) {
                    sender.sendMessage(ChatColor.WHITE + " - " + survivor.getName());
                }
            }
            return true;
        }
        if (args.length < 3) {
            sender.sendMessage("§cUse /shift help role");
            return true;
        }
        OfflinePlayer target = findPlayer(args[2]);
        if (target == null || (!target.isOnline() && !target.hasPlayedBefore())) {
            sender.sendMessage(ChatColor.RED + "Player not found: " + args[2]);
            return true;
        }
        if (action.equals("matrix")) {
            if (target.getName() != null && target.getName().equalsIgnoreCase(storyManager.getStoryMasterName())) {
                sender.sendMessage(ChatColor.RED + "The Story Master cannot be the Matrix Bearer.");
                return true;
            }
            storyManager.setMatrixBearer(target.getUniqueId());
            Player online = target.getPlayer();
            if (online != null) {
                plugin.getMatrixManager().giveMatrix(online);
                online.sendMessage(ChatColor.DARK_PURPLE.toString() + ChatColor.BOLD + "You have been chosen as the Matrix Bearer.");
            }
            sender.sendMessage(ChatColor.LIGHT_PURPLE + target.getName() + " is now the Matrix Bearer.");
            return true;
        }
        if (action.equals("sniper")) {
            if (target.getName() != null && target.getName().equalsIgnoreCase(storyManager.getStoryMasterName())) {
                sender.sendMessage(ChatColor.RED + "The Story Master cannot be the Sniper.");
                return true;
            }
            storyManager.setSniper(target.getUniqueId());
            Player online = target.getPlayer();
            if (online != null) {
                plugin.getSniperWeaponManager().giveWeapon(online);
                online.sendMessage(ChatColor.AQUA.toString() + ChatColor.BOLD + "You have been chosen as the Sniper.");
            }
            sender.sendMessage(ChatColor.AQUA + target.getName() + " is now the Sniper.");
            return true;
        }
        if (action.equals("technician")) {
            if (target.getName() != null && target.getName().equalsIgnoreCase(storyManager.getStoryMasterName())) {
                sender.sendMessage(ChatColor.RED + "The Story Master cannot be the Technician.");
                return true;
            }
            storyManager.setTechnician(target.getUniqueId());
            Player online = target.getPlayer();
            if (online != null) {
                plugin.getDrifterManager().giveMagnet(online);
                online.sendMessage(ChatColor.AQUA.toString() + ChatColor.BOLD + "You have been chosen as the Technician.");
            }
            sender.sendMessage(ChatColor.AQUA + target.getName() + " is now the Technician.");
            return true;
        }
        if (action.equals("remove")) {
            storyManager.removeRole(target.getUniqueId());
            sender.sendMessage(ChatColor.GRAY + "Removed the special Shifter role from " + target.getName() + ". They are now a Survivor.");
            return true;
        }
        sender.sendMessage("§cUse /shift help role");
        return true;
    }

    private OfflinePlayer findPlayer(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return online;
        }
        return Bukkit.getOfflinePlayer(name);
    }
}
