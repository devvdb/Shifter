package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.event.player.PlayerResourcePackStatusEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class StoryIntroManager
        implements Listener {

    /*
     * ========================================
     * CONFIG
     * ========================================
     */

    private static final String CONFIG_SEEN_BASE =
            "story.intro.seen";

    /*
     * Two configurable first-spawn locations.
     */
    private static final String CONFIG_SPAWN_BASE =
            "story.intro.spawns";

    /*
     * Persisted random assignment for the CURRENT story run.
     * resetstory clears this so everyone receives a fresh
     * 50/50 assignment when their intro completes again.
     */
    private static final String CONFIG_SPAWN_ASSIGNMENT_BASE =
            "story.intro.spawn-assignments";

    /*
     * ========================================
     * TIMING
     * ========================================
     *
     * 4 captions, about 3 seconds each.
     */

    /*
     * Java players receive TWO resource packs on join.
     *
     * The intro must not begin until BOTH unique pack IDs
     * report SUCCESSFULLY_LOADED.
     */
    private static final int EXPECTED_RESOURCE_PACK_COUNT =
            2;

    /*
     * Small pause after the second pack is actually applied.
     * This gives the client time to finish the resource reload
     * before the first caption appears.
     */
    private static final int POST_PACK_LOAD_DELAY_TICKS =
            20;

    private static final int INTRO_START_DELAY_TICKS =
            10;

    private static final int CAPTION_STAY_TICKS =
            48;

    private static final int CAPTION_GAP_TICKS =
            12;

    private static final int CAPTION_TOTAL_TICKS =
            CAPTION_STAY_TICKS
                    +
                    CAPTION_GAP_TICKS;

    private static final int FINAL_HOLD_TICKS =
            20;

    /*
     * ========================================
     * CAPTIONS
     * ========================================
     *
     * Exact requested wording.
     */

    private static final List<String> CAPTIONS =
            List.of(
                    "How long you have been in solitude..",
                    "The world you knew is gone.",
                    "Arise, Survivor.",
                    "It is time to act."
            );

    /*
     * ========================================
     * MANAGERS / STATE
     * ========================================
     */

    private final Shifter plugin;

    private final ShifterStoryManager storyManager;

    private final NamespacedKey spawnSetterKey;

    private final Map<UUID, IntroSession> sessions =
            new HashMap<>();

    /*
     * Player -> unique resource-pack IDs that have reported
     * SUCCESSFULLY_LOADED during the current join.
     *
     * We track IDs instead of simply counting events because
     * one pack may emit more than one status transition.
     */
    private final Map<UUID, Set<UUID>> loadedResourcePacks =
            new HashMap<>();

    /*
     * Players who need the intro but are still waiting for
     * their two Java resource packs.
     */
    private final Set<UUID> waitingForResourcePacks =
            new HashSet<>();

    /*
     * resetstory can place everyone into the black intro state
     * without allowing the captions to begin yet.
     *
     * /shift debug intro releases all current sessions on the
     * same server tick so everybody sees the captions together.
     */
    private boolean introHeld;

    private static final class IntroSession {

        private final UUID playerId;

        private final Location originalLocation;

        private final GameMode originalGameMode;

        private final boolean originalAllowFlight;

        private final boolean originalFlying;

        private final boolean originalInvulnerable;

        private final boolean originalGravity;

        private final PotionEffect previousBlindness;

        private final PotionEffect previousDarkness;

        private final long originalPlayerTime;

        private final boolean originalPlayerTimeRelative;

        private int ticks;

        private int lastCaption =
                -1;

        private IntroSession(
                Player player
        ) {

            this.playerId =
                    player.getUniqueId();

            this.originalLocation =
                    player.getLocation()
                            .clone();

            this.originalGameMode =
                    player.getGameMode();

            this.originalAllowFlight =
                    player.getAllowFlight();

            this.originalFlying =
                    player.isFlying();

            this.originalInvulnerable =
                    player.isInvulnerable();

            this.originalGravity =
                    player.hasGravity();

            this.previousBlindness =
                    player.getPotionEffect(
                            PotionEffectType.BLINDNESS
                    );

            this.previousDarkness =
                    player.getPotionEffect(
                            PotionEffectType.DARKNESS
                    );

            this.originalPlayerTime =
                    player.getPlayerTime();

            this.originalPlayerTimeRelative =
                    player.isPlayerTimeRelative();
        }
    }

    /*
     * ========================================
     * CONSTRUCTOR
     * ========================================
     */

    public StoryIntroManager(
            Shifter plugin,
            ShifterStoryManager storyManager
    ) {

        this.plugin =
                plugin;

        this.storyManager =
                storyManager;

        this.spawnSetterKey =
                new NamespacedKey(
                        plugin,
                        "story_spawn_setter"
                );
    }


    /*
     * ========================================
     * STORY SPAWN SETTER ITEMS
     * ========================================
     */

    public ItemStack createSpawnSetter(
            int spawnNumber
    ) {

        if (spawnNumber < 1
                ||
                spawnNumber > 2) {

            throw new IllegalArgumentException(
                    "Story spawn number must be 1 or 2."
            );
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
                "§6§lStory Spawn "
                        +
                        spawnNumber
                        +
                        " Setter"
        );

        meta.setLore(
                List.of(
                        "§7Right-click the block where",
                        "§7Story Spawn "
                                +
                                spawnNumber
                                +
                                " should place players.",
                        "",
                        "§eThe player will spawn one block",
                        "§eabove the block you click."
                )
        );

        meta.getPersistentDataContainer()
                .set(
                        spawnSetterKey,
                        PersistentDataType.INTEGER,
                        spawnNumber
                );

        item.setItemMeta(
                meta
        );

        return item;
    }

    public void giveSpawnSetter(
            Player player,
            int spawnNumber
    ) {

        if (player == null) {
            return;
        }

        var leftovers =
                player.getInventory()
                        .addItem(
                                createSpawnSetter(
                                        spawnNumber
                                )
                        );

        for (ItemStack leftover :
                leftovers.values()) {

            player.getWorld()
                    .dropItemNaturally(
                            player.getLocation(),
                            leftover
                    );
        }
    }

    private Integer getSpawnSetterNumber(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.STICK) {

            return null;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return null;
        }

        return meta.getPersistentDataContainer()
                .get(
                        spawnSetterKey,
                        PersistentDataType.INTEGER
                );
    }

    private void saveStorySpawn(
            int spawnNumber,
            Location location
    ) {

        String base =
                CONFIG_SPAWN_BASE
                        +
                        "."
                        +
                        spawnNumber;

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
                        (double) location.getYaw()
                );

        plugin.getConfig()
                .set(
                        base + ".pitch",
                        (double) location.getPitch()
                );

        plugin.saveConfig();
    }

    public Location getStorySpawn(
            int spawnNumber
    ) {

        if (spawnNumber < 1
                ||
                spawnNumber > 2) {

            return null;
        }

        String base =
                CONFIG_SPAWN_BASE
                        +
                        "."
                        +
                        spawnNumber;

        String worldName =
                plugin.getConfig()
                        .getString(
                                base + ".world"
                        );

        if (worldName == null) {
            return null;
        }

        World world =
                Bukkit.getWorld(
                        worldName
                );

        if (world == null) {
            return null;
        }

        if (!plugin.getConfig()
                .contains(
                        base + ".x"
                )
                ||
                !plugin.getConfig()
                        .contains(
                                base + ".y"
                        )
                ||
                !plugin.getConfig()
                        .contains(
                                base + ".z"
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
                                base + ".yaw",
                                0.0
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                base + ".pitch",
                                0.0
                        )
        );
    }

    /*
     * ========================================
     * RANDOM STORY SPAWN ASSIGNMENT
     * ========================================
     */

    private int chooseAndPersistSpawn(
            Player player
    ) {

        String path =
                spawnAssignmentPath(
                        player
                );

        int existing =
                plugin.getConfig()
                        .getInt(
                                path,
                                0
                        );

        if (existing == 1
                ||
                existing == 2) {

            return existing;
        }

        Location spawnOne =
                getStorySpawn(
                        1
                );

        Location spawnTwo =
                getStorySpawn(
                        2
                );

        int selected;

        if (spawnOne != null
                &&
                spawnTwo != null) {

            selected =
                    ThreadLocalRandom.current()
                            .nextBoolean()
                            ?
                            1
                            :
                            2;

        } else if (spawnOne != null) {

            selected =
                    1;

        } else if (spawnTwo != null) {

            selected =
                    2;

        } else {

            selected =
                    0;
        }

        if (selected != 0) {

            plugin.getConfig()
                    .set(
                            path,
                            selected
                    );

            plugin.saveConfig();
        }

        return selected;
    }

    private Location getAssignedStorySpawn(
            Player player
    ) {

        int selected =
                chooseAndPersistSpawn(
                        player
                );

        Location spawn =
                getStorySpawn(
                        selected
                );

        if (spawn != null) {
            return spawn.clone();
        }

        /*
         * Safe fallback until both sticks have been used.
         */
        return player.getWorld()
                .getSpawnLocation()
                .clone()
                .add(
                        0.5,
                        0.0,
                        0.5
                );
    }

    private void applyAssignedSpawn(
            Player player
    ) {

        Location spawn =
                getAssignedStorySpawn(
                        player
                );

        /*
         * This controls later death respawns too.
         */
        player.setRespawnLocation(
                spawn,
                true
        );
    }

    private String spawnAssignmentPath(
            Player player
    ) {

        return CONFIG_SPAWN_ASSIGNMENT_BASE
                +
                "."
                +
                player.getUniqueId();
    }

    /*
     * ========================================
     * JOIN
     * ========================================
     */

    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        Player player =
                event.getPlayer();

        /*
         * Story Master is intentionally NOT excluded.
         * Every account gets the intro the first time,
         * including mrSpud114_.
         */
        if (hasSeenIntro(
                player
        )) {

            return;
        }

        UUID playerId =
                player.getUniqueId();

        waitingForResourcePacks.add(
                playerId
        );

        loadedResourcePacks.computeIfAbsent(
                playerId,
                ignored -> new HashSet<>()
        );

        /*
         * Do NOT start the intro here.
         *
         * Java is still downloading/applying two resource
         * packs. PlayerResourcePackStatusEvent will start the
         * intro only after both unique pack IDs report
         * SUCCESSFULLY_LOADED.
         */
    }

    @EventHandler
    public void onResourcePackStatus(
            PlayerResourcePackStatusEvent event
    ) {

        Player player =
                event.getPlayer();

        if (hasSeenIntro(
                player
        )) {

            return;
        }

        UUID playerId =
                player.getUniqueId();

        /*
         * This can safely run even if a resource-pack event
         * arrives immediately around the join boundary.
         */
        Set<UUID> loaded =
                loadedResourcePacks.computeIfAbsent(
                        playerId,
                        ignored -> new HashSet<>()
                );

        if (event.getStatus()
                ==
                PlayerResourcePackStatusEvent.Status.SUCCESSFULLY_LOADED) {

            loaded.add(
                    event.getID()
            );

            plugin.getLogger()
                    .info(
                            "Intro pack progress for "
                                    +
                                    player.getName()
                                    +
                                    ": "
                                    +
                                    loaded.size()
                                    +
                                    "/"
                                    +
                                    EXPECTED_RESOURCE_PACK_COUNT
                    );

            if (loaded.size()
                    >=
                    EXPECTED_RESOURCE_PACK_COUNT) {

                waitingForResourcePacks.remove(
                        playerId
                );

                loadedResourcePacks.remove(
                        playerId
                );

                Bukkit.getScheduler()
                        .runTaskLater(
                                plugin,
                                () -> {

                                    if (!player.isOnline()) {
                                        return;
                                    }

                                    if (hasSeenIntro(
                                            player
                                    )) {
                                        return;
                                    }

                                    startIntro(
                                            player
                                    );
                                },
                                POST_PACK_LOAD_DELAY_TICKS
                        );
            }

            return;
        }

        /*
         * We deliberately do not begin the intro on DOWNLOADED.
         * SUCCESSFULLY_LOADED means the pack has actually been
         * applied on the client.
         */
        switch (event.getStatus()) {

            case DECLINED,
                 FAILED_DOWNLOAD,
                 FAILED_RELOAD,
                 INVALID_URL,
                 DISCARDED ->

                    plugin.getLogger()
                            .warning(
                                    "Resource pack "
                                            +
                                            event.getID()
                                            +
                                            " did not load for "
                                            +
                                            player.getName()
                                            +
                                            ": "
                                            +
                                            event.getStatus()
                                            +
                                            ". Story intro remains waiting."
                            );

            default -> {
                /*
                 * ACCEPTED / DOWNLOADED:
                 * keep waiting for SUCCESSFULLY_LOADED.
                 */
            }
        }
    }

    /*
     * ========================================
     * START
     * ========================================
     */

    public void startIntro(
            Player player
    ) {

        if (player == null
                ||
                !player.isOnline()) {

            return;
        }

        /*
         * Restart cleanly if an intro is already active.
         */
        if (isInIntro(
                player
        )) {

            cancelSessionWithoutMarkingSeen(
                    player
            );
        }

        IntroSession session =
                new IntroSession(
                        player
                );

        sessions.put(
                player.getUniqueId(),
                session
        );

        /*
         * ========================================
         * BLACK VOID STATE
         * ========================================
         *
         * We do not need a separate world.
         *
         * The player is moved high above the actual world,
         * frozen, hidden, blinded, darkened, invulnerable,
         * and prevented from interacting.
         */

        Location voidLocation =
                createIntroLocation(
                        player
                );

        player.teleport(
                voidLocation
        );

        player.setVelocity(
                new org.bukkit.util.Vector(
                        0,
                        0,
                        0
                )
        );

        player.setFallDistance(
                0
        );

        player.setGravity(
                false
        );

        player.setInvulnerable(
                true
        );

        player.setAllowFlight(
                true
        );

        player.setFlying(
                true
        );

        /*
         * Adventure mode prevents accidental world edits,
         * while our listeners also hard-cancel interaction.
         */
        player.setGameMode(
                GameMode.ADVENTURE
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.BLINDNESS,
                        20 * 60 * 10,
                        10,
                        false,
                        false,
                        false
                )
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.DARKNESS,
                        20 * 60 * 10,
                        10,
                        false,
                        false,
                        false
                )
        );

        /*
         * Per-player midnight helps make any tiny client-side
         * transition around the Darkness effect less visible.
         */
        player.setPlayerTime(
                18000L,
                false
        );

        /*
         * Clear any title left by another system.
         */
        player.resetTitle();

        refreshVisibility();

        player.playSound(
                player.getLocation(),
                Sound.ENTITY_WARDEN_HEARTBEAT,
                0.45f,
                0.45f
        );
    }

    private Location createIntroLocation(
            Player player
    ) {

        World world =
                player.getWorld();

        /*
         * Stay in the same world to avoid managing a second
         * world, but move well above normal play.
         */
        double y =
                Math.min(
                        world.getMaxHeight() - 8.0,
                        312.0
                );

        return new Location(
                world,
                player.getLocation()
                        .getX(),
                y,
                player.getLocation()
                        .getZ(),
                0.0f,
                0.0f
        );
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick() {

        if (sessions.isEmpty()) {
            return;
        }

        List<UUID> finished =
                new ArrayList<>();

        for (IntroSession session :
                new ArrayList<>(
                        sessions.values()
                )) {

            Player player =
                    Bukkit.getPlayer(
                            session.playerId
                    );

            if (player == null
                    ||
                    !player.isOnline()) {

                sessions.remove(
                        session.playerId
                );

                continue;
            }

            /*
             * Keep every held intro completely synchronized.
             *
             * While resetstory is holding the opening, nobody's
             * intro clock advances and no caption is shown.
             */
            if (!introHeld) {

                session.ticks++;
            }

            /*
             * Keep player absolutely stationary.
             */
            player.setVelocity(
                    new org.bukkit.util.Vector(
                            0,
                            0,
                            0
                    )
            );

            player.setFallDistance(
                    0
            );

            if (introHeld) {

                continue;
            }

            int captionIndex =
                    session.ticks
                            /
                            CAPTION_TOTAL_TICKS;

            if (captionIndex
                    <
                    CAPTIONS.size()
                    &&
                    captionIndex
                            !=
                            session.lastCaption) {

                session.lastCaption =
                        captionIndex;

                showCaption(
                        player,
                        CAPTIONS.get(
                                captionIndex
                        ),
                        captionIndex
                );
            }

            int totalIntroTicks =
                    CAPTIONS.size()
                            *
                            CAPTION_TOTAL_TICKS
                            +
                            FINAL_HOLD_TICKS;

            if (session.ticks
                    >=
                    totalIntroTicks) {

                finished.add(
                        session.playerId
                );
            }
        }

        for (UUID playerId :
                finished) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                finishIntro(
                        player
                );
            }
        }
    }

    private void showCaption(
            Player player,
            String caption,
            int index
    ) {

        player.sendTitle(
                "§f" + caption,
                "",
                8,
                CAPTION_STAY_TICKS,
                8
        );

        /*
         * Small audio progression, still restrained enough
         * for the black-screen opening.
         */
        if (index == 0) {

            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WARDEN_HEARTBEAT,
                    0.55f,
                    0.45f
            );

        } else if (index == 2) {

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_RESPAWN_ANCHOR_CHARGE,
                    0.55f,
                    0.60f
            );

        } else if (index == 3) {

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_BEACON_ACTIVATE,
                    0.55f,
                    0.75f
            );
        }
    }

    /*
     * ========================================
     * FINISH
     * ========================================
     */

    private void finishIntro(
            Player player
    ) {

        IntroSession session =
                sessions.remove(
                        player.getUniqueId()
                );

        if (session == null) {
            return;
        }

        markIntroSeen(
                player
        );

        restorePlayerState(
                player,
                session
        );

        /*
         * Select this player's Story Spawn 1 or 2.
         *
         * The same selected point becomes their actual
         * respawn location for the current story run.
         */
        Location spawn;

        /*
         * Before the Matrix is ever used, use the original
         * random Story Spawn 1 / Story Spawn 2 assignment.
         *
         * After the first Matrix use, even a brand-new player
         * finishing the intro joins near the current Survivors
         * instead of being sent back to the old opening spawn.
         */
        if (plugin.getRallyManager()
                !=
                null
                &&
                plugin.getRallyManager()
                        .isRallyModeActive()) {

            spawn =
                    plugin.getRallyManager()
                            .getRallyLocation(
                                    player
                            );

        } else {

            spawn =
                    getAssignedStorySpawn(
                            player
                    );
        }

        if (spawn == null) {

            spawn =
                    getAssignedStorySpawn(
                            player
                    );
        }

        player.setRespawnLocation(
                spawn,
                true
        );

        player.teleport(
                spawn
        );

        player.setVelocity(
                new org.bukkit.util.Vector(
                        0,
                        0,
                        0
                )
        );

        player.setFallDistance(
                0
        );

        player.resetTitle();

        refreshVisibility();

        player.getWorld()
                .spawnParticle(
                        Particle.SCULK_SOUL,
                        player.getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        12,
                        0.5,
                        0.8,
                        0.5,
                        0.02
                );
    }

    private void restorePlayerState(
            Player player,
            IntroSession session
    ) {

        player.removePotionEffect(
                PotionEffectType.BLINDNESS
        );

        player.removePotionEffect(
                PotionEffectType.DARKNESS
        );

        if (session.previousBlindness
                !=
                null) {

            player.addPotionEffect(
                    session.previousBlindness
            );
        }

        if (session.previousDarkness
                !=
                null) {

            player.addPotionEffect(
                    session.previousDarkness
            );
        }

        player.setInvulnerable(
                session.originalInvulnerable
        );

        player.setGravity(
                session.originalGravity
        );

        player.setGameMode(
                session.originalGameMode
        );

        player.setAllowFlight(
                session.originalAllowFlight
        );

        if (session.originalAllowFlight) {

            player.setFlying(
                    session.originalFlying
            );

        } else {

            player.setFlying(
                    false
            );
        }

        if (session.originalPlayerTimeRelative) {

            player.resetPlayerTime();

        } else {

            player.setPlayerTime(
                    session.originalPlayerTime,
                    false
            );
        }
    }

    /*
     * ========================================
     * HELD / SYNCHRONIZED INTRO
     * ========================================
     */

    /**
     * Used by /shift debug resetstory.
     *
     * Clears intro progression, immediately places every online
     * player into the black intro state, but does NOT advance the
     * captions until releaseHeldIntro() is called.
     */
    public void resetAllIntrosHeld() {

        introHeld =
                true;

        /*
         * Clear seen state and current-run random spawn
         * assignments, but preserve the configured Spawn 1/2
         * locations themselves.
         */
        plugin.getConfig()
                .set(
                        CONFIG_SEEN_BASE,
                        null
                );

        plugin.getConfig()
                .set(
                        CONFIG_SPAWN_ASSIGNMENT_BASE,
                        null
                );

        plugin.saveConfig();

        waitingForResourcePacks.clear();
        loadedResourcePacks.clear();

        /*
         * Tear down an existing intro cleanly first.
         */
        for (UUID playerId :
                new ArrayList<>(
                        sessions.keySet()
                )) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                cancelSessionWithoutMarkingSeen(
                        player
                );

            } else {

                sessions.remove(
                        playerId
                );
            }
        }

        /*
         * Everybody enters black immediately. Because introHeld
         * is true, tick() freezes them here without showing the
         * first caption.
         */
        for (Player player :
                Bukkit.getOnlinePlayers()) {

            startIntro(
                    player
            );

            IntroSession session =
                    sessions.get(
                            player.getUniqueId()
                    );

            if (session != null) {

                session.ticks =
                        0;

                session.lastCaption =
                        -1;
            }
        }
    }

    /**
     * Releases every currently-held intro on the same server tick.
     *
     * All active sessions are reset to tick zero before release,
     * guaranteeing the first caption appears together.
     */
    public boolean releaseHeldIntro() {

        if (!introHeld) {

            return false;
        }

        for (IntroSession session :
                sessions.values()) {

            session.ticks =
                    0;

            session.lastCaption =
                    -1;
        }

        introHeld =
                false;

        return true;
    }

    public boolean isIntroHeld() {

        return introHeld;
    }

    /*
     * ========================================
     * RESET STORY INTRO
     * ========================================
     */

    public void resetAllIntros(
            boolean replayOnlineNow
    ) {

        introHeld =
                false;

        /*
         * Clearing this section means every non-Story-Master
         * account is considered unseen again.
         */
        plugin.getConfig()
                .set(
                        CONFIG_SEEN_BASE,
                        null
                );

        /*
         * A new story run gets a fresh random Spawn 1/2
         * assignment for every player.
         *
         * The configured spawn LOCATIONS themselves are
         * preserved.
         */
        plugin.getConfig()
                .set(
                        CONFIG_SPAWN_ASSIGNMENT_BASE,
                        null
                );

        plugin.saveConfig();

        /*
         * resetstory is an in-session replay. The packs are
         * already loaded, so do NOT wait for resource-pack
         * events again.
         */
        waitingForResourcePacks.clear();
        loadedResourcePacks.clear();

        /*
         * Stop any currently-running intro first.
         */
        for (UUID playerId :
                new ArrayList<>(
                        sessions.keySet()
                )) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                cancelSessionWithoutMarkingSeen(
                        player
                );

            } else {

                sessions.remove(
                        playerId
                );
            }
        }

        if (!replayOnlineNow) {
            return;
        }

        /*
         * EVERY current online player immediately sees the
         * opening again, including the Story Master.
         */
        for (Player player :
                Bukkit.getOnlinePlayers()) {

            Bukkit.getScheduler()
                    .runTaskLater(
                            plugin,
                            () -> {

                                if (player.isOnline()) {

                                    startIntro(
                                            player
                                    );
                                }
                            },
                            2L
                    );
        }
    }

    /*
     * ========================================
     * CANCEL / SHUTDOWN
     * ========================================
     */

    private void cancelSessionWithoutMarkingSeen(
            Player player
    ) {

        IntroSession session =
                sessions.remove(
                        player.getUniqueId()
                );

        if (session == null) {
            return;
        }

        restorePlayerState(
                player,
                session
        );

        /*
         * If resetstory interrupts an existing intro,
         * return the player to their Story Spawn before the
         * fresh intro begins.
         */
        Location spawn =
                getAssignedStorySpawn(
                        player
                );

        player.setRespawnLocation(
                spawn,
                true
        );

        player.teleport(
                spawn
        );

        player.resetTitle();

        refreshVisibility();
    }

    public void shutdown() {

        for (UUID playerId :
                new ArrayList<>(
                        sessions.keySet()
                )) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                cancelSessionWithoutMarkingSeen(
                        player
                );
            }
        }

        sessions.clear();

        waitingForResourcePacks.clear();

        loadedResourcePacks.clear();

        /*
         * Make sure nobody remains hidden because of a
         * server/plugin shutdown.
         */
        for (Player viewer :
                Bukkit.getOnlinePlayers()) {

            for (Player target :
                    Bukkit.getOnlinePlayers()) {

                if (viewer.equals(
                        target
                )) {
                    continue;
                }

                viewer.showPlayer(
                        plugin,
                        target
                );
            }
        }
    }

    /*
     * ========================================
     * PERSISTENCE
     * ========================================
     */

    public boolean hasSeenIntro(
            Player player
    ) {

        return plugin.getConfig()
                .getBoolean(
                        seenPath(
                                player
                        ),
                        false
                );
    }

    private void markIntroSeen(
            Player player
    ) {

        plugin.getConfig()
                .set(
                        seenPath(
                                player
                        ),
                        true
                );

        plugin.saveConfig();
    }

    private String seenPath(
            Player player
    ) {

        return CONFIG_SEEN_BASE
                +
                "."
                +
                player.getUniqueId();
    }

    /*
     * ========================================
     * VISIBILITY
     * ========================================
     */

    private void refreshVisibility() {

        for (Player viewer :
                Bukkit.getOnlinePlayers()) {

            for (Player target :
                    Bukkit.getOnlinePlayers()) {

                if (viewer.equals(
                        target
                )) {
                    continue;
                }

                boolean viewerInIntro =
                        isInIntro(
                                viewer
                        );

                boolean targetInIntro =
                        isInIntro(
                                target
                        );

                if (viewerInIntro
                        ||
                        targetInIntro) {

                    viewer.hidePlayer(
                            plugin,
                            target
                    );

                } else {

                    viewer.showPlayer(
                            plugin,
                            target
                    );
                }
            }
        }
    }

    public boolean isInIntro(
            Player player
    ) {

        return player != null
                &&
                sessions.containsKey(
                        player.getUniqueId()
                );
    }

    /*
     * ========================================
     * INTRO LOCKS
     * ========================================
     */

    @EventHandler
    public void onMove(
            PlayerMoveEvent event
    ) {

        if (!isInIntro(
                event.getPlayer()
        )) {

            return;
        }

        if (event.getTo() == null) {
            return;
        }

        /*
         * Allow camera rotation, but no position movement.
         */
        if (event.getFrom()
                .getX()
                ==
                event.getTo()
                        .getX()
                &&
                event.getFrom()
                        .getY()
                        ==
                        event.getTo()
                                .getY()
                &&
                event.getFrom()
                        .getZ()
                        ==
                        event.getTo()
                                .getZ()) {

            return;
        }

        Location locked =
                event.getFrom()
                        .clone();

        locked.setYaw(
                event.getTo()
                        .getYaw()
        );

        locked.setPitch(
                event.getTo()
                        .getPitch()
        );

        event.setTo(
                locked
        );
    }

    @EventHandler
    public void onDamage(
            EntityDamageEvent event
    ) {

        if (!(event.getEntity()
                instanceof Player player)) {

            return;
        }

        if (isInIntro(
                player
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onInteract(
            PlayerInteractEvent event
    ) {

        /*
         * ========================================
         * STORY SPAWN SETTER
         * ========================================
         */

        if (event.getHand()
                ==
                EquipmentSlot.HAND
                &&
                event.getAction()
                        ==
                        org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {

            Integer spawnNumber =
                    getSpawnSetterNumber(
                            event.getItem()
                    );

            if (spawnNumber != null
                    &&
                    event.getClickedBlock() != null) {

                event.setCancelled(
                        true
                );

                Player player =
                        event.getPlayer();

                Location spawn =
                        event.getClickedBlock()
                                .getLocation()
                                .add(
                                        0.5,
                                        1.0,
                                        0.5
                                );

                /*
                 * Face the same direction the setter was
                 * facing when the spawn was saved.
                 */
                spawn.setYaw(
                        player.getLocation()
                                .getYaw()
                );

                spawn.setPitch(
                        player.getLocation()
                                .getPitch()
                );

                saveStorySpawn(
                        spawnNumber,
                        spawn
                );

                player.sendMessage(
                        "§a§lSTORY SPAWN "
                                +
                                spawnNumber
                                +
                                " SAVED"
                );

                player.sendMessage(
                        "§7"
                                +
                                spawn.getWorld()
                                        .getName()
                                +
                                " §f"
                                +
                                spawn.getBlockX()
                                +
                                ", "
                                +
                                spawn.getBlockY()
                                +
                                ", "
                                +
                                spawn.getBlockZ()
                );

                player.playSound(
                        player.getLocation(),
                        Sound.BLOCK_RESPAWN_ANCHOR_SET_SPAWN,
                        1.5f,
                        1.15f
                );

                return;
            }
        }

        /*
         * ========================================
         * INTRO LOCK
         * ========================================
         */

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onEntityInteract(
            PlayerInteractEntityEvent event
    ) {

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onEntityInteractAt(
            PlayerInteractAtEntityEvent event
    ) {

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onBlockBreak(
            BlockBreakEvent event
    ) {

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onBlockPlace(
            BlockPlaceEvent event
    ) {

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onInventoryClick(
            InventoryClickEvent event
    ) {

        if (!(event.getWhoClicked()
                instanceof Player player)) {

            return;
        }

        if (isInIntro(
                player
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onInventoryDrag(
            InventoryDragEvent event
    ) {

        if (!(event.getWhoClicked()
                instanceof Player player)) {

            return;
        }

        if (isInIntro(
                player
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onDrop(
            PlayerDropItemEvent event
    ) {

        if (isInIntro(
                event.getPlayer()
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onPickup(
            EntityPickupItemEvent event
    ) {

        if (!(event.getEntity()
                instanceof Player player)) {

            return;
        }

        if (isInIntro(
                player
        )) {

            event.setCancelled(
                    true
            );
        }
    }

    @EventHandler
    public void onCommand(
            PlayerCommandPreprocessEvent event
    ) {

        if (!isInIntro(
                event.getPlayer()
        )) {

            return;
        }

        /*
         * OPs can still use /shift debug if something goes
         * wrong during testing. Everybody else is locked.
         */
        if (event.getPlayer()
                .isOp()
                &&
                event.getMessage()
                        .toLowerCase()
                        .startsWith(
                                "/shift debug"
                        )) {

            return;
        }

        event.setCancelled(
                true
        );
    }

    @EventHandler
    public void onQuit(
            PlayerQuitEvent event
    ) {

        Player player =
                event.getPlayer();

        waitingForResourcePacks.remove(
                player.getUniqueId()
        );

        loadedResourcePacks.remove(
                player.getUniqueId()
        );

        IntroSession session =
                sessions.remove(
                        player.getUniqueId()
                );

        if (session == null) {
            return;
        }

        /*
         * DO NOT mark seen.
         *
         * If somebody disconnects halfway through, they
         * receive the intro again next join.
         *
         * Restore the state before Bukkit saves the player.
         */
        restorePlayerState(
                player,
                session
        );

        refreshVisibility();
    }
}
