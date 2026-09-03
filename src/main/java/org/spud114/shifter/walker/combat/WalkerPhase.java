package org.spud114.shifter.walker.combat;

public enum WalkerPhase {

    PHASE_ONE_LEGS,

    PHASE_TWO_CORE,

    /*
     * Core has reached 0 HP, but the Shifter is still
     * visually exploding / rising before the finale starts.
     */
    DEFEAT_CINEMATIC,

    DEFEATED
}
