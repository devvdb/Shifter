package org.spud114.shifter.listener;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.spud114.shifter.ShiftManager;

public class ShiftDisconnectListener implements Listener {

    private final ShiftManager shiftManager;

    public ShiftDisconnectListener(ShiftManager shiftManager) {
        this.shiftManager = shiftManager;
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {

        Player player = event.getPlayer();

        if (shiftManager.isShifted(player)) {
            shiftManager.unshift(player);
        }
    }
}