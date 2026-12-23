package org.spud114.shifter;

import org.bukkit.entity.Player;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.combat.WalkerCombat;
import java.util.Locale;

record DebugCommand(ShiftManager shiftManager) {
    boolean execute(Player player, String[] args) {
        if (!shiftManager.isShifted(player)) {
            player.sendMessage("§cYou must be shifted first.");
            return true;
        }
        Walker walker = shiftManager.getWalker(player);
        if (walker == null) {
            player.sendMessage("§cNo active Walker found.");
            return true;
        }
        String action = args[1].toLowerCase(Locale.ROOT);
        if (walker.isUtilityMode() && !action.equals("status") && !action.equals("hitboxes")) {
            player.sendMessage("§cCombat controls are unavailable in Walker utility mode.");
            return true;
        }
        WalkerCombat combat = walker.getCombat();
        if (combat == null) {
            player.sendMessage("§cNo WalkerCombat found.");
            return true;
        }
        switch (action) {
            case "status" -> {
                for (String line : combat.getDebugStatus()) {
                    player.sendMessage(line);
                }
            }
            case "leg" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift debug leg <1|2|3>");
                    return true;
                }
                int leg;
                try {
                    leg = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cLeg must be 1, 2, or 3.");
                    return true;
                }
                int destroyed = combat.debugDestroyLeg(leg);
                player.sendMessage("§6DEBUG: §fDestroyed " + destroyed + " segments on Leg " + leg);
            }
            case "phase2" -> {
                int destroyed = combat.debugEnterPhaseTwo();
                player.sendMessage("§6DEBUG: §fDestroyed " + destroyed + " remaining leg segments.");
                player.sendMessage("§6DEBUG: §fPhase = " + combat.getPhase());
            }
            case "pound" -> {
                if (!combat.debugGroundPound()) {
                    player.sendMessage("§cGround pound requires Phase 2.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fGround pound fired.");
            }
            case "core" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift debug core <health>");
                    return true;
                }
                double health;
                try {
                    health = Double.parseDouble(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cCore health must be a number.");
                    return true;
                }
                double result = combat.debugSetCoreHealth(health);
                if (result < 0.0) {
                    player.sendMessage("§cCore health can only be changed in Phase 2.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fCore health = " + (int) result);
            }
            case "corekill" -> {
                if (!combat.debugKillCore()) {
                    player.sendMessage("§cCore can only be killed in Phase 2.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fCore destroyed.");
            }
            case "defeat" -> {
                combat.debugDefeat();
                player.sendMessage("§6DEBUG: §fDefeat routine triggered.");
            }
            case "hitboxes" -> {
                boolean enabled = combat.debugToggleHitboxes(player);
                player.sendMessage(enabled ? "§aDEBUG: Hitbox visualization ON." : "§cDEBUG: Hitbox visualization OFF.");
            }
            default -> player.sendMessage("§cUse /shift help debug");
        }
        return true;
    }
}
