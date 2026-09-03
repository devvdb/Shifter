package org.spud114.shifter.story;

import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.List;

/**
 * Keeps the Sniper weapon spoiler-free.
 *
 * This intentionally sits outside SniperWeaponManager so old
 * or already-created Disruptors also get cleaned.
 */
public class SniperSpoilerGuard
        implements Listener {

    private final Shifter plugin;

    public SniperSpoilerGuard(
            Shifter plugin
    ) {

        this.plugin =
                plugin;
    }

    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        plugin.getServer()
                .getScheduler()
                .runTaskLater(
                        plugin,
                        () -> scrubPlayer(
                                event.getPlayer()
                        ),
                        5L
                );
    }

    @EventHandler
    public void onHeldItemChange(
            PlayerItemHeldEvent event
    ) {

        plugin.getServer()
                .getScheduler()
                .runTask(
                        plugin,
                        () -> scrubPlayer(
                                event.getPlayer()
                        )
                );
    }

    @EventHandler
    public void onInventoryClick(
            InventoryClickEvent event
    ) {

        if (!(event.getWhoClicked()
                instanceof Player player)) {

            return;
        }

        plugin.getServer()
                .getScheduler()
                .runTask(
                        plugin,
                        () -> scrubPlayer(
                                player
                        )
                );
    }

    public void tick() {

        if (org.bukkit.Bukkit.getCurrentTick()
                %
                20
                !=
                0) {

            return;
        }

        for (Player player :
                org.bukkit.Bukkit.getOnlinePlayers()) {

            scrubPlayer(
                    player
            );
        }
    }

    public void scrubPlayer(
            Player player
    ) {

        if (player == null) {
            return;
        }

        for (ItemStack item :
                player.getInventory()
                        .getContents()) {

            scrubItem(
                    item
            );
        }

        scrubItem(
                player.getInventory()
                        .getItemInOffHand()
        );
    }

    private void scrubItem(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.CROSSBOW) {

            return;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null
                ||
                !meta.hasDisplayName()) {

            return;
        }

        String plainName =
                ChatColor.stripColor(
                        meta.getDisplayName()
                );

        if (plainName == null
                ||
                !plainName.toLowerCase()
                        .contains(
                                "sniper disruptor"
                        )) {

            return;
        }

        List<String> lore =
                meta.getLore();

        List<String> safeLore =
                new ArrayList<>();

        if (lore != null) {

            for (String line :
                    lore) {

                String plain =
                        ChatColor.stripColor(
                                line
                        );

                if (plain != null
                        &&
                        plain.toLowerCase()
                                .contains(
                                        "herobrine"
                                )) {

                    continue;
                }

                safeLore.add(
                        line
                );
            }
        }

        /*
         * If the old lore consisted almost entirely of a
         * finale spoiler, replace it with neutral information.
         */
        if (safeLore.isEmpty()) {

            safeLore.add(
                    "§7A specialized long-range disruptor."
            );

            safeLore.add(
                    "§7Its true purpose is not yet known."
            );
        }

        meta.setLore(
                safeLore
        );

        item.setItemMeta(
                meta
        );
    }
}
