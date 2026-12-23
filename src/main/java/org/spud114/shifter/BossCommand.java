package org.spud114.shifter;

import org.bukkit.entity.Player;
import java.util.UUID;
import java.util.Locale;

record BossCommand(Shifter plugin) {
    boolean execute(Player player, String[] args) {
        String action = args[1].toLowerCase(Locale.ROOT);
        if (plugin.getStoryArcManager().isPostArcOne() && switch (action) {
            case "herobrinekill", "codepapers", "puzzlestart", "boss2complete" -> true;
            default -> false;
        }) {
            player.sendMessage("§cThis story action requires Arc 1.");
            return true;
        }
        switch (action) {
            case "herobrinekill" -> {
                if (!plugin.getFinaleManager().debugKillHerobrine(player)) {
                    player.sendMessage("§cNo active Herobrine found.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fHerobrine death sequence triggered.");
                return true;
            }
            case "drifterspawn" -> {
                UUID id = plugin.getDrifterManager().spawnDebugDrifter(player.getLocation());
                player.sendMessage(id == null ? "§cCould not spawn Drifter." : "§6DEBUG: §fStage-3 debug Drifter spawned.");
                return true;
            }
            case "drifter4spawn" -> {
                UUID id = plugin.getDrifterManager().spawnDebugStageFourDrifter(player.getLocation());
                player.sendMessage(id == null ? "§cCould not spawn Stage-4 Drifter." : "§6DEBUG: §fStage-4 beam Drifter spawned.");
                return true;
            }
            case "drifterremove" -> {
                boolean removed = plugin.getDrifterManager().removeNearestDebugDrifter(player.getLocation());
                player.sendMessage(removed ? "§6DEBUG: §fNearest debug Drifter removed." : "§cNo debug Drifter found.");
                return true;
            }
            case "drifterremoveall" -> {
                int removed = plugin.getDrifterManager().removeAllDebugDrifters();
                player.sendMessage("§6DEBUG: §fRemoved " + removed + " debug Drifter(s).");
                return true;
            }
            case "drifterfight" -> {
                boolean started = plugin.getDrifterManager().startNearestDebugFight(player.getLocation());
                if (!started && plugin.getStoryArcManager().isPostArcOne()) {
                    player.sendMessage("§cSpawn a debug Drifter first.");
                    return true;
                }
                if (!started) {
                    plugin.getDrifterManager().beginStageThreeFight();
                }
                player.sendMessage("§6DEBUG: §fDrifter fight started.");
                return true;
            }
            case "drifterstun" -> {
                if (!plugin.getDrifterManager().debugStunNearest(player.getLocation())) {
                    player.sendMessage("§cNo Stage-3 Drifter found.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fDrifter stunned.");
                return true;
            }
            case "drifterpin" -> {
                if (!plugin.getDrifterManager().debugPinNearest(player)) {
                    player.sendMessage("§cNo Stage-3 Drifter found.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fMagnet pull triggered.");
                return true;
            }
            case "drifterkill" -> {
                if (!plugin.getDrifterManager().debugKillNearest(player.getLocation())) {
                    player.sendMessage("§cNo Drifter found.");
                    return true;
                }
                player.sendMessage("§6DEBUG: §fDrifter death sequence triggered.");
                return true;
            }
            case "wavestart" -> {
                if (plugin.getCrawlerManager().debugWaveStart(player)) {
                    player.sendMessage("§6DEBUG: §fCrawler wave started.");
                }
                return true;
            }
            case "crawlerboss" -> {
                if (args.length == 3 && args[2].equalsIgnoreCase("great")
                        && plugin.getStoryArcManager().isPostArcOne()) {
                    plugin.getCrawlerManager().debugStartGreatCrawler(player);
                    return true;
                }
                if (plugin.getCrawlerManager().debugStartBoss(player)) {
                    player.sendMessage("§6DEBUG: §fLava Crawler spawned.");
                }
                return true;
            }
            case "crawlerclear" -> {
                plugin.getCrawlerManager().resetRuntime();
                player.sendMessage("§6DEBUG: §fCrawler runtime cleared.");
                return true;
            }
            case "codepapers" -> {
                plugin.getCrawlerPuzzleManager().giveCodePapers(player);
                return true;
            }
            case "puzzlestart" -> {
                java.util.Set<java.util.UUID> participants = new java.util.HashSet<>();
                for (Player participant : plugin.getStoryManager().getOnlineParticipants()) {
                    participants.add(participant.getUniqueId());
                }
                participants.add(player.getUniqueId());
                plugin.getCrawlerPuzzleManager().beginPuzzle(participants);
                player.sendMessage("§6DEBUG: §fCrawler code puzzle started.");
                return true;
            }
            case "lavaboss" -> {
                plugin.getLavaCrawlerBossManager().debugStartBoss(player);
                return true;
            }
            case "lavakill" -> {
                plugin.getLavaCrawlerBossManager().debugKillBoss(player);
                return true;
            }
            case "dividerboss" -> {
                plugin.getNetherTitanBossManager().debugStart(player);
                return true;
            }
            case "dividerkill" -> {
                plugin.getNetherTitanBossManager().debugKill(player);
                return true;
            }
            case "boss2complete" -> {
                plugin.getNetherTitanBossManager().debugComplete(player);
                return true;
            }
        }
        return false;
    }
}
