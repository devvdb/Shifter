package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.spud114.shifter.Shifter;

import java.util.UUID;
import java.util.Locale;

/**
 * Shared lifecycle for custom story/relic items.
 *
 * - Relics remember their current holder.
 * - A dropped relic may remain on the ground for 10 seconds.
 * - If nobody picks it up, it returns to its recorded holder.
 * - If another player picks it up, ownership transfers to that player.
 * - Item-frame placement is allowed and cancels the ground-return behavior
 *   naturally because the dropped Item entity no longer exists.
 */
public final class RelicLifecycleManager
        implements Listener {

    private static final long RETURN_DELAY_TICKS =
            20L * 10L;

    private final Shifter plugin;

    private final NamespacedKey relicKey;

    private final NamespacedKey relicTypeKey;

    private final NamespacedKey relicOwnerKey;

    public RelicLifecycleManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.relicKey =
                new NamespacedKey(
                        plugin,
                        "relic"
                );

        this.relicTypeKey =
                new NamespacedKey(
                        plugin,
                        "relic_type"
                );

        this.relicOwnerKey =
                new NamespacedKey(
                        plugin,
                        "relic_owner"
                );
    }

    public ItemStack markRelic(
            ItemStack item,
            String type
    ) {

        if (item == null
                ||
                item.getType()
                        ==
                        Material.AIR) {

            return item;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return item;
        }

        meta.getPersistentDataContainer()
                .set(
                        relicKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        if (type != null
                &&
                !type.isBlank()) {

            meta.getPersistentDataContainer()
                    .set(
                            relicTypeKey,
                            PersistentDataType.STRING,
                            type
                    );
        }

        item.setItemMeta(
                meta
        );

        return item;
    }

    public ItemStack assignOwner(
            ItemStack item,
            Player owner,
            String type
    ) {

        markRelic(
                item,
                type
        );

        if (item == null
                ||
                owner == null) {

            return item;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return item;
        }

        meta.getPersistentDataContainer()
                .set(
                        relicOwnerKey,
                        PersistentDataType.STRING,
                        owner.getUniqueId()
                                .toString()
                );

        item.setItemMeta(
                meta
        );

        return item;
    }

    public boolean isRelic(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        ==
                        Material.AIR) {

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
                                relicKey,
                                PersistentDataType.BYTE
                        );

        if (marker != null
                &&
                marker
                        ==
                        (byte) 1) {

            return true;
        }

        /*
         * Backward compatibility for relics/custom story items created by
         * older builds before the shared `relic` marker existed.
         *
         * We intentionally whitelist user-facing item keys instead of
         * treating setup sticks and temporary puzzle markers as relics.
         */
        String pluginNamespace =
                plugin.getName()
                        .toLowerCase(
                                Locale.ROOT
                        );

        for (NamespacedKey key :
                meta.getPersistentDataContainer()
                        .getKeys()) {

            if (!key.getNamespace()
                    .equals(
                            pluginNamespace
                    )) {

                continue;
            }

            String name =
                    key.getKey();

            if (name.contains(
                    "matrix"
            )
                    ||
                    name.contains(
                            "sniper"
                    )
                    ||
                    name.contains(
                            "magnet"
                    )
                    ||
                    name.contains(
                            "story_reward"
                    )
                    ||
                    name.contains(
                            "optional_relic"
                    )
                    ||
                    name.contains(
                            "story_compass"
                    )
                    ||
                    name.equals(
                            "nether_boss_key"
                    )
                    ||
                    name.equals(
                            "nether_gate_compass"
                    )
                    ||
                    name.contains(
                            "relic"
                    )) {

                return true;
            }
        }

        return false;
    }

    public UUID getOwner(
            ItemStack item
    ) {

        if (!isRelic(
                item
        )) {

            return null;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return null;
        }

        String owner =
                meta.getPersistentDataContainer()
                        .get(
                                relicOwnerKey,
                                PersistentDataType.STRING
                        );

        if (owner == null) {

            return null;
        }

        try {

            return UUID.fromString(
                    owner
            );

        } catch (IllegalArgumentException ignored) {

            return null;
        }
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDrop(
            PlayerDropItemEvent event
    ) {

        Item dropped =
                event.getItemDrop();

        ItemStack stack =
                dropped.getItemStack();

        if (!isRelic(
                stack
        )) {

            return;
        }

        /*
         * If an older relic did not yet have an owner tag, the person who
         * dropped it becomes its first recorded holder.
         */
        if (getOwner(
                stack
        )
                ==
                null) {

            assignOwner(
                    stack,
                    event.getPlayer(),
                    stack.getItemMeta().getPersistentDataContainer()
                            .getOrDefault(relicTypeKey, PersistentDataType.STRING, "legacy")
            );

            dropped.setItemStack(
                    stack
            );
        }

        UUID droppedEntityId =
                dropped.getUniqueId();

        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () -> returnIfStillDropped(
                                droppedEntityId
                        ),
                        RETURN_DELAY_TICKS
                );
    }

    @EventHandler(priority = org.bukkit.event.EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickup(
            EntityPickupItemEvent event
    ) {

        if (!(event.getEntity()
                instanceof Player player)) {

            return;
        }

        Item item =
                event.getItem();

        ItemStack stack =
                item.getItemStack();

        if (!isRelic(
                stack
        )) {

            return;
        }

        /*
         * A deliberate hand-off is allowed. The picker becomes the new
         * holder and any old 10-second return task will find no ground Item.
         */
        assignOwner(
                stack,
                player,
                null
        );

        item.setItemStack(
                stack
        );
    }

    @EventHandler
    public void onFramePlace(
            HangingPlaceEvent event
    ) {

        if (!(event.getEntity()
                instanceof ItemFrame)) {

            return;
        }

        /*
         * No cancellation: framing relics is explicitly allowed.
         * There is nothing else required here; after placement there is no
         * dropped Item entity for the return task to retrieve.
         */
    }

    private void returnIfStillDropped(
            UUID droppedEntityId
    ) {

        Entity raw =
                Bukkit.getEntity(
                        droppedEntityId
                );

        if (!(raw
                instanceof Item item)
                ||
                !item.isValid()
                ||
                item.isDead()) {

            return;
        }

        ItemStack stack =
                item.getItemStack();

        if (!isRelic(
                stack
        )) {

            return;
        }

        UUID ownerId =
                getOwner(
                        stack
                );

        if (ownerId == null) {

            return;
        }

        Player owner =
                Bukkit.getPlayer(
                        ownerId
                );

        if (owner == null
                ||
                !owner.isOnline()) {

            /*
             * Do not destroy a relic just because its holder logged out.
             * Leave it where it is; a later pickup can transfer ownership.
             */
            return;
        }

        item.remove();

        var leftovers =
                owner.getInventory()
                        .addItem(
                                stack
                        );

        for (ItemStack leftover :
                leftovers.values()) {

            owner.getWorld()
                    .dropItemNaturally(
                            owner.getLocation(),
                            leftover
                    );
        }

        owner.sendMessage(
                ChatColor.DARK_PURPLE
                        +
                        "Your relic returned to you."
        );
    }
}
