package org.spud114.shifter.listener;

import org.bukkit.Input;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import org.spud114.shifter.ShiftManager;
import org.spud114.shifter.walker.Walker;

public class WalkerInputListener
        implements Listener {

    private final ShiftManager shiftManager;

    public WalkerInputListener(
            ShiftManager shiftManager
    ) {

        this.shiftManager =
                shiftManager;
    }

    @EventHandler
    public void onPlayerInput(
            PlayerInputEvent event
    ) {

        Player player =
                event.getPlayer();

        Walker walker =
                shiftManager.getWalker(
                        player
                );

        if (walker == null) {
            return;
        }

        Input input =
                event.getInput();

        /*
         * ONLY MOVEMENT.
         *
         * F is NOT handled here.
         *
         * F/offhand swap is handled by
         * UnshiftListener.
         */
        walker.setMovementInput(
                input.isForward(),
                input.isBackward(),
                input.isLeft(),
                input.isRight()
        );
    }
}