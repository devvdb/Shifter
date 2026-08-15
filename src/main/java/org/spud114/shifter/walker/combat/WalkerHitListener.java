package org.spud114.shifter.walker.combat;

import org.bukkit.Material;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;

public class WalkerHitListener
        implements Listener {

    /*
     * Easy tuning values.
     */
    private static final double WOOD_AXE_DAMAGE =
            16.0;

    private static final double GOLD_AXE_DAMAGE =
            18.0;

    private static final double STONE_AXE_DAMAGE =
            20.0;

    private static final double IRON_AXE_DAMAGE =
            24.0;

    private static final double DIAMOND_AXE_DAMAGE =
            28.0;

    private static final double NETHERITE_AXE_DAMAGE =
            32.0;

    private static final double MACE_DAMAGE =
            45.0;

    /*
     * Arrow#getDamage() is normally relatively small,
     * so crossbow damage gets multiplied.
     */
    private static final double CROSSBOW_MULTIPLIER =
            6.0;

    private static final double MIN_CROSSBOW_DAMAGE =
            15.0;

    /*
     * ========================================
     * MELEE
     * ========================================
     */
    @EventHandler(
            ignoreCancelled = true
    )
    public void onDamage(
            EntityDamageByEntityEvent event
    ) {

        WalkerSegment segment =
                WalkerCombat.findSegment(
                        event.getEntity()
                                .getUniqueId()
                );

        if (segment == null) {
            return;
        }

        /*
         * Interaction itself should never receive normal
         * Minecraft damage.
         */
        event.setCancelled(
                true
        );

        if (!(event.getDamager()
                instanceof Player player)) {

            return;
        }

        ItemStack weapon =
                player.getInventory()
                        .getItemInMainHand();

        double damage =
                getMeleeDamage(
                        weapon.getType()
                );

        if (damage <= 0) {

            /*
             * Sword, fist, bow, trident, etc.
             */
            return;
        }

        segment.getOwner()
                .damageSegment(
                        segment,
                        damage,
                        player
                );
    }

    /*
     * ========================================
     * CROSSBOW
     * ========================================
     */
    @EventHandler(
            ignoreCancelled = true
    )
    public void onProjectileHit(
            ProjectileHitEvent event
    ) {

        if (event.getHitEntity()
                == null) {

            return;
        }

        WalkerSegment segment =
                WalkerCombat.findSegment(
                        event.getHitEntity()
                                .getUniqueId()
                );

        if (segment == null) {
            return;
        }

        if (!(event.getEntity()
                instanceof AbstractArrow arrow)) {

            return;
        }

        /*
         * Critical:
         *
         * Bow arrows return false.
         * Crossbow arrows return true.
         */
        if (!arrow.isShotFromCrossbow()) {
            return;
        }

        if (!(arrow.getShooter()
                instanceof Player player)) {

            return;
        }

        double damage =
                Math.max(
                        MIN_CROSSBOW_DAMAGE,
                        arrow.getDamage()
                                * CROSSBOW_MULTIPLIER
                );

        segment.getOwner()
                .damageSegment(
                        segment,
                        damage,
                        player
                );

        /*
         * Don't let one piercing bolt hit the same giant
         * segment repeatedly.
         */
        arrow.remove();
    }

    private double getMeleeDamage(
            Material material
    ) {

        return switch (material) {

            case WOODEN_AXE ->
                    WOOD_AXE_DAMAGE;

            case GOLDEN_AXE ->
                    GOLD_AXE_DAMAGE;

            case STONE_AXE ->
                    STONE_AXE_DAMAGE;

            case IRON_AXE ->
                    IRON_AXE_DAMAGE;

            case DIAMOND_AXE ->
                    DIAMOND_AXE_DAMAGE;

            case NETHERITE_AXE ->
                    NETHERITE_AXE_DAMAGE;

            case MACE ->
                    MACE_DAMAGE;

            default ->
                    0.0;
        };
    }
}