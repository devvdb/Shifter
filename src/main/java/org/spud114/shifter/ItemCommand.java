package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import java.util.Locale;

record ItemCommand(Shifter plugin) {
    boolean execute(CommandSender sender, String[] args) {
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "magnet" -> {
                if (args.length < 3) {
                    sender.sendMessage("§cUsage: /shift item magnet <player>");
                    return true;
                }
                Player online = findOnlinePlayer(args[2]);
                if (online == null) {
                    sender.sendMessage("§cThat player must be online.");
                    return true;
                }
                plugin.getDrifterManager().giveMagnet(online);
                sender.sendMessage("§aThe Magnet given to " + online.getName() + ".");
                return true;
            }
            case "matrix" -> {
                if (args.length < 3) {
                    sender.sendMessage("§cUse /shift help item");
                    return true;
                }
                Player online = findOnlinePlayer(args[2]);
                if (online == null) {
                    sender.sendMessage("§cThat player must be online.");
                    return true;
                }
                plugin.getMatrixManager().giveMatrix(online);
                sender.sendMessage("§aTeleportation Matrix given to " + online.getName() + ".");
                return true;
            }
            case "sniper" -> {
                if (args.length < 3) {
                    sender.sendMessage("§cUse /shift help item");
                    return true;
                }
                Player online = findOnlinePlayer(args[2]);
                if (online == null) {
                    sender.sendMessage("§cThat player must be online.");
                    return true;
                }
                plugin.getSniperWeaponManager().giveWeapon(online);
                sender.sendMessage("§aSniper Disruptor given to " + online.getName() + ".");
                return true;
            }
            case "relic", "weapon" -> {
                if (args.length < 4) {
                    sender.sendMessage("§cUsage: /shift item relic <heartforge|gale|voidwing|gravetide|ashenstep|wardensbell|frostbound|echoshard> <player>");
                    return true;
                }
                Player online = findOnlinePlayer(args[3]);
                if (online == null) {
                    sender.sendMessage("§cThat player must be online.");
                    return true;
                }
                plugin.getRelicWeaponManager().giveRelic(online, args[2]);
                sender.sendMessage("§aRelic given to " + online.getName() + ".");
                return true;
            }
            case "compass" -> {
                if (args.length < 4) {
                    sender.sendMessage("§cUse /shift help item");
                    return true;
                }
                int stage;
                try {
                    stage = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    sender.sendMessage("§cCompass stage must be 1-6.");
                    return true;
                }
                if (stage < 1 || stage > 6) {
                    sender.sendMessage("§cCompass stage must be 1-6.");
                    return true;
                }
                Player online = findOnlinePlayer(args[3]);
                if (online == null) {
                    sender.sendMessage("§cThat player must be online.");
                    return true;
                }
                plugin.getCompassManager().giveCompass(online, stage);
                sender.sendMessage("§aStory Compass " + stage + " given to " + online.getName() + ".");
                return true;
            }
        }
        sender.sendMessage("§cUse /shift help item");
        return true;
    }

    private Player findOnlinePlayer(String name) {
        return Bukkit.getPlayerExact(name);
    }
}
