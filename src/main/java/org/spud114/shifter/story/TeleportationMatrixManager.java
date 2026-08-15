package org.spud114.shifter.story;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public class TeleportationMatrixManager {

    /*
     * ========================================
     * MATRIX RULES
     * ========================================
     */

    private static final int MAX_USES =
            2;

    private static final double X_TELEPORT_DISTANCE =
            -1000.0;

    /*
     * 5 REAL-WORLD DAYS
     */
    private static final long FIVE_DAYS_MILLIS =
            5L
                    * 24L
                    * 60L
                    * 60L
                    * 1000L;

    private static final String CONFIG_FIRST_USE =
            "story.matrix.first-use-at";

    private static final String CONFIG_COMPASS_UNLOCK =
            "story.matrix.compass-unlock-at";

    private final JavaPlugin plugin;

    private final ShifterStoryManager storyManager;

    /*
     * Item tags.
     */
    private final NamespacedKey matrixKey;

    private final NamespacedKey usesKey;

    public TeleportationMatrixManager(
            JavaPlugin plugin,
            ShifterStoryManager storyManager
    ) {

        this.plugin =
                plugin;

        this.storyManager =
                storyManager;

        this.matrixKey =
                new NamespacedKey(
                        plugin,
                        "teleportation_matrix"
                );

        this.usesKey =
                new NamespacedKey(
                        plugin,
                        "teleportation_matrix_uses"
                );
    }

    /*
     * ========================================
     * CREATE MATRIX
     * ========================================
     */

    public ItemStack createMatrix() {

        ItemStack item =
                new ItemStack(
                        Material.NETHER_STAR
                );

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return item;
        }

        meta.setDisplayName(
                ChatColor.DARK_PURPLE.toString()
                        +
                        ChatColor.BOLD
                        +
                        "Teleportation Matrix"
        );

        PersistentDataContainer data =
                meta.getPersistentDataContainer();

        /*
         * Marks this Nether Star as OUR special item.
         */
        data.set(
                matrixKey,
                PersistentDataType.BYTE,
                (byte) 1
        );

        data.set(
                usesKey,
                PersistentDataType.INTEGER,
                MAX_USES
        );

        updateLore(
                meta,
                MAX_USES
        );

        item.setItemMeta(
                meta
        );

        return item;
    }

    /*
     * ========================================
     * GIVE MATRIX
     * ========================================
     */

    public void giveMatrix(
            Player player
    ) {

        if (player == null) {
            return;
        }

        ItemStack matrix =
                createMatrix();

        var leftovers =
                player.getInventory()
                        .addItem(
                                matrix
                        );

        /*
         * If inventory is full, drop it at their feet.
         */
        for (ItemStack leftover :
                leftovers.values()) {

            player.getWorld()
                    .dropItemNaturally(
                            player.getLocation(),
                            leftover
                    );
        }

        player.sendMessage(
                ChatColor.DARK_PURPLE.toString()
                        +
                        ChatColor.BOLD
                        +
                        "You have received the Teleportation Matrix."
        );
    }

    /*
     * ========================================
     * IDENTIFY MATRIX
     * ========================================
     */

    public boolean isMatrix(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        != Material.NETHER_STAR) {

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
                                matrixKey,
                                PersistentDataType.BYTE
                        );

        return marker != null
                &&
                marker == (byte) 1;
    }

    /*
     * ========================================
     * USE MATRIX
     * ========================================
     */

    public boolean useMatrix(
            Player user,
            ItemStack item
    ) {

        if (user == null
                ||
                item == null
                ||
                !isMatrix(
                        item
                )) {

            return false;
        }

        /*
         * Only the assigned Matrix Bearer
         * can activate this item.
         */
        if (!storyManager.isMatrixBearer(
                user
        )) {

            user.sendMessage(
                    ChatColor.RED
                            +
                            "The Teleportation Matrix does not respond to you."
            );

            return true;
        }

        int usesRemaining =
                getUsesRemaining(
                        item
                );

        if (usesRemaining <= 0) {

            user.sendMessage(
                    ChatColor.RED
                            +
                            "The Teleportation Matrix has no power remaining."
            );

            return true;
        }

        /*
         * First activation starts the REAL-WORLD
         * five-day storyline timer.
         */
        if (!hasMatrixBeenUsed()) {

            startFiveDayTimer();
        }

        /*
         * Teleport Matrix Bearer + all Survivors.
         *
         * Story Master is excluded by
         * storyManager.getOnlineParticipants().
         */
        teleportParticipants(
                user
        );

        usesRemaining--;

        setUsesRemaining(
                item,
                usesRemaining
        );

        if (usesRemaining > 0) {

            user.sendMessage(
                    ChatColor.LIGHT_PURPLE
                            +
                            "Teleportation Matrix activated. "
                            +
                            ChatColor.WHITE
                            +
                            usesRemaining
                            +
                            ChatColor.LIGHT_PURPLE
                            +
                            " use remaining."
            );

        } else {

            user.sendMessage(
                    ChatColor.DARK_PURPLE.toString()
                            +
                            ChatColor.BOLD
                            +
                            "The Teleportation Matrix has been exhausted."
            );
        }

        return true;
    }

    /*
     * ========================================
     * TELEPORT PARTICIPANTS
     * ========================================
     */

    private void teleportParticipants(
            Player matrixBearer
    ) {

        List<Player> participants =
                storyManager.getOnlineParticipants();

        /*
         * Defensive safeguard:
         * Matrix Bearer should always be included.
         */
        if (!participants.contains(
                matrixBearer
        )) {

            participants.add(
                    matrixBearer
            );
        }

        /*
         * IMPORTANT:
         *
         * Every participant moves -1000 X from
         * THEIR OWN current position.
         *
         * This preserves their spacing instead of
         * stacking everybody in one block.
         */
        for (Player player :
                participants) {

            Location destination =
                    player.getLocation()
                            .clone();

            destination.add(
                    X_TELEPORT_DISTANCE,
                    0,
                    0
            );

            /*
             * Preserve exact look direction.
             */
            destination.setYaw(
                    player.getLocation()
                            .getYaw()
            );

            destination.setPitch(
                    player.getLocation()
                            .getPitch()
            );

            player.teleport(
                    destination
            );

            player.setFallDistance(
                    0
            );

            player.sendMessage(
                    ChatColor.DARK_PURPLE
                            +
                            "The Teleportation Matrix tears through space..."
            );
        }
    }

    /*
     * ========================================
     * USES
     * ========================================
     */

    public int getUsesRemaining(
            ItemStack item
    ) {

        if (!isMatrix(
                item
        )) {

            return 0;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return 0;
        }

        Integer uses =
                meta.getPersistentDataContainer()
                        .get(
                                usesKey,
                                PersistentDataType.INTEGER
                        );

        if (uses == null) {

            return MAX_USES;
        }

        return Math.max(
                0,
                uses
        );
    }

    private void setUsesRemaining(
            ItemStack item,
            int uses
    ) {

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return;
        }

        int safeUses =
                Math.max(
                        0,
                        uses
                );

        meta.getPersistentDataContainer()
                .set(
                        usesKey,
                        PersistentDataType.INTEGER,
                        safeUses
                );

        updateLore(
                meta,
                safeUses
        );

        item.setItemMeta(
                meta
        );
    }

    /*
     * ========================================
     * ITEM LORE
     * ========================================
     */

    private void updateLore(
            ItemMeta meta,
            int usesRemaining
    ) {

        List<String> lore =
                new ArrayList<>();

        lore.add(
                ChatColor.GRAY
                        +
                        "A device of unknown origin."
        );

        lore.add(
                ""
        );

        lore.add(
                ChatColor.LIGHT_PURPLE
                        +
                        "Uses remaining: "
                        +
                        ChatColor.WHITE
                        +
                        usesRemaining
                        +
                        "/"
                        +
                        MAX_USES
        );

        lore.add(
                ChatColor.DARK_GRAY
                        +
                        "Right-click to activate."
        );

        meta.setLore(
                lore
        );
    }

    /*
     * ========================================
     * FIVE REAL-WORLD DAY TIMER
     * ========================================
     */

    private void startFiveDayTimer() {

        long now =
                System.currentTimeMillis();

        long unlockAt =
                now
                        +
                        FIVE_DAYS_MILLIS;

        plugin.getConfig()
                .set(
                        CONFIG_FIRST_USE,
                        now
                );

        plugin.getConfig()
                .set(
                        CONFIG_COMPASS_UNLOCK,
                        unlockAt
                );

        plugin.saveConfig();

        plugin.getLogger()
                .info(
                        "Teleportation Matrix first used. "
                                +
                                "Compass 1 unlocks at timestamp "
                                +
                                unlockAt
                );
    }

    public boolean hasMatrixBeenUsed() {

        return plugin.getConfig()
                .getLong(
                        CONFIG_FIRST_USE,
                        0L
                )
                >
                0L;
    }

    public long getFirstUseAt() {

        return plugin.getConfig()
                .getLong(
                        CONFIG_FIRST_USE,
                        0L
                );
    }

    public long getCompassUnlockAt() {

        return plugin.getConfig()
                .getLong(
                        CONFIG_COMPASS_UNLOCK,
                        0L
                );
    }

    public boolean isCompassUnlocked() {

        long unlockAt =
                getCompassUnlockAt();

        return unlockAt > 0
                &&
                System.currentTimeMillis()
                        >=
                        unlockAt;
    }

    /*
     * ========================================
     * TEST / ADMIN RESET
     * ========================================
     *
     * We will expose this with a command later.
     */

    public void resetMatrixStoryState() {

        plugin.getConfig()
                .set(
                        CONFIG_FIRST_USE,
                        null
                );

        plugin.getConfig()
                .set(
                        CONFIG_COMPASS_UNLOCK,
                        null
                );

        plugin.saveConfig();
    }
}