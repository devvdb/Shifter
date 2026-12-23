package org.spud114.shifter;

import org.bukkit.entity.Player;

record TransformationCommand(ShiftManager shiftManager) {
    boolean execute(Player player, String[] args) {
        if (args.length != 1) {
            player.sendMessage("§cUsage: /shift " + args[0]);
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
