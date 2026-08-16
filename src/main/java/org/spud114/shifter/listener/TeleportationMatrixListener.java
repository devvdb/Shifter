package org.spud114.shifter.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.spud114.shifter.story.TeleportationMatrixManager;

public class TeleportationMatrixListener
        implements Listener {

    private final TeleportationMatrixManager matrixManager;

    public TeleportationMatrixListener(
            TeleportationMatrixManager matrixManager
    ) {

        this.matrixManager =
                matrixManager;
    }

    @EventHandler
    public void onPlayerInteract(
            PlayerInteractEvent event
    ) {

        /*
         * Avoid receiving the same interaction
         * from both hands.
         */
        if (event.getHand()
                != EquipmentSlot.HAND) {

            return;
        }

        Action action =
                event.getAction();

        if (action
                != Action.RIGHT_CLICK_AIR
                &&
                action
                        != Action.RIGHT_CLICK_BLOCK) {

            return;
        }

        ItemStack item =
                event.getItem();

        if (!matrixManager.isMatrix(
                item
        )) {

            return;
        }

        /*
         * Stop the Nether Star's normal interaction
         * from doing anything else.
         */
        event.setCancelled(
                true
        );

        matrixManager.useMatrix(
                event.getPlayer(),
                item
        );
    }
}