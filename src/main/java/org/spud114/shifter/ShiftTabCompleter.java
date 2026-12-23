package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class ShiftTabCompleter implements TabCompleter {

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {
        if (args.length == 1) {
            List<String> commands = new ArrayList<>(List.of("help"));
            if (sender instanceof Player) {
                commands.addAll(List.of("shift", "unshift"));
            }
            if (sender.isOp()) {
                commands.addAll(List.of("role", "item", "story"));
                if (sender instanceof Player) {
                    commands.add("debug");
                }
            }
            return filter(commands, args[0]);
        }

        if (!sender.isOp() || args.length == 0
                || (args[0].equalsIgnoreCase("debug") && !(sender instanceof Player))) {
            return List.of();
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("story")) {
            return filter(List.of("1", "2", "3"), args[1]);
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("role")) {
            return filter(
                    List.of("matrix", "sniper", "technician", "remove", "list"),
                    args[1]
            );
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("item")) {
            return filter(
                    List.of("matrix", "sniper", "relic", "weapon", "magnet", "compass", "setcompass", "setmatrix", "setspawn", "setcodewall", "setbossdropwall", "setlavapit", "setnethergatewall", "setnetherbossdest", "setnetherbossdropwall", "setnetherbossarena", "setcrawlerlair", "setcrawlerwall", "setcrawlerspawner", "setcrawlerchamber", "setshrine"),
                    args[1]
            );
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("debug")) {
            return filter(
                    List.of(
                            "status",
                            "leg",
                            "phase2",
                            "pound",
                            "core",
                            "corekill",
                            "defeat",
                            "hitboxes",
                            "herobrinekill",
                            "drifterspawn",
                            "drifterremove",
                            "drifterremoveall",
                            "drifterfight",
                            "drifterstun",
                            "drifterpin",
                            "drifterkill",
                            "drifter4spawn",
                            "wavestart", "crawlerboss", "crawlerclear", "codepapers", "puzzlestart", "dunes", "lavaboss", "lavakill", "dividerboss", "dividerkill", "boss2complete", "resetmatrix",
                            "resetroles",
                            "intro",
                            "resetstory"
                    ),
                    args[1]
            );
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("debug")
                && args[1].equalsIgnoreCase("leg")) {
            return filter(List.of("1", "2", "3"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("setcompass")) {
            return filter(List.of("1", "2", "3", "4"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("setmatrix")) {
            return filter(List.of("1", "2"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("setspawn")) {
            return filter(List.of("1", "2"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("setcrawlerspawner")) {
            return filter(List.of("1", "2", "3", "4"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("setlavapit")) {
            return filter(List.of("1", "2", "3"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && (args[1].equalsIgnoreCase("relic")
                || args[1].equalsIgnoreCase("weapon"))) {

            return filter(
                    List.of(
                            "heartforge",
                            "gale",
                            "voidwing",
                            "gravetide",
                            "ashenstep",
                            "wardensbell",
                            "frostbound",
                            "echoshard"
                    ),
                    args[2]
            );
        }

        if (args.length == 4
                && args[0].equalsIgnoreCase("item")
                && (args[1].equalsIgnoreCase("relic")
                || args[1].equalsIgnoreCase("weapon"))) {

            return playerNames(
                    args[3]
            );
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("compass")) {
            return filter(List.of("1", "2", "3", "4", "5", "6"), args[2]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("item")
                && (
                args[1].equalsIgnoreCase("matrix")
                        || args[1].equalsIgnoreCase("sniper")
                        || args[1].equalsIgnoreCase("magnet")
        )) {
            return playerNames(args[2]);
        }

        if (args.length == 4
                && args[0].equalsIgnoreCase("item")
                && args[1].equalsIgnoreCase("compass")) {
            return playerNames(args[3]);
        }

        if (args.length == 3
                && args[0].equalsIgnoreCase("role")
                && (
                args[1].equalsIgnoreCase("matrix")
                        || args[1].equalsIgnoreCase("sniper")
                        || args[1].equalsIgnoreCase("technician")
                        || args[1].equalsIgnoreCase("remove")
        )) {
            return playerNames(args[2]);
        }

        return List.of();
    }

    private List<String> playerNames(String typed) {
        List<String> players = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            players.add(player.getName());
        }
        return filter(players, typed);
    }

    private List<String> filter(
            List<String> possibilities,
            String typed
    ) {
        String lower = typed.toLowerCase(Locale.ROOT);
        List<String> matches = new ArrayList<>();
        for (String possibility : possibilities) {
            if (possibility.toLowerCase(Locale.ROOT).startsWith(lower)) {
                matches.add(possibility);
            }
        }
        return matches;
    }
}
