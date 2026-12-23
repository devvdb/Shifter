package org.spud114.shifter;

import org.bukkit.entity.Player;
import java.util.Locale;

record SetupCommand(Shifter plugin) {
    boolean execute(Player player, String[] args) {
        String action = args[1].toLowerCase(Locale.ROOT);
        if (plugin.getStoryArcManager().isPostArcOne() && switch (action) {
            case "setspawn", "setmatrix", "setcompass", "setshrine", "setcodewall", "setbossdropwall" -> true;
            default -> false;
        }) {
            player.sendMessage("§cThis setup action requires Arc 1.");
            return true;
        }
        switch (action) {
            case "setspawn" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift setup setspawn <1|2>");
                    return true;
                }
                int spawnNumber;
                try {
                    spawnNumber = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cStory Spawn must be 1 or 2.");
                    return true;
                }
                if (spawnNumber < 1 || spawnNumber > 2) {
                    player.sendMessage("§cStory Spawn must be 1 or 2.");
                    return true;
                }
                plugin.getStoryIntroManager().giveSpawnSetter(player, spawnNumber);
                player.sendMessage("§aStory Spawn " + spawnNumber + " Setter given.");
                player.sendMessage("§eRight-click the block where players should spawn.");
                return true;
            }
            case "setcodewall" -> {
                plugin.getCrawlerPuzzleManager().giveCodeWallSetter(player);
                return true;
            }
            case "setbossdropwall" -> {
                plugin.getCrawlerPuzzleManager().giveDropWallSetter(player);
                return true;
            }
            case "setlavapit" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift setup setlavapit <1|2|3>");
                    return true;
                }
                int pit;
                try {
                    pit = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cLava pit must be 1, 2, or 3.");
                    return true;
                }
                if (pit < 1 || pit > 3) {
                    player.sendMessage("§cLava pit must be 1, 2, or 3.");
                    return true;
                }
                plugin.getLavaCrawlerBossManager().givePitSetter(player, pit);
                return true;
            }
            case "setnethergatewall" -> {
                plugin.getNetherBossGatewayManager().giveGateWallSetter(player);
                return true;
            }
            case "setnetherkeywall" -> {
                plugin.getNetherBossGatewayManager().giveKeyWallSetter(player);
                return true;
            }
            case "setnetherbossdest" -> {
                plugin.getNetherBossGatewayManager().giveDestinationSetter(player);
                return true;
            }
            case "setnetherbossdropwall" -> {
                plugin.getNetherBossGatewayManager().giveBossDropWallSetter(player);
                return true;
            }
            case "setnetherbossarena" -> {
                plugin.getNetherBossGatewayManager().giveBossArenaSetter(player);
                return true;
            }
            case "setcrawlerlair" -> {
                plugin.getCrawlerManager().giveLairSetter(player);
                player.sendMessage("§aCrawler Lair Entrance Setter given.");
                return true;
            }
            case "setcrawlerwall" -> {
                plugin.getCrawlerManager().giveElevatorWallSetter(player);
                player.sendMessage("§aCrawler Elevator Wall Setter given. Right-click corner 1, then corner 2.");
                return true;
            }
            case "setcrawlerspawner" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift setup setcrawlerspawner <1|2|3|4>");
                    return true;
                }
                int index;
                try {
                    index = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cSpawner must be 1, 2, 3, or 4.");
                    return true;
                }
                if (index < 1 || index > 4) {
                    player.sendMessage("§cSpawner must be 1, 2, 3, or 4.");
                    return true;
                }
                plugin.getCrawlerManager().giveSpawnerSetter(player, index);
                player.sendMessage("§aCrawler Spawner " + index + " Setter given.");
                return true;
            }
            case "setcrawlerchamber" -> {
                plugin.getCrawlerManager().giveChamberSetter(player);
                player.sendMessage("§aCrawler Boss Chamber Setter given.");
                return true;
            }
            case "setshrine" -> {
                plugin.getStageFourManager().giveLiftSetter(player);
                player.sendMessage("§aShrine-4 Lift Destination Setter given.");
                player.sendMessage("§eRight-click the destination block.");
                return true;
            }
            case "setmatrix" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUsage: /shift setup setmatrix <1|2>");
                    return true;
                }
                int destinationNumber;
                try {
                    destinationNumber = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cMatrix destination must be 1 or 2.");
                    return true;
                }
                if (destinationNumber < 1 || destinationNumber > 2) {
                    player.sendMessage("§cMatrix destination must be 1 or 2.");
                    return true;
                }
                plugin.getMatrixManager().giveDestinationSetter(player, destinationNumber);
                player.sendMessage("§aMatrix Destination Setter " + destinationNumber + " given.");
                player.sendMessage("§bRight-click the block that should be the center of Matrix destination " + destinationNumber + ".");
                return true;
            }
            case "setcompass" -> {
                if (args.length < 3) {
                    player.sendMessage("§cUse /shift help setup");
                    return true;
                }
                int stage;
                try {
                    stage = Integer.parseInt(args[2]);
                } catch (NumberFormatException exception) {
                    player.sendMessage("§cStage must be 1-4.");
                    return true;
                }
                if (stage < 1 || stage > 4) {
                    player.sendMessage("§cOnly stages 1-4 have fixed targets. " + "Stage 5 tracks the Crawler lair and Stage 6 tracks the Story Master.");
                    return true;
                }
                plugin.getCompassManager().setFixedTarget(stage, player.getLocation());
                player.sendMessage("§aStory Compass " + stage + " target set to your current location.");
                return true;
            }
        }
        return false;
    }
}
