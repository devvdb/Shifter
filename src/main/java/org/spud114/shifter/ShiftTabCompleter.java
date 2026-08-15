package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

public class ShiftTabCompleter implements TabCompleter {

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {

        /*
         * /shift <TAB>
         */
        if (args.length == 1) {

            List<String> options =
                    new ArrayList<>();

            options.add("role");

            return filter(
                    options,
                    args[0]
            );
        }

        /*
         * /shift role <TAB>
         */
        if (args.length == 2
                &&
                args[0].equalsIgnoreCase("role")) {

            List<String> options =
                    new ArrayList<>();

            options.add("matrix");
            options.add("remove");
            options.add("list");

            return filter(
                    options,
                    args[1]
            );
        }

        /*
         * /shift role matrix <TAB>
         * /shift role survivor <TAB>
         * /shift role remove <TAB>
         */
        if (args.length == 3
                &&
                args[0].equalsIgnoreCase("role")
                &&
                (
                        args[1].equalsIgnoreCase("matrix")
                                ||
                                args[1].equalsIgnoreCase("remove")
                )) {

            List<String> players =
                    new ArrayList<>();

            for (Player player :
                    Bukkit.getOnlinePlayers()) {

                players.add(
                        player.getName()
                );
            }

            return filter(
                    players,
                    args[2]
            );
        }

        return List.of();
    }

    /*
     * Allows partial typing:
     *
     * /shift r<TAB>
     *     -> role
     *
     * /shift role m<TAB>
     *     -> matrix
     */
    private List<String> filter(
            List<String> possibilities,
            String typed
    ) {

        String lower =
                typed.toLowerCase();

        List<String> matches =
                new ArrayList<>();

        for (String possibility :
                possibilities) {

            if (possibility
                    .toLowerCase()
                    .startsWith(
                            lower
                    )) {

                matches.add(
                        possibility
                );
            }
        }

        return matches;
    }
}