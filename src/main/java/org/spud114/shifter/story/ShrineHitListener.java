package org.spud114.shifter.story;

import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.spud114.shifter.Shifter;

public class ShrineHitListener
        implements Listener {

    private static final double WOOD_AXE_DAMAGE =
            6.0;

    private static final double GOLD_AXE_DAMAGE =
            7.0;

    private static final double STONE_AXE_DAMAGE =
            8.0;

    private static final double IRON_AXE_DAMAGE =
            10.0;

    private static final double DIAMOND_AXE_DAMAGE =
            12.0;

    private static final double NETHERITE_AXE_DAMAGE =
            14.0;

    private final Shifter plugin;

    public ShrineHitListener(
            Shifter plugin
    ) {

        this.plugin =
                plugin;
    }

    @EventHandler(
            ignoreCancelled = true
    )
    public void onDamage(
            EntityDamageByEntityEvent event
    ) {

        ShrineManager.ShrineInstance shrine =
                ShrineManager.findShrine(
                        event.getEntity()
                                .getUniqueId()
                );

        if (shrine == null) {
            return;
        }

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
                getAxeDamage(
                        weapon.getType()
                );

        if (damage <= 0.0) {

            player.sendMessage(
                    "§cThe shrine can only be damaged with an axe."
            );

            return;
        }

        /*
         * ========================================
         * SHRINE 4 FIRST HIT
         * ========================================
         *
         * This MUST happen before damageShrine().
         *
         * The old listener skipped StageFourManager
         * entirely, which is why Shrine 4 simply broke
         * and started the ordinary mob encounter.
         */
        if (shrine.getStage() == 4
                && plugin.getStageFourManager()
                .handleStageFourShrineHit(
                        shrine,
                        player
                )) {

            return;
        }

        shrine.getOwner()
                .damageShrine(
                        shrine,
                        player,
                        damage
                );
    }

    private double getAxeDamage(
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

            default ->
                    0.0;
        };
    }
}
