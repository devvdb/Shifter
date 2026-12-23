package org.spud114.shifter;

import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.spud114.shifter.story.ShifterStoryManager;
import java.util.List;
import java.util.UUID;
import java.util.Locale;

record StoryCommand(Shifter plugin, ShifterStoryManager storyManager) {
    boolean execute(CommandSender sender, String[] args) {
        if (args.length > 1 && sender instanceof Player player) {
            String debugAction = args[1].toLowerCase(Locale.ROOT);
            if (debugAction.startsWith("reset") && !plugin.getStoryArcManager().isArcOne()) {
                player.sendMessage("§cStory resets are only available in Arc 1.");
                return true;
            }
            if (debugAction.equals("resetmatrix")) {
                plugin.getMatrixManager().resetMatrixStoryState();
                player.sendMessage("§6DEBUG: §fMatrix story state reset.");
                return true;
            }
            if (debugAction.equals("resetroles")) {
                resetRoles();
                player.sendMessage("§6DEBUG: §fAll special roles cleared.");
                return true;
            }
            if (debugAction.equals("resetstory")) {
                resetRoles();
                plugin.getMatrixManager().resetMatrixStoryState();
                plugin.getCompassManager().resetProgression();
                plugin.getDrifterManager().removeAllDebugDrifters();
                plugin.getStageFourManager().resetRuntime();
                plugin.getRewardManager().resetStoryRewards();
                plugin.getCrawlerManager().resetStoryState();
                plugin.getCrawlerPuzzleManager().resetStoryState();
                plugin.getLavaCrawlerBossManager().resetStoryState();
                plugin.getNetherBossGatewayManager().resetStoryState();
                plugin.getNetherTitanBossManager().resetStoryState();
                plugin.getRallyManager().resetStoryState();
                plugin.getStoryIntroManager().resetAllIntrosHeld();
                player.sendMessage("§6§lDEBUG STORY RESET");
                player.sendMessage("§7Configured shrine, compass, Matrix, and Shrine-4 lift locations were preserved.");
                player.sendMessage("§7Everyone is now held on the black intro screen. Run §f/shift debug intro §7when you want all captions to begin together.");
                return true;
            }
        }
        int index = args.length > 1 && args[1].equalsIgnoreCase("arc") ? 2 : 1;
        if (args.length == index) {
            int current = plugin.getStoryArcManager().getCurrentArc();
            sender.sendMessage("§5§lCurrent story arc: §f" + current);
            sender.sendMessage(current == 1 ? "§7Arc 1: original Herobrine story behavior." : current == 2 ? "§7Arc 2: Ten Beasts preparation / transition." : "§7Arc 3: final-plan arc; Beast Binding powers may activate.");
            return true;
        }
        int requested;
        try {
            requested = Integer.parseInt(args[index]);
        } catch (NumberFormatException exception) {
            sender.sendMessage("§cUsage: /shift story <1|2|3>");
            return true;
        }
        if (!plugin.getStoryArcManager().setCurrentArc(requested)) {
            sender.sendMessage("§cStory arc must be 1, 2, or 3.");
            return true;
        }
        sender.sendMessage("§aStory arc set to §f" + requested + "§a.");
        return true;
    }

    private void resetRoles() {
        List<UUID> rolePlayers = new java.util.ArrayList<>(storyManager.getRoles().keySet());
        for (UUID playerId : rolePlayers) {
            storyManager.removeRole(playerId);
        }
    }
}
