package org.spud114.shifter;

import org.bukkit.entity.Player;
import org.bukkit.event.Listener;

/** Main-thread diagnostics for a single configured camera test. */
public interface CutsceneAdapter extends Listener {
    String status(Player player);
    String state(Player player);
    void play(Player player);
    /** End the caller's diagnostic. A provider without session handles may continue playback. */
    void stop(Player player);
    /** Cancel Shifter-owned monitoring at lifecycle boundaries. */
    void cancel();
}
