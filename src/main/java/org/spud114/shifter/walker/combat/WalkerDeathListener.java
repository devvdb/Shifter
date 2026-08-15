package org.spud114.shifter.walker.combat;

import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;

public class WalkerDeathListener
        implements Listener {

    @EventHandler
    public void onPlayerDeath(
            PlayerDeathEvent event
    ) {

        Player player =
                event.getEntity();

        WalkerCombat.ShifterDeathCause cause =
                WalkerCombat.consumeDeathCause(
                        player.getUniqueId()
                );

        if (cause == null) {
            return;
        }

        /*
         * Only "Shifter" is red + bold.
         *
         * RESET ensures the period doesn't inherit
         * the red/bold formatting.
         */
        String shifterName =
                ChatColor.RED
                        +
                        ""
                        +
                        ChatColor.BOLD
                        +
                        "Shifter"
                        +
                        ChatColor.RESET;

        String message;

        if (cause ==
                WalkerCombat.ShifterDeathCause.CRUSHED) {

            message =
                    player.getName()
                            +
                            " was crushed by the "
                            +
                            shifterName
                            +
                            ".";

        } else {

            message =
                    player.getName()
                            +
                            " was flung by the "
                            +
                            shifterName
                            +
                            ".";
        }

        event.setDeathMessage(
                message
        );
    }
}