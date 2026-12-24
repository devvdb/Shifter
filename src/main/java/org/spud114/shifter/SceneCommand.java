package org.spud114.shifter;

import org.bukkit.entity.Player;
import org.spud114.shifter.story.DuneDimensionManager;
import java.util.Locale;

record SceneCommand(Shifter plugin) {
    boolean execute(Player player, String[] args) {
        if (!args[1].equalsIgnoreCase("ecine") && !args[1].equalsIgnoreCase("dunes")
                && !args[1].equalsIgnoreCase("intro")
                && plugin.getCinematicCameraPrototype().director().command(player, args)) return true;
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "camera" -> {
                String operation = args.length >= 3 ? args[2].toLowerCase(Locale.ROOT) : "";
                switch (operation) {
                    case "play" -> {
                        if (args.length > 4) player.sendMessage("Usage: /shift scene camera play [scene-id]");
                        else plugin.getCinematicCameraPrototype().play(player, args.length == 4 ? args[3] : null);
                    }
                    case "preview" -> {
                        if (args.length > 4) player.sendMessage("Usage: /shift scene camera preview [scene-id]");
                        else plugin.getCinematicCameraPrototype().preview(player, args.length == 4 ? args[3] : null);
                    }
                    case "list" -> plugin.getCinematicCameraPrototype().listScenes(player);
                    case "hide" -> plugin.getCinematicCameraPrototype().hide(player);
                    case "stop" -> plugin.getCinematicCameraPrototype().stop(player);
                    case "state" -> player.sendMessage(plugin.getCinematicCameraPrototype().state());
                    default -> player.sendMessage("Usage: /shift scene camera <play [id]|stop|state|preview [id]|hide|list>");
                }
                return true;
            }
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
