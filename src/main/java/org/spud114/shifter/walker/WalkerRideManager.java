package org.spud114.shifter.walker;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;
import org.spud114.shifter.walker.combat.WalkerCombat;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Arc-2/3 Walker passenger system.
 *
 * Right-click any Walker Interaction hitbox to ride.
 * Sneak dismounts safely.
 * If the Walker owner unshifts, all riders are returned safely to ground.
 */
public final class WalkerRideManager
        implements Listener {

    private final Shifter plugin;

    /*
     * rider UUID -> Walker owner UUID
     */
    private final Map<UUID, UUID> riders =
            new HashMap<>();

    public WalkerRideManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;
    }

    @EventHandler
    public void onInteract(
            PlayerInteractEntityEvent event
    ) {

        Entity clicked =
                event.getRightClicked();

        if (!(clicked
                instanceof Interaction)) {

            return;
        }

        Walker walker =
                WalkerCombat.findWalkerForHitbox(
                        clicked.getUniqueId()
                );

        if (walker == null
                ||
                !walker.isUtilityMode()) {

            return;
        }

        Player rider =
                event.getPlayer();

        if (rider.getUniqueId()
                .equals(
                        walker.getPlayer()
                                .getUniqueId()
                )) {

            return;
        }

        event.setCancelled(
                true
        );

        mount(
                rider,
                walker
        );
    }

    @EventHandler
    public void onSneak(
            PlayerToggleSneakEvent event
    ) {

        if (!event.isSneaking()) {

            return;
        }

        if (!riders.containsKey(
                event.getPlayer()
                        .getUniqueId()
        )) {

            return;
        }

        dismount(
                event.getPlayer(),
                true
        );
    }

    @EventHandler
    public void onQuit(
            PlayerQuitEvent event
    ) {

        riders.remove(
                event.getPlayer()
                        .getUniqueId()
        );
    }

    public boolean isRiding(Player player) {
        return riders.containsKey(player.getUniqueId());
    }

    public void tick() {

        Iterator<Map.Entry<UUID, UUID>> iterator =
                riders.entrySet()
                        .iterator();

        while (iterator.hasNext()) {

            Map.Entry<UUID, UUID> entry =
                    iterator.next();

            Player rider =
                    Bukkit.getPlayer(
                            entry.getKey()
                    );

            Player owner =
                    Bukkit.getPlayer(
                            entry.getValue()
                    );

            if (rider == null
                    ||
                    !rider.isOnline()
                    ||
                    owner == null
                    ||
                    !owner.isOnline()) {

                iterator.remove();
                continue;
            }

            Walker walker =
                    plugin.getShiftManager()
                            .getWalker(
                                    owner
                            );

            if (walker == null
                    ||
                    !walker.isUtilityMode()) {

                Location fallback =
                        rider.getLocation()
                                .clone();

                iterator.remove();

                safeGroundTeleport(
                        rider,
                        fallback
                );

                continue;
            }

            Location rideLocation =
                    walker.getRideLocation();

            if (rideLocation == null
                    ||
                    rideLocation.getWorld()
                            ==
                            null) {

                continue;
            }

            /*
             * Teleport rather than using Bukkit passengers. Display/Interaction
             * entity passenger chains are fragile with Geyser and with the
             * Walker's moving procedural model. This gives the rider the same
             * visual result while retaining independent camera control.
             */
            float yaw =
                    rider.getLocation()
                            .getYaw();

            float pitch =
                    rider.getLocation()
                            .getPitch();

            rideLocation.setYaw(
                    yaw
            );

            rideLocation.setPitch(
                    pitch
            );

            rider.teleport(
                    rideLocation
            );

            rider.setVelocity(
                    new Vector()
            );

            rider.setFallDistance(
                    0.0f
            );
        }
    }

    public void releaseRiders(
            Walker walker
    ) {

        if (walker == null) {

            return;
        }

        UUID ownerId =
                walker.getPlayer()
                        .getUniqueId();

        for (UUID riderId :
                new java.util.ArrayList<>(
                        riders.keySet()
                )) {

            UUID mapped =
                    riders.get(
                            riderId
                    );

            if (!ownerId.equals(
                    mapped
            )) {

                continue;
            }

            Player rider =
                    Bukkit.getPlayer(
                            riderId
                    );

            riders.remove(
                    riderId
            );

            if (rider != null
                    &&
                    rider.isOnline()) {

                Location ground =
                        walker.getSafeGroundLocation();

                if (ground != null) {

                    rider.teleport(
                            ground
                    );

                    rider.setFallDistance(
                            0.0f
                    );
                }
            }
        }
    }

    private void mount(
            Player rider,
            Walker walker
    ) {

        /*
         * If the player was already riding some other Walker, safely release
         * the old state first.
         */
        dismount(
                rider,
                false
        );

        riders.put(
                rider.getUniqueId(),
                walker.getPlayer()
                        .getUniqueId()
        );

        Location top =
                walker.getRideLocation();

        if (top != null) {

            top.setYaw(
                    rider.getLocation()
                            .getYaw()
            );

            top.setPitch(
                    rider.getLocation()
                            .getPitch()
            );

            rider.teleport(
                    top
            );
        }

        rider.setFallDistance(
                0.0f
        );

        rider.sendMessage(
                "§7You climb onto the Shifter. §fSneak §7to climb down."
        );

        rider.playSound(
                rider.getLocation(),
                Sound.BLOCK_CHAIN_PLACE,
                0.8f,
                1.1f
        );
    }

    private void dismount(
            Player rider,
            boolean notify
    ) {

        UUID ownerId =
                riders.remove(
                        rider.getUniqueId()
                );

        if (ownerId == null) {

            return;
        }

        Player owner =
                Bukkit.getPlayer(
                        ownerId
                );

        Walker walker =
                owner == null
                        ?
                        null
                        :
                        plugin.getShiftManager()
                                .getWalker(
                                        owner
                                );

        Location ground =
                walker == null
                        ?
                        rider.getLocation()
                        :
                        walker.getSafeGroundLocation();

        safeGroundTeleport(
                rider,
                ground
        );

        if (notify) {

            rider.sendMessage(
                    "§7You climb down from the Shifter."
            );
        }
    }

    private void safeGroundTeleport(
            Player player,
            Location around
    ) {

        if (around == null
                ||
                around.getWorld()
                        ==
                        null) {

            return;
        }

        Location result =
                around.clone();

        int x =
                result.getBlockX();

        int z =
                result.getBlockZ();

        int y =
                result.getWorld()
                        .getHighestBlockAt(
                                x,
                                z
                        )
                        .getY()
                        +
                        1;

        result.setX(
                x + 0.5
        );

        result.setY(
                y
        );

        result.setZ(
                z + 0.5
        );

        result.setPitch(
                0.0f
        );

        player.teleport(
                result
        );

        player.setVelocity(
                new Vector()
        );

        player.setFallDistance(
                0.0f
        );
    }
}
