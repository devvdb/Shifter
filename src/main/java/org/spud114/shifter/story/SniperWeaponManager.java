package org.spud114.shifter.story;

import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CrossbowMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class SniperWeaponManager
        implements Listener {

    private static final double MAX_LASER_DISTANCE =
            120.0;

    private static final double ENTITY_RAY_SIZE =
            0.9;

    private static final long LASER_COOLDOWN_MILLIS =
            60_000L;

    private final Shifter plugin;

    private final ShifterStoryManager storyManager;

    private final NamespacedKey weaponKey;

    private final Map<UUID, Long> lastShotAt =
            new HashMap<>();

    public SniperWeaponManager(
            Shifter plugin,
            ShifterStoryManager storyManager
    ) {

        this.plugin =
                plugin;

        this.storyManager =
                storyManager;

        this.weaponKey =
                new NamespacedKey(
                        plugin,
                        "sniper_disruptor"
                );
    }

    public ItemStack createWeapon() {

        ItemStack item =
                new ItemStack(
                        Material.CROSSBOW
                );

        ItemMeta rawMeta =
                item.getItemMeta();

        if (!(rawMeta instanceof CrossbowMeta meta)) {
            return item;
        }

        meta.setDisplayName(
                ChatColor.AQUA.toString()
                        +
                        ChatColor.BOLD
                        +
                        "Sniper Disruptor"
        );

        meta.getPersistentDataContainer()
                .set(
                        weaponKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        List<String> lore =
                new ArrayList<>();

        lore.add(
                ChatColor.GRAY
                        +
                        "Disrupts powerful supernatural defenses."
        );

        lore.add(
                ""
        );

        lore.add(
                ChatColor.AQUA
                        +
                        "Right-click: "
                        +
                        ChatColor.WHITE
                        +
                        "Fire particle laser"
        );

        lore.add(
                ChatColor.DARK_GRAY
                        +
                        "Only the Sniper can use it."
        );

        meta.setLore(
                lore
        );

        item.setItemMeta(
                meta
        );

        return item;
    }

    public void giveWeapon(
            Player player
    ) {

        if (player == null) {
            return;
        }

        ItemStack weapon =
                createWeapon();

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            weapon,
                            player,
                            "sniper_disruptor"
                    );
        }

        var leftovers =
                player.getInventory()
                        .addItem(
                                weapon
                        );

        for (ItemStack leftover :
                leftovers.values()) {

            player.getWorld()
                    .dropItemNaturally(
                            player.getLocation(),
                            leftover
                    );
        }

        player.sendMessage(
                ChatColor.AQUA.toString()
                        +
                        ChatColor.BOLD
                        +
                        "You received the Sniper Disruptor."
        );
    }

    public boolean isSniperWeapon(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.CROSSBOW) {

            return false;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return false;
        }

        Byte marker =
                meta.getPersistentDataContainer()
                        .get(
                                weaponKey,
                                PersistentDataType.BYTE
                        );

        return marker != null
                &&
                marker == (byte) 1;
    }

    @EventHandler
    public void onUse(
            PlayerInteractEvent event
    ) {

        if (event.getHand()
                !=
                EquipmentSlot.HAND) {

            return;
        }

        Action action =
                event.getAction();

        if (action != Action.RIGHT_CLICK_AIR
                &&
                action != Action.RIGHT_CLICK_BLOCK) {

            return;
        }

        ItemStack item =
                event.getItem();

        if (!isSniperWeapon(
                item
        )) {

            return;
        }

        /*
         * No bolt is loaded/fired. This is a pure particle ray.
         */
        event.setCancelled(
                true
        );

        Player player =
                event.getPlayer();

        if (!storyManager.isSniper(
                player
        )) {

            player.sendMessage(
                    ChatColor.RED
                            +
                            "The Sniper Disruptor will not respond to you."
            );

            return;
        }

        long now =
                System.currentTimeMillis();

        long last =
                lastShotAt.getOrDefault(
                        player.getUniqueId(),
                        0L
                );

        if (now - last
                <
                LASER_COOLDOWN_MILLIS) {

            long remainingMillis =
                    LASER_COOLDOWN_MILLIS
                            -
                            (
                                    now
                                            -
                                            last
                            );

            long remainingSeconds =
                    Math.max(
                            1L,
                            (
                                    remainingMillis
                                            +
                                            999L
                            )
                                    /
                                    1000L
                    );

            player.sendMessage(
                    ChatColor.RED
                            +
                            "Sniper Disruptor cooldown: "
                            +
                            remainingSeconds
                            +
                            "s"
            );

            return;
        }

        /*
         * Only a successful Herobrine incapacitation
         * consumes the one-minute cooldown.
         */
        if (fireLaser(
                player
        )) {

            lastShotAt.put(
                    player.getUniqueId(),
                    now
            );
        }
    }

    private boolean fireLaser(
            Player player
    ) {

        Location eye =
                player.getEyeLocation();

        Vector direction =
                eye.getDirection()
                        .normalize();

        World world =
                eye.getWorld();

        double effectiveDistance =
                MAX_LASER_DISTANCE;

        RayTraceResult blockHit =
                world.rayTraceBlocks(
                        eye,
                        direction,
                        MAX_LASER_DISTANCE,
                        FluidCollisionMode.NEVER,
                        true
                );

        if (blockHit != null
                &&
                blockHit.getHitPosition()
                        !=
                        null) {

            effectiveDistance =
                    blockHit.getHitPosition()
                            .distance(
                                    eye.toVector()
                            );
        }

        RayTraceResult entityHit =
                world.rayTraceEntities(
                        eye,
                        direction,
                        effectiveDistance,
                        ENTITY_RAY_SIZE,
                        entity ->
                                plugin.getFinaleManager()
                                        !=
                                        null
                                        &&
                                        plugin.getFinaleManager()
                                                .isHerobrine(
                                                        entity
                                                )
                );

        double beamLength =
                effectiveDistance;

        Entity hitEntity =
                null;

        if (entityHit != null
                &&
                entityHit.getHitPosition()
                        !=
                        null) {

            beamLength =
                    entityHit.getHitPosition()
                            .distance(
                                    eye.toVector()
                            );

            hitEntity =
                    entityHit.getHitEntity();
        }

        drawLaser(
                world,
                eye,
                direction,
                beamLength
        );

        world.playSound(
                eye,
                Sound.ENTITY_FIREWORK_ROCKET_SHOOT,
                2.0f,
                1.8f
        );

        if (hitEntity == null) {

            return false;
        }

        return plugin.getFinaleManager()
                .incapacitateHerobrine(
                        player,
                        hitEntity
                );
    }

    private void drawLaser(
            World world,
            Location start,
            Vector direction,
            double distance
    ) {

        Vector origin =
                start.toVector();

        for (double d = 0.0;
             d <= distance;
             d += 0.45) {

            Vector point =
                    origin.clone()
                            .add(
                                    direction.clone()
                                            .multiply(
                                                    d
                                            )
                            );

            world.spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    point.getX(),
                    point.getY(),
                    point.getZ(),
                    1,
                    0,
                    0,
                    0,
                    0
            );

            if (((int) (d * 10))
                    %
                    9
                    ==
                    0) {

                world.spawnParticle(
                        Particle.END_ROD,
                        point.getX(),
                        point.getY(),
                        point.getZ(),
                        1,
                        0,
                        0,
                        0,
                        0
                );
            }
        }
    }
}
