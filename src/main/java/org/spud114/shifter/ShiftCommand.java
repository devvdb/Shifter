package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.spud114.shifter.story.ShifterStoryManager;
import org.spud114.shifter.story.DuneDimensionManager;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.combat.WalkerCombat;

import java.util.List;
import java.util.UUID;

public class ShiftCommand
        implements CommandExecutor {

    private final Shifter plugin;

    private final ShiftManager shiftManager;

    private final ShifterStoryManager storyManager;

    public ShiftCommand(
            Shifter plugin,
            ShiftManager shiftManager,
            ShifterStoryManager storyManager
    ) {

        this.plugin =
                plugin;

        this.shiftManager =
                shiftManager;

        this.storyManager =
                storyManager;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {

        /*
         * ========================================
         * ROLE COMMANDS
         * ========================================
         */

        if (args.length > 0
                &&
                args[0].equalsIgnoreCase(
                        "role"
                )) {

            return handleRoleCommand(
                    sender,
                    args
            );
        }

        /*
         * ========================================
         * STORY ARC
         * ========================================
         *
         * /shift story
         * /shift story <1|2|3>
         */
        if (args.length > 0
                &&
                args[0].equalsIgnoreCase(
                        "story"
                )) {

            if (!sender.isOp()) {

                sender.sendMessage(
                        "§cStory arc commands are OP-only."
                );

                return true;
            }

            if (args.length == 1) {

                int current =
                        plugin.getStoryArcManager()
                                .getCurrentArc();

                sender.sendMessage(
                        "§5§lCurrent story arc: §f"
                                +
                                current
                );

                sender.sendMessage(
                        current == 1
                                ?
                                "§7Arc 1: original Herobrine story behavior."
                                :
                                current == 2
                                        ?
                                        "§7Arc 2: Ten Beasts preparation / transition."
                                        :
                                        "§7Arc 3: final-plan arc; Beast Binding powers may activate."
                );

                return true;
            }

            int requested;

            try {

                requested =
                        Integer.parseInt(
                                args[1]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cUsage: /shift story <1|2|3>"
                );

                return true;
            }

            if (!plugin.getStoryArcManager()
                    .setCurrentArc(
                            requested
                    )) {

                sender.sendMessage(
                        "§cStory arc must be 1, 2, or 3."
                );

                return true;
            }

            sender.sendMessage(
                    "§aStory arc set to §f"
                            +
                            requested
                            +
                            "§a."
            );

            return true;
        }

        /*
         * ========================================
         * ITEM COMMANDS
         * ========================================
         */

        if (args.length > 0
                &&
                args[0].equalsIgnoreCase(
                        "item"
                )) {

            return handleItemCommand(
                    sender,
                    args
            );
        }

        /*
         * Everything below this point requires
         * an actual player.
         */
        if (!(sender instanceof Player player)) {

            sender.sendMessage(
                    "Only players can use /shift."
            );

            return true;
        }

        /*
         * ========================================
         * DEBUG COMMANDS
         * ========================================
         */

        if (args.length > 0
                &&
                args[0].equalsIgnoreCase(
                        "debug"
                )) {

            return handleDebugCommand(
                    sender,
                    args
            );
        }

        /*
         * ========================================
         * ALREADY SHIFTED
         *
         * /shift again = unshift
         * ========================================
         */

        if (shiftManager.isShifted(
                player
        )) {

            shiftManager.unshift(
                    player
            );

            return true;
        }

        /*
         * ========================================
         * CANNOT SHIFT
         * ========================================
         *
         * Keep your existing ShiftManager responsible
         * for displaying whatever cooldown/error state
         * applies.
         */

        if (!shiftManager.canShift(
                player
        )) {

            shiftManager.shift(
                    player
            );

            return true;
        }

        /*
         * ========================================
         * NORMAL SHIFT
         * ========================================
         *
         * Lightning animation first,
         * then ShiftManager.shift(player).
         */

        activate(
                player
        );

        return true;
    }

    /*
     * ========================================
     * DEBUG
     * ========================================
     */

    private boolean handleDebugCommand(
            CommandSender sender,
            String[] args
    ) {

        if (!sender.isOp()) {

            sender.sendMessage(
                    "§cShifter debug commands are OP-only."
            );

            return true;
        }

        if (!(sender instanceof Player player)) {

            sender.sendMessage(
                    "§cRun this command in-game."
            );

            return true;
        }

        if (args.length < 2) {

            sendDebugUsage(
                    player
            );

            return true;
        }

        /*
         * ========================================
         * BLACK-DUNES STORY DIMENSION
         * ========================================
         */
        if (args[1].equalsIgnoreCase(
                "dunes"
        )) {

            DuneDimensionManager.toggle(
                    plugin,
                    player
            );

            return true;
        }

        /*
         * ========================================
         * HEROBRINE DEBUG
         * ========================================
         *
         * This MUST happen before checking whether the
         * player is still shifted.
         *
         * Herobrine exists after normal Shift has ended.
         */
        if (args[1].equalsIgnoreCase(
                "herobrinekill"
        )) {

            if (!plugin.getFinaleManager()
                    .debugKillHerobrine(
                            player
                    )) {

                player.sendMessage(
                        "§cNo active Herobrine found."
                );

                return true;
            }

            player.sendMessage(
                    "§6DEBUG: §fHerobrine death sequence triggered."
            );

            return true;
        }

        /*
         * ========================================
         * DRIFTER / STORY DEBUG
         * ========================================
         * These commands do NOT require the player to
         * currently be shifted.
         */

        String debugAction =
                args[1].toLowerCase();

        if (debugAction.equals(
                "drifterspawn"
        )) {

            UUID id =
                    plugin.getDrifterManager()
                            .spawnDebugDrifter(
                                    player.getLocation()
                            );

            player.sendMessage(
                    id == null
                            ? "§cCould not spawn Drifter."
                            : "§6DEBUG: §fStage-3 debug Drifter spawned."
            );

            return true;
        }

        if (debugAction.equals(
                "drifter4spawn"
        )) {

            UUID id =
                    plugin.getDrifterManager()
                            .spawnDebugStageFourDrifter(
                                    player.getLocation()
                            );

            player.sendMessage(
                    id == null
                            ? "§cCould not spawn Stage-4 Drifter."
                            : "§6DEBUG: §fStage-4 beam Drifter spawned."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterremove"
        )) {

            boolean removed =
                    plugin.getDrifterManager()
                            .removeNearestDebugDrifter(
                                    player.getLocation()
                            );

            player.sendMessage(
                    removed
                            ? "§6DEBUG: §fNearest debug Drifter removed."
                            : "§cNo debug Drifter found."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterremoveall"
        )) {

            int removed =
                    plugin.getDrifterManager()
                            .removeAllDebugDrifters();

            player.sendMessage(
                    "§6DEBUG: §fRemoved "
                            + removed
                            + " debug Drifter(s)."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterfight"
        )) {

            boolean started =
                    plugin.getDrifterManager()
                            .startNearestDebugFight(
                                    player.getLocation()
                            );

            if (!started) {
                plugin.getDrifterManager()
                        .beginStageThreeFight();
            }

            player.sendMessage(
                    "§6DEBUG: §fDrifter fight started."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterstun"
        )) {

            if (!plugin.getDrifterManager()
                    .debugStunNearest(
                            player.getLocation()
                    )) {

                player.sendMessage(
                        "§cNo Stage-3 Drifter found."
                );

                return true;
            }

            player.sendMessage(
                    "§6DEBUG: §fDrifter stunned."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterpin"
        )) {

            if (!plugin.getDrifterManager()
                    .debugPinNearest(
                            player
                    )) {

                player.sendMessage(
                        "§cNo Stage-3 Drifter found."
                );

                return true;
            }

            player.sendMessage(
                    "§6DEBUG: §fMagnet pull triggered."
            );

            return true;
        }

        if (debugAction.equals(
                "drifterkill"
        )) {

            if (!plugin.getDrifterManager()
                    .debugKillNearest(
                            player.getLocation()
                    )) {

                player.sendMessage(
                        "§cNo Drifter found."
                );

                return true;
            }

            player.sendMessage(
                    "§6DEBUG: §fDrifter death sequence triggered."
            );

            return true;
        }

        if (debugAction.equals(
                "resetmatrix"
        )) {

            plugin.getMatrixManager()
                    .resetMatrixStoryState();

            player.sendMessage(
                    "§6DEBUG: §fMatrix story state reset."
            );

            return true;
        }

        if (debugAction.equals(
                "resetroles"
        )) {

            resetRoles();

            player.sendMessage(
                    "§6DEBUG: §fAll special roles cleared."
            );

            return true;
        }

        if (debugAction.equals(
                "intro"
        )) {

            if (plugin.getStoryIntroManager()
                    .releaseHeldIntro()) {

                player.sendMessage(
                        "§6DEBUG: §fIntro released for everyone at the same time."
                );

            } else {

                player.sendMessage(
                        "§eThe intro is not currently being held. Use §f/shift debug resetstory §efirst."
                );
            }

            return true;
        }

        if (debugAction.equals(
                "resetstory"
        )) {

            resetRoles();

            plugin.getMatrixManager()
                    .resetMatrixStoryState();

            plugin.getCompassManager()
                    .resetProgression();

            plugin.getDrifterManager()
                    .removeAllDebugDrifters();

            /*
             * Reset only Stage-4 encounter RUNTIME.
             *
             * This removes an active Stage-4 Drifter if one
             * exists, but DOES NOT touch ShrineManager and
             * DOES NOT remove/reload/recreate any shrine.
             */
            plugin.getStageFourManager()
                    .resetRuntime();

            plugin.getRewardManager()
                    .resetStoryRewards();

            /*
             * Reset encounter state while preserving all
             * configured Crawler locations.
             */
            plugin.getCrawlerManager()
                    .resetStoryState();

            plugin.getCrawlerPuzzleManager()
                    .resetStoryState();

            plugin.getLavaCrawlerBossManager()
                    .resetStoryState();

            plugin.getNetherBossGatewayManager()
                    .resetStoryState();

            plugin.getNetherTitanBossManager()
                    .resetStoryState();

            plugin.getRallyManager()
                    .resetStoryState();

            /*
             * IMPORTANT:
             *
             * resetstory intentionally does NOT call:
             *
             *   shrineManager.removeShrine(...)
             *   shrineManager.shutdown()
             *   shrineManager.loadConfiguredShrines()
             *
             * Existing shrine models stay exactly where they
             * already are.
             */

            /*
             * Clear intro-seen state for every account.
             *
             * Current online Survivors immediately enter
             * the black intro sequence. Offline Survivors
             * receive it the next time they join.
             */
            /*
             * Put everyone into the black opening state, but
             * HOLD the captions until /shift debug intro.
             */
            plugin.getStoryIntroManager()
                    .resetAllIntrosHeld();

            player.sendMessage(
                    "§6§lDEBUG STORY RESET"
            );

            player.sendMessage(
                    "§7Configured shrine, compass, Matrix, and Shrine-4 lift locations were preserved."
            );

            player.sendMessage(
                    "§7Everyone is now held on the black intro screen. Run §f/shift debug intro §7when you want all captions to begin together."
            );

            return true;
        }

        /*
         * ========================================
         * CRAWLER DEBUG
         * ========================================
         *
         * These work without being shifted.
         */

        if (args[1].equalsIgnoreCase(
                "wavestart"
        )) {

            if (plugin.getCrawlerManager()
                    .debugWaveStart(
                            player
                    )) {

                player.sendMessage(
                        "§6DEBUG: §fCrawler wave started."
                );
            }

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "crawlerboss"
        )) {

            if (plugin.getCrawlerManager()
                    .debugStartBoss(
                            player
                    )) {

                player.sendMessage(
                        "§6DEBUG: §fGreat Crawler spawned."
                );
            }

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "crawlerclear"
        )) {

            plugin.getCrawlerManager()
                    .resetRuntime();

            player.sendMessage(
                    "§6DEBUG: §fCrawler runtime cleared."
            );

            return true;
        }

        /*
         * ========================================
         * NEW PUZZLE / TWO-BOSS DEBUG
         * ========================================
         */

        if (args[1].equalsIgnoreCase(
                "codepapers"
        )) {

            plugin.getCrawlerPuzzleManager()
                    .giveCodePapers(
                            player
                    );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "puzzlestart"
        )) {

            java.util.Set<java.util.UUID> participants =
                    new java.util.HashSet<>();

            for (Player participant :
                    plugin.getStoryManager()
                            .getOnlineParticipants()) {

                participants.add(
                        participant.getUniqueId()
                );
            }

            participants.add(
                    player.getUniqueId()
            );

            plugin.getCrawlerPuzzleManager()
                    .beginPuzzle(
                            participants
                    );

            player.sendMessage(
                    "§6DEBUG: §fCrawler code puzzle started."
            );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "lavaboss"
        )) {

            plugin.getLavaCrawlerBossManager()
                    .debugStartBoss(
                            player
                    );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "lavakill"
        )) {

            plugin.getLavaCrawlerBossManager()
                    .debugKillBoss(
                            player
                    );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "dividerboss"
        )) {

            plugin.getNetherTitanBossManager()
                    .debugStart(
                            player
                    );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "dividerkill"
        )) {

            plugin.getNetherTitanBossManager()
                    .debugKill(
                            player
                    );

            return true;
        }

        if (args[1].equalsIgnoreCase(
                "boss2complete"
        )) {

            plugin.getNetherTitanBossManager()
                    .debugComplete(
                            player
                    );

            return true;
        }

        if (!shiftManager.isShifted(
                player
        )) {

            player.sendMessage(
                    "§cYou must be shifted first."
            );

            return true;
        }

        Walker walker =
                shiftManager.getWalker(
                        player
                );

        if (walker == null) {

            player.sendMessage(
                    "§cNo active Walker found."
            );

            return true;
        }

        WalkerCombat combat =
                walker.getCombat();

        if (combat == null) {

            player.sendMessage(
                    "§cNo WalkerCombat found."
            );

            return true;
        }

        switch (args[1].toLowerCase()) {

            case "status" -> {

                for (String line :
                        combat.getDebugStatus()) {

                    player.sendMessage(
                            line
                    );
                }
            }

            case "leg" -> {

                if (args.length < 3) {

                    player.sendMessage(
                            "§cUsage: /shift debug leg <1|2|3>"
                    );

                    return true;
                }

                int leg;

                try {

                    leg =
                            Integer.parseInt(
                                    args[2]
                            );

                } catch (NumberFormatException exception) {

                    player.sendMessage(
                            "§cLeg must be 1, 2, or 3."
                    );

                    return true;
                }

                int destroyed =
                        combat.debugDestroyLeg(
                                leg
                        );

                player.sendMessage(
                        "§6DEBUG: §fDestroyed "
                                +
                                destroyed
                                +
                                " segments on Leg "
                                +
                                leg
                );
            }

            case "phase2" -> {

                int destroyed =
                        combat.debugEnterPhaseTwo();

                player.sendMessage(
                        "§6DEBUG: §fDestroyed "
                                +
                                destroyed
                                +
                                " remaining leg segments."
                );

                player.sendMessage(
                        "§6DEBUG: §fPhase = "
                                +
                                combat.getPhase()
                );
            }

            case "pound" -> {

                if (!combat.debugGroundPound()) {

                    player.sendMessage(
                            "§cGround pound requires Phase 2."
                    );

                    return true;
                }

                player.sendMessage(
                        "§6DEBUG: §fGround pound fired."
                );
            }

            case "core" -> {

                if (args.length < 3) {

                    player.sendMessage(
                            "§cUsage: /shift debug core <health>"
                    );

                    return true;
                }

                double health;

                try {

                    health =
                            Double.parseDouble(
                                    args[2]
                            );

                } catch (NumberFormatException exception) {

                    player.sendMessage(
                            "§cCore health must be a number."
                    );

                    return true;
                }

                double result =
                        combat.debugSetCoreHealth(
                                health
                        );

                if (result < 0.0) {

                    player.sendMessage(
                            "§cCore health can only be changed in Phase 2."
                    );

                    return true;
                }

                player.sendMessage(
                        "§6DEBUG: §fCore health = "
                                +
                                (int) result
                );
            }

            case "corekill" -> {

                if (!combat.debugKillCore()) {

                    player.sendMessage(
                            "§cCore can only be killed in Phase 2."
                    );

                    return true;
                }

                player.sendMessage(
                        "§6DEBUG: §fCore destroyed."
                );
            }

            case "defeat" -> {

                combat.debugDefeat();

                player.sendMessage(
                        "§6DEBUG: §fDefeat routine triggered."
                );
            }

            case "hitboxes" -> {

                boolean enabled =
                        combat.debugToggleHitboxes(
                                player
                        );

                player.sendMessage(
                        enabled
                                ?
                                "§aDEBUG: Hitbox visualization ON."
                                :
                                "§cDEBUG: Hitbox visualization OFF."
                );
            }

            default ->
                    sendDebugUsage(
                            player
                    );
        }

        return true;
    }

    private void sendDebugUsage(
            Player player
    ) {

        player.sendMessage(
                "§6§lShifter Debug"
        );

        player.sendMessage(
                "§e/shift debug status"
        );

        player.sendMessage(
                "§e/shift debug leg <1|2|3>"
        );

        player.sendMessage(
                "§e/shift debug phase2"
        );

        player.sendMessage(
                "§e/shift debug pound"
        );

        player.sendMessage(
                "§e/shift debug core <health>"
        );

        player.sendMessage(
                "§e/shift debug corekill"
        );

        player.sendMessage(
                "§e/shift debug defeat"
        );

        player.sendMessage(
                "§e/shift debug hitboxes"
        );

        player.sendMessage(
                "§e/shift debug drifterspawn"
        );

        player.sendMessage(
                "§e/shift debug drifterfight"
        );

        player.sendMessage(
                "§e/shift debug drifterstun"
        );

        player.sendMessage(
                "§e/shift debug drifterpin"
        );

        player.sendMessage(
                "§e/shift debug drifterkill"
        );

        player.sendMessage(
                "§e/shift debug drifter4spawn"
        );

        player.sendMessage(
                "§e/shift debug drifterremove"
        );

        player.sendMessage(
                "§e/shift debug drifterremoveall"
        );

        player.sendMessage(
                "§e/shift debug resetmatrix"
        );

        player.sendMessage(
                "§e/shift debug resetroles"
        );

        player.sendMessage(
                "§e/shift debug codepapers"
        );

        player.sendMessage(
                "§e/shift debug puzzlestart"
        );

        player.sendMessage(
                "§e/shift debug dunes"
        );

        player.sendMessage(
                "§e/shift debug lavaboss"
        );

        player.sendMessage(
                "§e/shift debug lavakill"
        );

        player.sendMessage(
                "§e/shift debug dividerboss"
        );

        player.sendMessage(
                "§e/shift debug dividerkill"
        );

        player.sendMessage(
                "§e/shift debug boss2complete"
        );

        player.sendMessage(
                "§e/shift debug intro"
        );

        player.sendMessage(
                "§e/shift debug resetstory"
        );

        player.sendMessage(
                "§e/shift debug herobrinekill"
        );
    }

    /*
     * ========================================
     * ITEM COMMANDS
     * ========================================
     */

    private boolean handleItemCommand(
            CommandSender sender,
            String[] args
    ) {

        if (!sender.isOp()) {

            sender.sendMessage(
                    "§cShifter item commands are OP-only."
            );

            return true;
        }

        if (args.length < 2) {

            sendItemUsage(
                    sender
            );

            return true;
        }

        String action =
                args[1].toLowerCase();

        /*
         * ========================================
         * SET STORY SPAWN 1 / 2
         * ========================================
         */

        if (action.equals(
                "setspawn"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cSet Story Spawn locations in-game."
                );

                return true;
            }

            if (args.length < 3) {

                sender.sendMessage(
                        "§cUsage: /shift item setspawn <1|2>"
                );

                return true;
            }

            int spawnNumber;

            try {

                spawnNumber =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cStory Spawn must be 1 or 2."
                );

                return true;
            }

            if (spawnNumber < 1
                    ||
                    spawnNumber > 2) {

                sender.sendMessage(
                        "§cStory Spawn must be 1 or 2."
                );

                return true;
            }

            plugin.getStoryIntroManager()
                    .giveSpawnSetter(
                            player,
                            spawnNumber
                    );

            player.sendMessage(
                    "§aStory Spawn "
                            +
                            spawnNumber
                            +
                            " Setter given."
            );

            player.sendMessage(
                    "§eRight-click the block where players should spawn."
            );

            return true;
        }

        /*
         * ========================================
         * CRAWLER PUZZLE / BOSS SETUP
         * ========================================
         */

        if (action.equals(
                "setcodewall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getCrawlerPuzzleManager()
                    .giveCodeWallSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setbossdropwall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getCrawlerPuzzleManager()
                    .giveDropWallSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setlavapit"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            if (args.length < 3) {

                sender.sendMessage(
                        "§cUsage: /shift item setlavapit <1|2|3>"
                );

                return true;
            }

            int pit;

            try {

                pit =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cLava pit must be 1, 2, or 3."
                );

                return true;
            }

            if (pit < 1
                    ||
                    pit > 3) {

                sender.sendMessage(
                        "§cLava pit must be 1, 2, or 3."
                );

                return true;
            }

            plugin.getLavaCrawlerBossManager()
                    .givePitSetter(
                            player,
                            pit
                    );

            return true;
        }

        if (action.equals(
                "setnethergatewall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getNetherBossGatewayManager()
                    .giveGateWallSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setnetherkeywall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getNetherBossGatewayManager()
                    .giveKeyWallSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setnetherbossdest"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getNetherBossGatewayManager()
                    .giveDestinationSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setnetherbossdropwall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getNetherBossGatewayManager()
                    .giveBossDropWallSetter(
                            player
                    );

            return true;
        }

        if (action.equals(
                "setnetherbossarena"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getNetherBossGatewayManager()
                    .giveBossArenaSetter(
                            player
                    );

            return true;
        }

        /*
         * ========================================
         * CRAWLER LAIR SETUP
         * ========================================
         */

        if (action.equals(
                "setcrawlerlair"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getCrawlerManager()
                    .giveLairSetter(
                            player
                    );

            player.sendMessage(
                    "§aCrawler Lair Entrance Setter given."
            );

            return true;
        }

        if (action.equals(
                "setcrawlerwall"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getCrawlerManager()
                    .giveElevatorWallSetter(
                            player
                    );

            player.sendMessage(
                    "§aCrawler Elevator Wall Setter given. Right-click corner 1, then corner 2."
            );

            return true;
        }

        if (action.equals(
                "setcrawlerspawner"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            if (args.length < 3) {

                sender.sendMessage(
                        "§cUsage: /shift item setcrawlerspawner <1|2|3|4>"
                );

                return true;
            }

            int index;

            try {

                index =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cSpawner must be 1, 2, 3, or 4."
                );

                return true;
            }

            if (index < 1
                    ||
                    index > 4) {

                sender.sendMessage(
                        "§cSpawner must be 1, 2, 3, or 4."
                );

                return true;
            }

            plugin.getCrawlerManager()
                    .giveSpawnerSetter(
                            player,
                            index
                    );

            player.sendMessage(
                    "§aCrawler Spawner "
                            +
                            index
                            +
                            " Setter given."
            );

            return true;
        }

        if (action.equals(
                "setcrawlerchamber"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cUse this command in-game."
                );

                return true;
            }

            plugin.getCrawlerManager()
                    .giveChamberSetter(
                            player
                    );

            player.sendMessage(
                    "§aCrawler Boss Chamber Setter given."
            );

            return true;
        }

        /*
         * ========================================
         * SET SHRINE-4 LIFT DESTINATION
         * ========================================
         */

        if (action.equals(
                "setshrine"
        )) {

            if (!(sender instanceof Player player)) {
                sender.sendMessage(
                        "§cSet the Shrine-4 destination in-game."
                );
                return true;
            }

            plugin.getStageFourManager()
                    .giveLiftSetter(
                            player
                    );

            player.sendMessage(
                    "§aShrine-4 Lift Destination Setter given."
            );

            player.sendMessage(
                    "§eRight-click the destination block."
            );

            return true;
        }

        /*
         * ========================================
         * DIRECT MAGNET ITEM
         * ========================================
         */

        if (action.equals(
                "magnet"
        )) {

            if (args.length < 3) {
                sender.sendMessage(
                        "§cUsage: /shift item magnet <player>"
                );
                return true;
            }

            Player online =
                    findOnlinePlayer(
                            args[2]
                    );

            if (online == null) {
                sender.sendMessage(
                        "§cThat player must be online."
                );
                return true;
            }

            plugin.getDrifterManager()
                    .giveMagnet(
                            online
                    );

            sender.sendMessage(
                    "§aThe Magnet given to "
                            + online.getName()
                            + "."
            );

            return true;
        }

        /*
         * ========================================
         * SET MATRIX DESTINATION
         * ========================================
         */

        if (action.equals(
                "setmatrix"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cSet Matrix destinations in-game."
                );

                return true;
            }

            if (args.length < 3) {

                sender.sendMessage(
                        "§cUsage: /shift item setmatrix <1|2>"
                );

                return true;
            }

            int destinationNumber;

            try {

                destinationNumber =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cMatrix destination must be 1 or 2."
                );

                return true;
            }

            if (destinationNumber < 1
                    ||
                    destinationNumber > 2) {

                sender.sendMessage(
                        "§cMatrix destination must be 1 or 2."
                );

                return true;
            }

            plugin.getMatrixManager()
                    .giveDestinationSetter(
                            player,
                            destinationNumber
                    );

            sender.sendMessage(
                    "§aMatrix Destination Setter "
                            +
                            destinationNumber
                            +
                            " given."
            );

            sender.sendMessage(
                    "§bRight-click the block that should be the center of Matrix destination "
                            +
                            destinationNumber
                            +
                            "."
            );

            return true;
        }

        /*
         * ========================================
         * SET COMPASS DESTINATION
         * ========================================
         */

        if (action.equals(
                "setcompass"
        )) {

            if (!(sender instanceof Player player)) {

                sender.sendMessage(
                        "§cSet compass targets in-game."
                );

                return true;
            }

            if (args.length < 3) {

                sendItemUsage(
                        sender
                );

                return true;
            }

            int stage;

            try {

                stage =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cStage must be 1-4."
                );

                return true;
            }

            if (stage < 1
                    ||
                    stage > 4) {

                sender.sendMessage(
                        "§cOnly stages 1-4 have fixed targets. "
                                +
                                "Stage 5 tracks the Story Master."
                );

                return true;
            }

            plugin.getCompassManager()
                    .setFixedTarget(
                            stage,
                            player.getLocation()
                    );

            sender.sendMessage(
                    "§aStory Compass "
                            +
                            stage
                            +
                            " target set to your current location."
            );

            return true;
        }

        /*
         * ========================================
         * MATRIX
         * ========================================
         */

        if (action.equals(
                "matrix"
        )) {

            if (args.length < 3) {

                sendItemUsage(
                        sender
                );

                return true;
            }

            Player online =
                    findOnlinePlayer(
                            args[2]
                    );

            if (online == null) {

                sender.sendMessage(
                        "§cThat player must be online."
                );

                return true;
            }

            plugin.getMatrixManager()
                    .giveMatrix(
                            online
                    );

            sender.sendMessage(
                    "§aTeleportation Matrix given to "
                            +
                            online.getName()
                            +
                            "."
            );

            return true;
        }

        /*
         * ========================================
         * SNIPER DISRUPTOR
         * ========================================
         */

        if (action.equals(
                "sniper"
        )) {

            if (args.length < 3) {

                sendItemUsage(
                        sender
                );

                return true;
            }

            Player online =
                    findOnlinePlayer(
                            args[2]
                    );

            if (online == null) {

                sender.sendMessage(
                        "§cThat player must be online."
                );

                return true;
            }

            plugin.getSniperWeaponManager()
                    .giveWeapon(
                            online
                    );

            sender.sendMessage(
                    "§aSniper Disruptor given to "
                            +
                            online.getName()
                            +
                            "."
            );

            return true;
        }

        /*
         * ========================================
         * OPTIONAL RELICS
         * ========================================
         *
         * Preferred:
         * /shift item relic <type> <player>
         *
         * "weapon" remains as a backward-compatible alias.
         */
        if (action.equals("relic")
                || action.equals("weapon")) {

            if (args.length < 4) {

                sender.sendMessage(
                        "§cUsage: /shift item relic <heartforge|gale|voidwing|gravetide|ashenstep|wardensbell|frostbound|echoshard> <player>"
                );

                return true;
            }

            Player online =
                    findOnlinePlayer(
                            args[3]
                    );

            if (online == null) {

                sender.sendMessage(
                        "§cThat player must be online."
                );

                return true;
            }

            plugin.getRelicWeaponManager()
                    .giveRelic(
                            online,
                            args[2]
                    );

            sender.sendMessage(
                    "§aRelic given to "
                            +
                            online.getName()
                            +
                            "."
            );

            return true;
        }

        /*
         * ========================================
         * STORY COMPASS
         * ========================================
         */

        if (action.equals(
                "compass"
        )) {

            if (args.length < 4) {

                sendItemUsage(
                        sender
                );

                return true;
            }

            int stage;

            try {

                stage =
                        Integer.parseInt(
                                args[2]
                        );

            } catch (NumberFormatException exception) {

                sender.sendMessage(
                        "§cCompass stage must be 1-6."
                );

                return true;
            }

            if (stage < 1
                    ||
                    stage > 6) {

                sender.sendMessage(
                        "§cCompass stage must be 1-6."
                );

                return true;
            }

            Player online =
                    findOnlinePlayer(
                            args[3]
                    );

            if (online == null) {

                sender.sendMessage(
                        "§cThat player must be online."
                );

                return true;
            }

            plugin.getCompassManager()
                    .giveCompass(
                            online,
                            stage
                    );

            sender.sendMessage(
                    "§aStory Compass "
                            +
                            stage
                            +
                            " given to "
                            +
                            online.getName()
                            +
                            "."
            );

            return true;
        }

        sendItemUsage(
                sender
        );

        return true;
    }

    private void sendItemUsage(
            CommandSender sender
    ) {

        sender.sendMessage(
                "§6Shifter item commands:"
        );

        sender.sendMessage(
                "§e/shift item matrix <player>"
        );

        sender.sendMessage(
                "§e/shift item sniper <player>"
        );

        sender.sendMessage(
                "§e/shift item relic <heartforge|gale|voidwing|gravetide|ashenstep|wardensbell|frostbound|echoshard> <player>"
        );

        sender.sendMessage(
                "§e/shift item compass <1-6> <player>"
        );

        sender.sendMessage(
                "§e/shift item setcompass <1-4>"
        );

        sender.sendMessage(
                "§e/shift item magnet <player>"
        );

        sender.sendMessage(
                "§e/shift item setspawn <1|2>"
        );

        sender.sendMessage(
                "§e/shift item setcodewall"
        );

        sender.sendMessage(
                "§e/shift item setbossdropwall"
        );

        sender.sendMessage(
                "§e/shift item setlavapit <1|2|3>"
        );

        sender.sendMessage(
                "§e/shift item setnethergatewall"
        );

        sender.sendMessage(
                "§e/shift item setnetherkeywall"
        );

        sender.sendMessage(
                "§e/shift item setnetherbossdest"
        );

        sender.sendMessage(
                "§e/shift item setnetherbossdropwall"
        );

        sender.sendMessage(
                "§e/shift item setnetherbossarena"
        );

        sender.sendMessage(
                "§e/shift item setcrawlerlair"
        );

        sender.sendMessage(
                "§e/shift item setcrawlerwall"
        );

        sender.sendMessage(
                "§e/shift item setcrawlerspawner <1|2|3|4>"
        );

        sender.sendMessage(
                "§e/shift item setcrawlerchamber"
        );

        sender.sendMessage(
                "§e/shift item setshrine"
        );

        sender.sendMessage(
                "§e/shift item setmatrix <1|2>"
        );
    }

    /*
     * ========================================
     * ROLE COMMANDS
     * ========================================
     */

    private boolean handleRoleCommand(
            CommandSender sender,
            String[] args
    ) {

        if (!sender.isOp()) {

            sender.sendMessage(
                    ChatColor.RED
                            +
                            "You cannot manage Shifter roles."
            );

            return true;
        }

        if (args.length < 2) {

            sendRoleUsage(
                    sender
            );

            return true;
        }

        String action =
                args[1].toLowerCase();

        /*
         * ========================================
         * LIST
         * ========================================
         */

        if (action.equals(
                "list"
        )) {

            sender.sendMessage(
                    ChatColor.GOLD.toString()
                            +
                            ChatColor.BOLD
                            +
                            "Shifter Story Roles"
            );

            sender.sendMessage(
                    ChatColor.RED
                            +
                            storyManager.getStoryMasterName()
                            +
                            ChatColor.GRAY
                            +
                            " -> "
                            +
                            ChatColor.WHITE
                            +
                            "STORY_MASTER"
            );

            UUID bearerId =
                    storyManager.getMatrixBearerId();

            if (bearerId != null) {

                sender.sendMessage(
                        ChatColor.LIGHT_PURPLE
                                +
                                storyManager.getPlayerName(
                                        bearerId
                                )
                                +
                                ChatColor.GRAY
                                +
                                " -> "
                                +
                                ChatColor.WHITE
                                +
                                "MATRIX_BEARER"
                );
            }

            UUID sniperId =
                    storyManager.getSniperId();

            if (sniperId != null) {

                sender.sendMessage(
                        ChatColor.AQUA
                                +
                                storyManager.getPlayerName(
                                        sniperId
                                )
                                +
                                ChatColor.GRAY
                                +
                                " -> "
                                +
                                ChatColor.WHITE
                                +
                                "SNIPER"
                );
            }

            UUID technicianId =
                    storyManager.getTechnicianId();

            if (technicianId != null) {

                sender.sendMessage(
                        ChatColor.AQUA
                                +
                                storyManager.getPlayerName(
                                        technicianId
                                )
                                +
                                ChatColor.GRAY
                                +
                                " -> "
                                +
                                ChatColor.WHITE
                                +
                                "TECHNICIAN"
                );
            }

            sender.sendMessage(
                    ChatColor.YELLOW
                            +
                            "Online Survivors:"
            );

            List<Player> survivors =
                    storyManager.getOnlineSurvivors();

            if (survivors.isEmpty()) {

                sender.sendMessage(
                        ChatColor.GRAY
                                +
                                "None online."
                );

            } else {

                for (Player survivor :
                        survivors) {

                    sender.sendMessage(
                            ChatColor.WHITE
                                    +
                                    " - "
                                    +
                                    survivor.getName()
                    );
                }
            }

            return true;
        }

        if (args.length < 3) {

            sendRoleUsage(
                    sender
            );

            return true;
        }

        OfflinePlayer target =
                findPlayer(
                        args[2]
                );

        if (target == null
                ||
                (
                        !target.isOnline()
                                &&
                                !target.hasPlayedBefore()
                )) {

            sender.sendMessage(
                    ChatColor.RED
                            +
                            "Player not found: "
                            +
                            args[2]
            );

            return true;
        }

        /*
         * ========================================
         * MATRIX BEARER
         * ========================================
         */

        if (action.equals(
                "matrix"
        )) {

            if (target.getName() != null
                    &&
                    target.getName()
                            .equalsIgnoreCase(
                                    storyManager.getStoryMasterName()
                            )) {

                sender.sendMessage(
                        ChatColor.RED
                                +
                                "The Story Master cannot be the Matrix Bearer."
                );

                return true;
            }

            storyManager.setMatrixBearer(
                    target.getUniqueId()
            );

            Player online =
                    target.getPlayer();

            if (online != null) {

                plugin.getMatrixManager()
                        .giveMatrix(
                                online
                        );

                online.sendMessage(
                        ChatColor.DARK_PURPLE.toString()
                                +
                                ChatColor.BOLD
                                +
                                "You have been chosen as the Matrix Bearer."
                );
            }

            sender.sendMessage(
                    ChatColor.LIGHT_PURPLE
                            +
                            target.getName()
                            +
                            " is now the Matrix Bearer."
            );

            return true;
        }

        /*
         * ========================================
         * SNIPER
         * ========================================
         */

        if (action.equals(
                "sniper"
        )) {

            if (target.getName() != null
                    &&
                    target.getName()
                            .equalsIgnoreCase(
                                    storyManager.getStoryMasterName()
                            )) {

                sender.sendMessage(
                        ChatColor.RED
                                +
                                "The Story Master cannot be the Sniper."
                );

                return true;
            }

            storyManager.setSniper(
                    target.getUniqueId()
            );

            Player online =
                    target.getPlayer();

            if (online != null) {

                plugin.getSniperWeaponManager()
                        .giveWeapon(
                                online
                        );

                online.sendMessage(
                        ChatColor.AQUA.toString()
                                +
                                ChatColor.BOLD
                                +
                                "You have been chosen as the Sniper."
                );
            }

            sender.sendMessage(
                    ChatColor.AQUA
                            +
                            target.getName()
                            +
                            " is now the Sniper."
            );

            return true;
        }

        /*
         * ========================================
         * TECHNICIAN
         * ========================================
         */

        if (action.equals(
                "technician"
        )) {

            if (target.getName() != null
                    &&
                    target.getName()
                            .equalsIgnoreCase(
                                    storyManager.getStoryMasterName()
                            )) {

                sender.sendMessage(
                        ChatColor.RED
                                +
                                "The Story Master cannot be the Technician."
                );

                return true;
            }

            storyManager.setTechnician(
                    target.getUniqueId()
            );

            Player online =
                    target.getPlayer();

            if (online != null) {

                plugin.getDrifterManager()
                        .giveMagnet(
                                online
                        );

                online.sendMessage(
                        ChatColor.AQUA.toString()
                                +
                                ChatColor.BOLD
                                +
                                "You have been chosen as the Technician."
                );
            }

            sender.sendMessage(
                    ChatColor.AQUA
                            +
                            target.getName()
                            +
                            " is now the Technician."
            );

            return true;
        }

        /*
         * ========================================
         * REMOVE
         * ========================================
         */

        if (action.equals(
                "remove"
        )) {

            storyManager.removeRole(
                    target.getUniqueId()
            );

            sender.sendMessage(
                    ChatColor.GRAY
                            +
                            "Removed the special Shifter role from "
                            +
                            target.getName()
                            +
                            ". They are now a Survivor."
            );

            return true;
        }

        sendRoleUsage(
                sender
        );

        return true;
    }

    private void resetRoles() {

        List<UUID> rolePlayers =
                new java.util.ArrayList<>(
                        storyManager.getRoles()
                                .keySet()
                );

        for (UUID playerId :
                rolePlayers) {

            storyManager.removeRole(
                    playerId
            );
        }
    }

    private OfflinePlayer findPlayer(
            String name
    ) {

        Player online =
                Bukkit.getPlayerExact(
                        name
                );

        if (online != null) {
            return online;
        }

        return Bukkit.getOfflinePlayer(
                name
        );
    }

    private Player findOnlinePlayer(
            String name
    ) {

        return Bukkit.getPlayerExact(
                name
        );
    }

    private void sendRoleUsage(
            CommandSender sender
    ) {

        sender.sendMessage(
                ChatColor.GOLD
                        +
                        "Shifter role commands:"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role matrix <player>"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role sniper <player>"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role technician <player>"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role remove <player>"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role list"
        );
    }

    /*
     * ========================================
     * SHIFT ACTIVATION
     * ========================================
     */

    private void activate(
            Player player
    ) {

        World world =
                player.getWorld();

        Location center =
                player.getLocation();

        /*
         * Inner lightning ring.
         */
        for (int i = 0;
             i < 20;
             i++) {

            double angle =
                    Math.toRadians(
                            i * 18.0
                    );

            double radius =
                    2.5;

            double x =
                    Math.cos(
                            angle
                    )
                            *
                            radius;

            double z =
                    Math.sin(
                            angle
                    )
                            *
                            radius;

            world.strikeLightningEffect(
                    center.clone()
                            .add(
                                    x,
                                    0,
                                    z
                            )
            );
        }

        /*
         * Outer lightning ring.
         */
        for (int i = 0;
             i < 10;
             i++) {

            double angle =
                    Math.toRadians(
                            i * 36.0
                    );

            double x =
                    Math.cos(
                            angle
                    )
                            *
                            20.0;

            double z =
                    Math.sin(
                            angle
                    )
                            *
                            20.0;

            world.strikeLightningEffect(
                    center.clone()
                            .add(
                                    x,
                                    0,
                                    z
                            )
            );
        }

        shiftManager.shift(
                player
        );
    }
}