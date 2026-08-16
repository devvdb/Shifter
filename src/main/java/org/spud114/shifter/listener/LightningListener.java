package org.spud114.shifter.listener;

import org.bukkit.event.Listener;

/*
 * Kept so you do not have to delete the class from your project.
 *
 * ShiftCommand now uses strikeLightningEffect() for BOTH lightning
 * rings, so there is no real lightning damage/fire to cancel.
 *
 * The old listener cancelled every lightning-damage and lightning-
 * ignite event on the whole server, including natural lightning,
 * which is broader than Shifter needs.
 */
public class LightningListener implements Listener {
}
