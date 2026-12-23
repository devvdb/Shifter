package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

record TransformationCommand(ShiftManager shiftManager) {
    boolean execute(CommandSender sender, String[] args) {
        if (args.length != 1) {
            sender.sendMessage("§cUsage: /shift " + args[0]);
        } else if (!(sender instanceof Player player)) {
            sender.sendMessage("§cOnly players can transform.");
        } else if (args[0].equalsIgnoreCase("shift")) {
            shiftManager.shift(player);
        } else if (shiftManager.isShifted(player)) {
            shiftManager.unshift(player);
        } else {
            player.sendMessage("§eYou are not shifted.");
        }
        return true;
    }
}
