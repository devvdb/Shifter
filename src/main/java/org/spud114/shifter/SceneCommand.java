package org.spud114.shifter;

import org.bukkit.entity.Player;
import org.spud114.shifter.story.DuneDimensionManager;
import java.util.Locale;

record SceneCommand(Shifter plugin) {
    boolean execute(Player player, String[] args) {
        switch (args[1].toLowerCase(Locale.ROOT)) {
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
