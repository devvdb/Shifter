package org.spud114.shifter.story;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.spud114.shifter.Shifter;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.ArrayList;
import java.util.List;

public class TeleportationMatrixManager
        implements Listener {

    /*
     * ========================================
     * MATRIX RULES
     * ========================================
     */

    private static final int MAX_USES =
            2;

    private static final String CONFIG_DESTINATION_BASE =
            "story.matrix.destinations.";

    private final NamespacedKey destinationSetterKey;

    private static final String CONFIG_UNLOCKED_BY_FIRST_SHIFT =
            "story.matrix.unlocked-by-first-shift";

    private static final String CONFIG_COMPASS_ONE_ISSUED =
            "story.matrix.compass-one-issued";

    private static final String CONFIG_TIMER_REVEALED =
            "story.matrix.timer-revealed";

    /*
     * 5 REAL-WORLD DAYS
     */
    private static final long SEVEN_DAYS_MILLIS =
            7L
                    * 24L
                    * 60L
                    * 60L
                    * 1000L;

    private static final String CONFIG_FIRST_USE =
            "story.matrix.first-use-at";

    private static final String CONFIG_COMPASS_UNLOCK =
            "story.matrix.compass-unlock-at";

    private final Shifter plugin;
    private long countdownTick =
            0L;

    private final ShifterStoryManager storyManager;
    private StoryCompassManager compassManager;

    /*
     * Item tags.
     */
    private final NamespacedKey matrixKey;

    private final NamespacedKey usesKey;

    public boolean isUnlockedByFirstShift() {

        return plugin.getConfig()
                .getBoolean(
                        CONFIG_UNLOCKED_BY_FIRST_SHIFT,
                        false
                );
    }

    public void setCompassManager(
            StoryCompassManager compassManager
    ) {

        this.compassManager =
                compassManager;
    }

    @EventHandler
    public void onDestinationSetterUse(
            PlayerInteractEvent event
    ) {

        if (event.getHand()
                !=
                EquipmentSlot.HAND) {

            return;
        }

        if (event.getAction()
                !=
                Action.RIGHT_CLICK_BLOCK) {

            return;
        }

        ItemStack item =
                event.getItem();

        if (item == null
                ||
                item.getType()
                        !=
                        Material.STICK) {

            return;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return;
        }

        Integer useNumber =
                meta.getPersistentDataContainer()
                        .get(
                                destinationSetterKey,
                                PersistentDataType.INTEGER
                        );

        if (useNumber == null
                ||
                useNumber < 1
                ||
                useNumber > 2) {

            return;
        }

        event.setCancelled(
                true
        );

        if (event.getClickedBlock()
                ==
                null) {

            return;
        }

        /*
         * Put the destination at the CENTER of the block
         * you clicked, standing on top of it.
         */
        Location destination =
                event.getClickedBlock()
                        .getLocation()
                        .add(
                                0.5,
                                1.0,
                                0.5
                        );

        destination.setYaw(
                event.getPlayer()
                        .getLocation()
                        .getYaw()
        );

        destination.setPitch(
                event.getPlayer()
                        .getLocation()
                        .getPitch()
        );

        saveDestination(
                useNumber,
                destination
        );

        event.getPlayer()
                .sendMessage(
                        ChatColor.GREEN
                                +
                                "Matrix destination "
                                +
                                useNumber
                                +
                                " set to "
                                +
                                formatLocation(
                                        destination
                                )
                );

        /*
         * Consume the setup stick after successful use.
         */
        item.setAmount(
                0
        );
    }

    private void saveDestination(
            int useNumber,
            Location location
    ) {

        String base =
                CONFIG_DESTINATION_BASE
                        +
                        useNumber;

        plugin.getConfig()
                .set(
                        base + ".world",
                        location.getWorld()
                                .getName()
                );

        plugin.getConfig()
                .set(
                        base + ".x",
                        location.getX()
                );

        plugin.getConfig()
                .set(
                        base + ".y",
                        location.getY()
                );

        plugin.getConfig()
                .set(
                        base + ".z",
                        location.getZ()
                );

        plugin.getConfig()
                .set(
                        base + ".yaw",
                        location.getYaw()
                );

        plugin.getConfig()
                .set(
                        base + ".pitch",
                        location.getPitch()
                );

        plugin.saveConfig();
    }

    private Location getDestination(
            int useNumber
    ) {

        String base =
                CONFIG_DESTINATION_BASE
                        +
                        useNumber;

        String worldName =
                plugin.getConfig()
                        .getString(
                                base + ".world"
                        );

        if (worldName == null) {
            return null;
        }

        org.bukkit.World world =
                org.bukkit.Bukkit.getWorld(
                        worldName
                );

        if (world == null) {
            return null;
        }

        if (!plugin.getConfig()
                .contains(
                        base + ".x"
                )) {

            return null;
        }

        return new Location(
                world,
                plugin.getConfig()
                        .getDouble(
                                base + ".x"
                        ),
                plugin.getConfig()
                        .getDouble(
                                base + ".y"
                        ),
                plugin.getConfig()
                        .getDouble(
                                base + ".z"
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                base + ".yaw"
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                base + ".pitch"
                        )
        );
    }

    private String formatLocation(
            Location location
    ) {

        return String.format(
                "%.1f, %.1f, %.1f",
                location.getX(),
                location.getY(),
                location.getZ()
        );
    }

    public void onStoryMasterFirstShift() {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        /*
         * Only fire once for the entire storyline.
         */
        if (isUnlockedByFirstShift()) {
            return;
        }

        plugin.getConfig()
                .set(
                        CONFIG_UNLOCKED_BY_FIRST_SHIFT,
                        true
                );

        plugin.saveConfig();

        /*
         * Tell the Matrix Bearer what to do.
         */
        Player matrixBearer =
                storyManager.getOnlineMatrixBearer();

        if (matrixBearer != null
                &&
                matrixBearer.isOnline()) {

            matrixBearer.sendTitle(
                    ChatColor.RED.toString()
                            +
                            ChatColor.BOLD
                            +
                            "USE THE MATRIX",
                    ChatColor.GOLD.toString()
                            +
                            ChatColor.BOLD
                            +
                            "TO ESCAPE!!",
                    10,
                    80,
                    20
            );

            matrixBearer.sendMessage(
                    ChatColor.RED.toString()
                            +
                            ChatColor.BOLD
                            +
                            "USE THE MATRIX TO ESCAPE!!"
            );

            matrixBearer.playSound(
                    matrixBearer.getLocation(),
                    org.bukkit.Sound.BLOCK_BEACON_ACTIVATE,
                    2.0f,
                    0.7f
            );
        }

        plugin.getLogger()
                .info(
                        "Story Master shifted for the first time. "
                                +
                                "Teleportation Matrix unlocked."
                );
    }

    public TeleportationMatrixManager(
            Shifter plugin,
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

        this.destinationSetterKey =
                new NamespacedKey(
                        plugin,
                        "matrix_destination_setter"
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

    public ItemStack createDestinationSetter(
            int useNumber
    ) {

        if (useNumber < 1
                ||
                useNumber > 2) {

            return null;
        }

        ItemStack item =
                new ItemStack(
                        Material.STICK
                );

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return item;
        }

        meta.setDisplayName(
                ChatColor.AQUA.toString()
                        +
                        ChatColor.BOLD
                        +
                        "Matrix Destination Setter "
                        +
                        useNumber
        );

        meta.getPersistentDataContainer()
                .set(
                        destinationSetterKey,
                        PersistentDataType.INTEGER,
                        useNumber
                );

        List<String> lore =
                new ArrayList<>();

        lore.add(
                ChatColor.GRAY
                        +
                        "Right-click a block to set"
        );

        lore.add(
                ChatColor.GRAY
                        +
                        "Matrix destination "
                        +
                        useNumber
                        +
                        "."
        );

        meta.setLore(
                lore
        );

        item.setItemMeta(
                meta
        );

        return item;
    }

    public void giveDestinationSetter(
            Player player,
            int useNumber
    ) {

        ItemStack setter =
                createDestinationSetter(
                        useNumber
                );

        if (setter == null) {
            return;
        }

        player.getInventory()
                .addItem(
                        setter
                );

        player.sendMessage(
                ChatColor.AQUA
                        +
                        "Right-click the center block for Matrix destination "
                        +
                        useNumber
                        +
                        "."
        );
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

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            matrix,
                            player,
                            "teleportation_matrix"
                    );
        }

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
        if (!plugin.getStoryArcManager().isArcOne()) return false;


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

        /*
         * ========================================
         * STORY MASTER MUST SHIFT FIRST
         * ========================================
         */

        if (!isUnlockedByFirstShift()) {

            user.sendMessage(
                    ChatColor.DARK_PURPLE.toString()
                            +
                            ChatColor.BOLD
                            +
                            "The Teleportation Matrix is dormant."
            );

            user.sendMessage(
                    ChatColor.GRAY
                            +
                            "Something must awaken it first."
            );

            return true;
        }

        int usesRemaining =
                getUsesRemaining(
                        item
                );

        int useNumber =
                MAX_USES
                        -
                        usesRemaining
                        +
                        1;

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
        boolean firstActivation =
                !hasMatrixBeenUsed();

        if (firstActivation) {

            startFiveDayTimer();
        }

        /*
         * Teleport Matrix Bearer + all Survivors.
         *
         * Story Master is excluded by
         * storyManager.getOnlineParticipants().
         */
        boolean teleported =
                teleportParticipants(
                        user,
                        useNumber
                );

        if (!teleported) {

            /*
             * Destination wasn't configured.
             *
             * DO NOT consume a Matrix charge.
             */
            return true;
        }

        /*
         * ========================================
         * FIRST MATRIX USE -> COMPASS 1
         * ========================================
         */

        if (firstActivation) {

            issueFirstStoryCompass();
        }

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

    private void issueFirstStoryCompass() {

        /*
         * Persistent duplicate protection.
         */
        if (plugin.getConfig()
                .getBoolean(
                        CONFIG_COMPASS_ONE_ISSUED,
                        false
                )) {

            return;
        }

        /*
         * Mark it before issuing.
         *
         * StoryCompassManager will preserve the pending
         * stage if no Survivor happens to be online.
         */
        plugin.getConfig()
                .set(
                        CONFIG_COMPASS_ONE_ISSUED,
                        true
                );

        plugin.saveConfig();

        if (compassManager != null) {

            compassManager.issueStoryCompass(
                    1
            );
        }
    }

    /*
     * ========================================
     * TELEPORT PARTICIPANTS
     * ========================================
     */

    private boolean teleportParticipants(
            Player matrixBearer,
            int useNumber
    ) {

        Location destination =
                getDestination(
                        useNumber
                );

        if (destination == null) {

            matrixBearer.sendMessage(
                    ChatColor.RED
                            +
                            "Matrix destination "
                            +
                            useNumber
                            +
                            " has not been configured yet."
            );

            return false;
        }

        List<Player> participants =
                storyManager.getOnlineParticipants();

        if (!participants.contains(
                matrixBearer
        )) {

            participants.add(
                    matrixBearer
            );
        }

        /*
         * Everyone goes around the configured center,
         * rather than occupying exactly the same block.
         */
        double spacing =
                1.75;

        int count =
                participants.size();

        for (int i = 0;
             i < count;
             i++) {

            Player player =
                    participants.get(
                            i
                    );

            double angle =
                    count <= 1
                            ?
                            0.0
                            :
                            (
                                    Math.PI
                                            *
                                            2.0
                                            *
                                            i
                            )
                                    /
                                    count;

            Location playerDestination =
                    destination.clone();

            if (count > 1) {

                playerDestination.add(
                        Math.cos(
                                angle
                        )
                                *
                                spacing,
                        0,
                        Math.sin(
                                angle
                        )
                                *
                                spacing
                );
            }

            player.teleport(
                    playerDestination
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

        return true;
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
                        SEVEN_DAYS_MILLIS;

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

    public void tickCountdown() {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        countdownTick++;

        /*
         * Action bar only needs refreshing once per second.
         */
        if (countdownTick % 20L != 0L) {
            return;
        }

        if (!hasMatrixBeenUsed()) {
            return;
        }

        long unlockAt =
                getCompassUnlockAt();

        if (unlockAt <= 0L) {
            return;
        }

        long remaining =
                unlockAt
                        -
                        System.currentTimeMillis();

        String text;

        if (remaining <= 0L) {

            text =
                    ChatColor.DARK_RED.toString()
                            +
                            ChatColor.BOLD
                            +
                            "MATRIX TIMER COMPLETE";

        } else {

            long totalSeconds =
                    remaining / 1000L;

            long days =
                    totalSeconds / 86_400L;

            long hours =
                    (totalSeconds % 86_400L)
                            /
                            3_600L;

            long minutes =
                    (totalSeconds % 3_600L)
                            /
                            60L;

            long seconds =
                    totalSeconds % 60L;

            text =
                    ChatColor.DARK_PURPLE.toString()
                            +
                            ChatColor.BOLD
                            +
                            "MATRIX: "
                            +
                            ChatColor.LIGHT_PURPLE
                            +
                            String.format(
                                    "%dd %02dh %02dm %02ds",
                                    days,
                                    hours,
                                    minutes,
                                    seconds
                            );
        }

        /*
         * ========================================
         * BEFORE SHRINE 4
         * ========================================
         *
         * Only the Matrix Bearer can see the timer.
         */
        if (!isTimerRevealed()) {

            Player matrixBearer =
                    storyManager.getOnlineMatrixBearer();

            if (matrixBearer != null
                    &&
                    matrixBearer.isOnline()) {

                sendCountdown(
                        matrixBearer,
                        text
                );
            }

            return;
        }

        /*
         * ========================================
         * AFTER SHRINE 4
         * ========================================
         *
         * Everybody participating in the story sees it,
         * except the Story Master.
         */
        for (Player player :
                storyManager.getOnlineParticipants()) {

            if (storyManager.isStoryMaster(
                    player
            )) {

                continue;
            }

            sendCountdown(
                    player,
                    text
            );
        }
    }

    private void sendCountdown(
            Player player,
            String text
    ) {

        player.spigot()
                .sendMessage(
                        net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                        net.md_5.bungee.api.chat.TextComponent.fromLegacyText(
                                text
                        )
                );
    }

    public boolean isTimerRevealed() {

        return plugin.getConfig()
                .getBoolean(
                        CONFIG_TIMER_REVEALED,
                        false
                );
    }

    public void revealTimerToEveryone() {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        if (isTimerRevealed()) {
            return;
        }

        plugin.getConfig()
                .set(
                        CONFIG_TIMER_REVEALED,
                        true
                );

        plugin.saveConfig();

        for (Player player :
                storyManager.getOnlineParticipants()) {

            if (storyManager.isStoryMaster(
                    player
            )) {

                continue;
            }

            player.playSound(
                    player.getLocation(),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    1.5f,
                    1.0f
            );

            player.sendMessage(
                    ChatColor.DARK_PURPLE.toString()
                            +
                            ChatColor.BOLD
                            +
                            "The Matrix countdown has been revealed."
            );
        }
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

        plugin.getConfig()
                .set(
                        CONFIG_UNLOCKED_BY_FIRST_SHIFT,
                        false
                );

        plugin.getConfig()
                .set(
                        CONFIG_COMPASS_ONE_ISSUED,
                        false
                );

        plugin.getConfig()
                .set(
                        "story.matrix.timer-revealed",
                        false
                );

        plugin.saveConfig();
    }
}
