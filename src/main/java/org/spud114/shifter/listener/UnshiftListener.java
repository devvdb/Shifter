package org.spud114.shifter.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.spud114.shifter.ShiftManager;

public class UnshiftListener
        implements Listener {

    private final ShiftManager shiftManager;

    public UnshiftListener(
            ShiftManager shiftManager
    ) {

        this.shiftManager =
                shiftManager;
    }

    /*
     * ========================================
     * F / SWAP OFFHAND
     * ========================================
     *
     * Minecraft's default key is F.
     *
     * Technically what Bukkit receives is the player's
     * "Swap Item With Offhand" action, so this will still
     * work if somebody remaps F to another keyboard key.
     */
    @EventHandler(
            priority = EventPriority.HIGHEST,
            ignoreCancelled = false
    )
    public void onSwapHands(
            PlayerSwapHandItemsEvent event
    ) {

        Player player =
                event.getPlayer();

        if (!shiftManager.isShifted(
                player
        )) {

            return;
        }

        /*
         * Don't actually swap the items.
         */
        event.setCancelled(
                true
        );

        /*
         * F END SHIFT.
         */
        shiftManager.unshift(
                player
        );
    }

    @EventHandler
    public void onQuit(
            PlayerQuitEvent event
    ) {

        Player player =
                event.getPlayer();

        shiftManager.handleQuit(
                player
        );
    }
}