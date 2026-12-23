package org.spud114.shifter;

import org.bukkit.entity.Player;
import org.spud114.shifter.story.DuneDimensionManager;
import java.util.Locale;

record SceneCommand(Shifter plugin) {
    boolean execute(Player player, String[] args) {
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "ecine" -> {
                CutsceneAdapter adapter = plugin.getCutsceneAdapter();
                String operation = args.length == 3 ? args[2].toLowerCase(Locale.ROOT) : "";
                switch (operation) {
                    case "status" -> player.sendMessage(adapter.status(player));
                    case "state" -> player.sendMessage(adapter.state(player));
                    case "play" -> adapter.play(player);
                    case "stop" -> adapter.stop(player);
                    default -> player.sendMessage("Usage: /shift scene ecine <status|play|state|stop>");
                }
                return true;
            }
            case "dunes" -> {
                DuneDimensionManager.toggle(plugin, player);
                return true;
            }
            case "intro" -> {
                if (plugin.getStoryIntroManager().releaseHeldIntro()) {
                    player.sendMessage("§6DEBUG: §fIntro released for everyone at the same time.");
                } else {
                    player.sendMessage("§eThe intro is not currently being held. Use §f/shift debug resetstory §efirst.");
                }
                return true;
            }
        }
        return false;
    }
}
