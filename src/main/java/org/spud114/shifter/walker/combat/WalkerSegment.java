package org.spud114.shifter.walker.combat;

import org.bukkit.entity.Interaction;
import org.spud114.shifter.walker.WalkerModel;

public class WalkerSegment {

    public enum Type {

        LEG,

        CORE
    }

    private final WalkerCombat owner;

    private final WalkerModel.CombatPart modelPart;

    private final Interaction hitbox;

    private final Type type;

    /*
     * 0, 1, 2 for legs.
     * -1 for core.
     */
    private final int legIndex;

    private final double maxHealth;

    private double health;

    private boolean destroyed;

    public WalkerSegment(
            WalkerCombat owner,
            WalkerModel.CombatPart modelPart,
            Interaction hitbox,
            Type type,
            int legIndex,
            double maxHealth
    ) {

        this.owner =
                owner;

        this.modelPart =
                modelPart;

        this.hitbox =
                hitbox;

        this.type =
                type;

        this.legIndex =
                legIndex;

        this.maxHealth =
                maxHealth;

        this.health =
                maxHealth;
    }

    public void damage(
            double amount
    ) {

        if (destroyed) {
            return;
        }

        health -= amount;

        if (health <= 0.0) {

            health =
                    0.0;

            destroy();
        }
    }

    private void destroy() {

        if (destroyed) {
            return;
        }

        destroyed =
                true;

        /*
         * Leg visuals disappear immediately when their
         * individual segment reaches 0 HP.
         *
         * The CORE is different: keep its BlockDisplay alive
         * so WalkerCombat can animate it during the defeat
         * cinematic. The cinematic removes it later.
         */
        if (type == Type.LEG) {

            modelPart.removeVisual();
        }

        /*
         * Destroy invisible Interaction hitbox.
         */
        if (!hitbox.isDead()) {

            hitbox.remove();
        }
    }

    public WalkerCombat getOwner() {
        return owner;
    }

    public WalkerModel.CombatPart getModelPart() {
        return modelPart;
    }

    public Interaction getHitbox() {
        return hitbox;
    }

    public Type getType() {
        return type;
    }

    public int getLegIndex() {
        return legIndex;
    }

    public double getMaxHealth() {
        return maxHealth;
    }

    public double getHealth() {
        return health;
    }

    public boolean isDestroyed() {
        return destroyed;
    }
}