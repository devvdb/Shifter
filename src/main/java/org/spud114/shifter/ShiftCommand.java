package org.spud114.shifter;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.spud114.shifter.story.ShifterRole;
import org.spud114.shifter.story.ShifterStoryManager;

import java.util.List;
import java.util.Map;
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

        if (!(sender instanceof Player player)) {

            sender.sendMessage(
                    "Only players can use /shift."
            );

            return true;
        }

        /*
         * /shift while already shifted also exits.
         */
        if (shiftManager.isShifted(player)) {

            shiftManager.unshift(player);

            return true;
        }

        /*
         * ShiftManager prints the appropriate cooldown message.
         */
        if (!shiftManager.canShift(player)) {

            shiftManager.shift(player);

            return true;
        }

        activate(player);

        return true;
    }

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

        /*
         * /shift role
         */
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
         *
         * LIST does NOT require a target player.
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
                            "mrSpud114_"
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

        /*
         * ========================================
         * MATRIX / REMOVE REQUIRE A PLAYER
         * ========================================
         */

        if (args.length < 3) {

            sendRoleUsage(
                    sender
            );

            return true;
        }

        String playerName =
                args[2];

        OfflinePlayer target =
                findPlayer(
                        playerName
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
                            playerName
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

            /*
             * Prevent Story Master from becoming
             * Matrix Bearer.
             */
            if (target.getName() != null
                    &&
                    target.getName()
                            .equalsIgnoreCase(
                                    "mrSpud114_"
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

            Player matrixPlayer =
                    target.getPlayer();

            if (matrixPlayer != null) {

                plugin.getMatrixManager()
                        .giveMatrix(
                                matrixPlayer
                        );
            }

            sender.sendMessage(
                    ChatColor.LIGHT_PURPLE
                            +
                            target.getName()
                            +
                            " is now the Matrix Bearer."
            );

            Player onlineTarget =
                    target.getPlayer();

            if (onlineTarget != null) {

                onlineTarget.sendMessage(
                        ChatColor.DARK_PURPLE.toString()
                                +
                                ChatColor.BOLD
                                +
                                "You have been chosen as the Matrix Bearer."
                );
            }

            return true;
        }

        /*
         * ========================================
         * REMOVE SPECIAL ROLE
         * ========================================
         *
         * Once removed, the player automatically
         * becomes an ordinary Survivor.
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
                        "/shift role remove <player>"
        );

        sender.sendMessage(
                ChatColor.YELLOW
                        +
                        "/shift role list"
        );
    }

    private void activate(Player player) {

        World world =
                player.getWorld();

        Location center =
                player.getLocation();

        /*
         * Inner visual lightning ring.
         */
        for (int i = 0; i < 20; i++) {

            double angle =
                    Math.toRadians(
                            i * 18.0
                    );

            double radius =
                    2.5;

            double x =
                    Math.cos(angle)
                            * radius;

            double z =
                    Math.sin(angle)
                            * radius;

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
         * Outer visual lightning ring.
         */
        for (int i = 0; i < 10; i++) {

            double angle =
                    Math.toRadians(
                            i * 36.0
                    );

            double x =
                    Math.cos(angle)
                            * 20.0;

            double z =
                    Math.sin(angle)
                            * 20.0;

            world.strikeLightningEffect(
                    center.clone()
                            .add(
                                    x,
                                    0,
                                    z
                            )
            );
        }

        shiftManager.shift(player);
    }
}