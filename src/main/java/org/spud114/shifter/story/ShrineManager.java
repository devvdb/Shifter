package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.util.Vector;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionType;
import org.spud114.shifter.Shifter;

import java.util.Collections;

public class ShrineManager
        implements Listener {

    /*
     * ========================================
     * SHRINE
     * ========================================
     */

    public static final double MAX_HEALTH =
            120.0;

    private static final double SHRINE_SCALE =
            2.5;

    /*
     * ========================================
     * SHRINE REWARD CHANCES
     * ========================================
     */

    private static final double SURVIVOR_SUPPLY_CHANCE =
            0.40;

    private static final double SURVIVOR_MACE_CHANCE =
            0.05;

    /*
     * The enlarged shrine in your screenshot is roughly
     * this size.
     *
     * Interaction width controls BOTH X and Z.
     */
    private static final float HITBOX_WIDTH =
            5.0f;

    private static final float HITBOX_HEIGHT =
            6.0f;

    /*
     * Interaction location is its bottom-center.
     */
    private static final double HITBOX_Y_OFFSET =
            0.0;

    /*
     * Health label above shrine.
     */
    private static final double HEALTH_LABEL_Y_OFFSET =
            6.2;

    /*
     * Ochre rotates in place.
     *
     * One revolution every 12 seconds.
     */
    private static final double OCHRE_ROTATION_DEGREES_PER_TICK =
            360.0
                    /
                    (
                            12.0
                                    *
                                    20.0
                    );

    /*
     * ========================================
     * SHRINE DEATH ENCOUNTER
     * ========================================
     */

    private static final int SHRINE_ZOMBIE_COUNT =
            25;

    private static final int SHRINE_WITHER_SKELETON_COUNT =
            10;

    /*
     * Players within this radius when the shrine
     * breaks are enrolled into the arena.
     */
    private static final double SHRINE_ENCOUNTER_JOIN_RADIUS =
            30.0;

    /*
     * Arena is exactly 30 x 30 x 30.
     *
     * Therefore each direction extends 15 blocks
     * from the shrine center.
     */

    private static final double SHRINE_ARENA_HALF_SIZE =
            15.0;

    /*
     * Keep mobs away from the exact center so they
     * appear scattered around the battlefield.
     */
    private static final double SHRINE_MOB_SPAWN_RADIUS =
            12.0;

    /*
     * Smaller version of Herobrine's flying-block
     * death explosion.
     */
    private static final int SHRINE_EXPLOSION_BLOCK_COUNT =
            22;

    private static final long SHRINE_EXPLOSION_BLOCK_LIFETIME =
            40L;

    /*
     * At most one active fight per shrine stage.
     */
    private final Map<Integer, ShrineEncounter> encounters =
            new HashMap<>();

    /*
     * Mob UUID -> shrine stage.
     *
     * Lets EntityDeathEvent immediately determine
     * which shrine encounter lost a mob.
     */
    private final Map<UUID, Integer> encounterMobs =
            new HashMap<>();

    /*
     * ========================================
     * CURSE
     * ========================================
     */

    private static final double CURSE_CHANCE =
            0.45;

    private static final double CURSE_RADIUS =
            100.0;

    private static final double HEALTH_PER_HEART =
            2.0;

    private static final double MINIMUM_HEALTH =
            2.0;


    /*
     * ========================================
     * TAGS
     * ========================================
     */

    private static final String ROOT_TAG =
            "shifter_shrine_root";

    private static final String PART_TAG =
            "shifter_shrine_part";

    private static final String HITBOX_TAG =
            "shifter_shrine_hitbox";

    private static final String HEALTH_TAG =
            "shifter_shrine_health_tag";

    /*
     * ========================================
     * HITBOX REGISTRY
     *
     * EXACTLY LIKE WALKERCOMBAT'S
     * SEGMENT_REGISTRY.
     * ========================================
     */

    private static final Map<UUID, ShrineInstance>
            HITBOX_REGISTRY =
            new ConcurrentHashMap<>();

    /*
     * ========================================
     * RAW TRANSFORMATION SCALING
     * ========================================
     */

    private static final Pattern TRANSFORMATION_PATTERN =
            Pattern.compile(
                    "transformation:\\[([^\\]]+)]"
            );

    private final Shifter plugin;

    private final NamespacedKey stageKey;

    private final Map<Integer, ShrineInstance> shrines =
            new HashMap<>();

    private long tickCounter =
            0;

    private String scaledShrineSnbt;

    /*
     * ========================================
     * INSTANCE
     * ========================================
     */

    public static class ShrineInstance {

        private final ShrineManager owner;

        private final int stage;

        private final Location center;

        private double health =
                MAX_HEALTH;

        private Entity root;

        private Interaction hitbox;

        private BlockDisplay ochre;

        private ArmorStand healthTag;

        private float initialOchreYaw =
                0.0f;

        private final List<Entity> entities =
                new ArrayList<>();

        private ShrineInstance(
                ShrineManager owner,
                int stage,
                Location center
        ) {

            this.owner =
                    owner;

            this.stage =
                    stage;

            this.center =
                    center;
        }

        public ShrineManager getOwner() {

            return owner;
        }

        public int getStage() {

            return stage;
        }

        public Location getCenter() {

            return center.clone();
        }

        public double getHealth() {

            return health;
        }

        public Interaction getHitbox() {

            return hitbox;
        }
    }

    private static class ShrineEncounter {

        private final int stage;

        private final Location center;

        /*
         * Only players who were within 30 blocks when
         * the shrine broke become trapped.
         */
        private final Set<UUID> trappedPlayers =
                new HashSet<>();

        private final Set<UUID> remainingMobs =
                new HashSet<>();

        private ShrineEncounter(
                int stage,
                Location center
        ) {

            this.stage =
                    stage;

            this.center =
                    center.clone();
        }
    }

    private void rollShrineRewards() {

        List<Player> survivors =
                new ArrayList<>(
                        plugin.getStoryManager()
                                .getOnlineSurvivors()
                );

        if (survivors.isEmpty()) {
            return;
        }

        /*
         * ========================================
         * 40% SUPPLY DROP
         * ========================================
         */

        if (ThreadLocalRandom
                .current()
                .nextDouble()
                <
                SURVIVOR_SUPPLY_CHANCE) {

            List<Player> candidates =
                    new ArrayList<>(
                            survivors
                    );

            Collections.shuffle(
                    candidates
            );

            int maximumRecipients =
                    Math.min(
                            5,
                            candidates.size()
                    );

            int recipientCount =
                    ThreadLocalRandom
                            .current()
                            .nextInt(
                                    1,
                                    maximumRecipients + 1
                            );

            for (int i = 0;
                 i < recipientCount;
                 i++) {

                Player player =
                        candidates.get(
                                i
                        );

                ItemStack reward =
                        createRandomSurvivorReward();

                giveShrineReward(
                        player,
                        reward
                );

                player.sendMessage(
                        ChatColor.GOLD
                                +
                                "The fallen shrine has granted you supplies."
                );
            }
        }

        /*
         * ========================================
         * 10% MACE DROP
         * ========================================
         *
         * Completely separate roll.
         */

        if (ThreadLocalRandom
                .current()
                .nextDouble()
                <
                SURVIVOR_MACE_CHANCE) {

            List<Player> candidates =
                    new ArrayList<>(
                            survivors
                    );

            Collections.shuffle(
                    candidates
            );

            int maximumRecipients =
                    Math.min(
                            2,
                            candidates.size()
                    );

            int recipientCount =
                    ThreadLocalRandom
                            .current()
                            .nextInt(
                                    1,
                                    maximumRecipients + 1
                            );

            for (int i = 0;
                 i < recipientCount;
                 i++) {

                Player player =
                        candidates.get(
                                i
                        );

                giveShrineReward(
                        player,
                        new ItemStack(
                                Material.MACE
                        )
                );

                player.sendMessage(
                        ChatColor.LIGHT_PURPLE.toString()
                                +
                                ChatColor.BOLD
                                +
                                "The shrine has chosen you to receive a Mace!"
                );

                player.playSound(
                        player.getLocation(),
                        Sound.UI_TOAST_CHALLENGE_COMPLETE,
                        1.5f,
                        1.0f
                );
            }
        }
    }

    private ItemStack createRandomSurvivorReward() {

        int selection =
                ThreadLocalRandom
                        .current()
                        .nextInt(
                                5
                        );

        return switch (selection) {

            case 0 ->
                    new ItemStack(
                            Material.CROSSBOW
                    );

            case 1 ->
                    new ItemStack(
                            Material.BOW
                    );

            case 2 ->
                    createPotion(
                            Material.SPLASH_POTION,
                            PotionType.STRONG_HARMING
                    );

            case 3 ->
                    createPotion(
                            Material.SPLASH_POTION,
                            PotionType.STRONG_HEALING
                    );

            case 4 ->
                    createPotion(
                            Material.LINGERING_POTION,
                            PotionType.STRONG_HEALING
                    );

            default ->
                    new ItemStack(
                            Material.BOW
                    );
        };
    }

    private ItemStack createPotion(
            Material material,
            PotionType potionType
    ) {

        ItemStack potion =
                new ItemStack(
                        material
                );

        PotionMeta meta =
                (PotionMeta) potion.getItemMeta();

        if (meta == null) {
            return potion;
        }

        meta.setBasePotionType(
                potionType
        );

        potion.setItemMeta(
                meta
        );

        return potion;
    }

    private void giveShrineReward(
            Player player,
            ItemStack reward
    ) {

        var leftovers =
                player.getInventory()
                        .addItem(
                                reward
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

    public ShrineManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.stageKey =
                new NamespacedKey(
                        plugin,
                        "shrine_stage"
                );

        loadShrineResource();
    }

    /*
     * ========================================
     * LOOKUP FOR ShrineHitListener
     * ========================================
     */

    public static ShrineInstance findShrine(
            UUID interactionId
    ) {

        if (interactionId == null) {
            return null;
        }

        return HITBOX_REGISTRY.get(
                interactionId
        );
    }

    /*
     * ========================================
     * LOAD MODEL
     * ========================================
     */

    private void loadShrineResource() {

        try (
                InputStream input =
                        plugin.getResource(
                                "shrine.snbt"
                        )
        ) {

            if (input == null) {

                plugin.getLogger()
                        .severe(
                                "Missing shrine.snbt"
                        );

                return;
            }

            String source;

            try (
                    BufferedReader reader =
                            new BufferedReader(
                                    new InputStreamReader(
                                            input,
                                            StandardCharsets.UTF_8
                                    )
                            )
            ) {

                source =
                        reader.lines()
                                .collect(
                                        Collectors.joining()
                                );
            }

            scaledShrineSnbt =
                    scaleRawTransformations(
                            source,
                            SHRINE_SCALE
                    );

        } catch (Exception exception) {

            plugin.getLogger()
                    .severe(
                            "Could not load shrine.snbt: "
                                    +
                                    exception.getMessage()
                    );
        }
    }

    /*
     * ========================================
     * TRUE RAW 2.5X SCALE
     * ========================================
     */

    private String scaleRawTransformations(
            String source,
            double multiplier
    ) {

        Matcher matcher =
                TRANSFORMATION_PATTERN
                        .matcher(
                                source
                        );

        StringBuffer output =
                new StringBuffer();

        while (matcher.find()) {

            String[] values =
                    matcher.group(
                                    1
                            )
                            .split(
                                    ","
                            );

            if (values.length
                    !=
                    16) {

                matcher.appendReplacement(
                        output,
                        Matcher.quoteReplacement(
                                matcher.group()
                        )
                );

                continue;
            }

            String[] scaled =
                    new String[16];

            boolean valid =
                    true;

            for (int i = 0;
                 i < values.length;
                 i++) {

                try {

                    double value =
                            Double.parseDouble(
                                    removeSuffix(
                                            values[i]
                                                    .trim()
                                    )
                            );

                    /*
                     * First three matrix rows contain
                     * scale/rotation plus translation.
                     *
                     * Scaling all 0-11 values makes the
                     * assembled model truly 2.5x larger.
                     */
                    if (i < 12) {

                        value *=
                                multiplier;
                    }

                    scaled[i] =
                            Double.toString(
                                    value
                            )
                                    +
                                    "f";

                } catch (NumberFormatException exception) {

                    valid =
                            false;

                    break;
                }
            }

            if (!valid) {

                matcher.appendReplacement(
                        output,
                        Matcher.quoteReplacement(
                                matcher.group()
                        )
                );

                continue;
            }

            String replacement =
                    "transformation:["
                            +
                            String.join(
                                    ",",
                                    scaled
                            )
                            +
                            "]";

            matcher.appendReplacement(
                    output,
                    Matcher.quoteReplacement(
                            replacement
                    )
            );
        }

        matcher.appendTail(
                output
        );

        return output.toString();
    }

    private String removeSuffix(
            String value
    ) {

        if (value.isEmpty()) {
            return value;
        }

        char last =
                value.charAt(
                        value.length()
                                -
                                1
                );

        if (last == 'f'
                ||
                last == 'F'
                ||
                last == 'd'
                ||
                last == 'D') {

            return value.substring(
                    0,
                    value.length()
                            -
                            1
            );
        }

        return value;
    }

    /*
     * ========================================
     * LOAD SAVED SHRINES
     * ========================================
     */

    public void loadConfiguredShrines() {

        removeTaggedShrines();

        for (int stage = 1;
             stage <= 4;
             stage++) {

            Location location =
                    loadShrineLocation(
                            stage
                    );

            if (location == null) {
                continue;
            }

            if (location.getWorld()
                    .isChunkLoaded(
                            location.getBlockX() >> 4,
                            location.getBlockZ() >> 4
                    )) {

                spawnShrine(
                        stage,
                        location,
                        false
                );
            }
        }

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            applyPermanentHeartLoss(
                    player
            );
        }
    }

    /*
     * ========================================
     * SET SHRINE
     * ========================================
     */

    public void setShrine(
            int stage,
            Location location
    ) {

        if (stage < 1
                ||
                stage > 4
                ||
                location == null
                ||
                location.getWorld()
                        ==
                        null) {

            return;
        }

        Location center =
                location.clone();

        saveShrineLocation(
                stage,
                center
        );

        spawnShrine(
                stage,
                center,
                true
        );
    }

    /*
     * ========================================
     * SPAWN
     * ========================================
     */

    private void spawnShrine(
            int stage,
            Location center,
            boolean announce
    ) {

        if (scaledShrineSnbt == null
                ||
                scaledShrineSnbt.isBlank()) {

            plugin.getLogger()
                    .severe(
                            "Cannot spawn shrine: shrine model unavailable."
                    );

            return;
        }

        removeShrine(
                stage
        );

        removeTaggedShrineEntitiesNear(
                center
        );

        World world =
                center.getWorld();

        /*
         * Put our tag directly on the ROOT entity as part
         * of the vanilla summon itself.
         *
         * That means we no longer have to guess which new
         * BlockDisplay is the root.
         */
        String taggedSnbt =
                scaledShrineSnbt.replaceFirst(
                        "^\\{",
                        "{Tags:[\""
                                +
                                ROOT_TAG
                                +
                                "\"],"
                );

        String command =
                "execute in "
                        +
                        world.getKey()
                        +
                        " positioned "
                        +
                        center.getX()
                        +
                        " "
                        +
                        center.getY()
                        +
                        " "
                        +
                        center.getZ()
                        +
                        " run summon minecraft:block_display "
                        +
                        "~ ~ ~ "
                        +
                        taggedSnbt;

        boolean successful =
                Bukkit.dispatchCommand(
                        Bukkit.getConsoleSender(),
                        command
                );

        if (!successful) {

            plugin.getLogger()
                    .warning(
                            "Shrine summon failed for stage "
                                    +
                                    stage
                    );

            return;
        }

        /*
         * ========================================
         * IMPORTANT
         * ========================================
         *
         * Do NOT inspect the summoned entity immediately.
         *
         * Minecraft has accepted the summon command, but
         * the BlockDisplay/passenger tree may not yet be
         * available through Bukkit during this same call.
         *
         * Wait one server tick.
         */
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () ->
                                finishShrineSpawn(
                                        stage,
                                        center.clone(),
                                        announce
                                ),
                        1L
                );
    }

    private void finishShrineSpawn(
            int stage,
            Location center,
            boolean announce
    ) {

        World world =
                center.getWorld();

        if (world == null) {
            return;
        }

        /*
         * Find the root by the tag that was put directly
         * into its summon NBT.
         */
        Entity root =
                null;

        for (Entity entity :
                world.getNearbyEntities(
                        center,
                        12,
                        12,
                        12
                )) {

            if (!entity.getScoreboardTags()
                    .contains(
                            ROOT_TAG
                    )) {

                continue;
            }

            if (!(entity instanceof BlockDisplay)) {
                continue;
            }

            root =
                    entity;

            break;
        }

        if (root == null) {

            plugin.getLogger()
                    .warning(
                            "Could not locate shrine root ONE TICK after summon for stage "
                                    +
                                    stage
                    );

            return;
        }

        plugin.getLogger()
                .info(
                        "Located shrine root for stage "
                                +
                                stage
                                +
                                ": "
                                +
                                root.getUniqueId()
                );

        ShrineInstance shrine =
                new ShrineInstance(
                        this,
                        stage,
                        center.clone()
                );

        shrine.root =
                root;

        root.setPersistent(
                true
        );

        root.getPersistentDataContainer()
                .set(
                        stageKey,
                        PersistentDataType.INTEGER,
                        stage
                );

        /*
         * ========================================
         * COLLECT THE ENTIRE DISPLAY TREE
         * ========================================
         */

        collectHierarchy(
                root,
                shrine.entities
        );

        plugin.getLogger()
                .info(
                        "Shrine "
                                +
                                stage
                                +
                                " hierarchy contains "
                                +
                                shrine.entities.size()
                                +
                                " entities."
                );

        /*
         * ========================================
         * FIND OCHRE FROGLIGHT
         * ========================================
         */

        for (Entity entity :
                shrine.entities) {

            entity.addScoreboardTag(
                    PART_TAG
            );

            entity.setPersistent(
                    true
            );

            if (!(entity instanceof BlockDisplay blockDisplay)) {
                continue;
            }

            if (blockDisplay.getBlock()
                    .getMaterial()
                    !=
                    Material.OCHRE_FROGLIGHT) {

                continue;
            }

            shrine.ochre =
                    blockDisplay;

            shrine.initialOchreYaw =
                    blockDisplay.getLocation()
                            .getYaw();

            blockDisplay.setGlowing(
                    true
            );

            plugin.getLogger()
                    .info(
                            "Found shrine ochre froglight for stage "
                                    +
                                    stage
                                    +
                                    ": "
                                    +
                                    blockDisplay.getUniqueId()
                    );

            break;
        }

        if (shrine.ochre == null) {

            plugin.getLogger()
                    .warning(
                            "Could not find shrine ochre froglight for stage "
                                    +
                                    stage
                    );
        }

        /*
         * ========================================
         * CREATE REAL INTERACTION HITBOX
         * ========================================
         *
         * Same architecture as the Shifter legs:
         *
         * Interaction UUID
         *      ->
         * registry
         *      ->
         * ShrineHitListener
         *      ->
         * ShrineInstance
         */

        Location hitboxLocation =
                center.clone()
                        .add(
                                0,
                                HITBOX_Y_OFFSET,
                                0
                        );

        Interaction hitbox =
                world.spawn(
                        hitboxLocation,
                        Interaction.class
                );

        hitbox.setInteractionWidth(
                HITBOX_WIDTH
        );

        hitbox.setInteractionHeight(
                HITBOX_HEIGHT
        );

        hitbox.setResponsive(
                true
        );

        hitbox.setSilent(
                true
        );

        hitbox.setPersistent(
                true
        );

        hitbox.addScoreboardTag(
                HITBOX_TAG
        );

        hitbox.getPersistentDataContainer()
                .set(
                        stageKey,
                        PersistentDataType.INTEGER,
                        stage
                );

        shrine.hitbox =
                hitbox;

        shrine.entities.add(
                hitbox
        );

        HITBOX_REGISTRY.put(
                hitbox.getUniqueId(),
                shrine
        );

        plugin.getLogger()
                .info(
                        "Registered shrine Interaction hitbox: "
                                +
                                hitbox.getUniqueId()
                                +
                                " width="
                                +
                                HITBOX_WIDTH
                                +
                                " height="
                                +
                                HITBOX_HEIGHT
                );

        /*
         * ========================================
         * HEALTH TAG
         * ========================================
         */

        ArmorStand healthTag =
                world.spawn(
                        center.clone()
                                .add(
                                        0,
                                        HEALTH_LABEL_Y_OFFSET,
                                        0
                                ),
                        ArmorStand.class
                );

        healthTag.setInvisible(
                true
        );

        healthTag.setMarker(
                true
        );

        healthTag.setGravity(
                false
        );

        healthTag.setInvulnerable(
                true
        );

        healthTag.setSilent(
                true
        );

        healthTag.setCustomNameVisible(
                true
        );

        healthTag.setPersistent(
                true
        );

        healthTag.addScoreboardTag(
                HEALTH_TAG
        );

        shrine.healthTag =
                healthTag;

        shrine.entities.add(
                healthTag
        );

        updateHealthTag(
                shrine
        );

        /*
         * The shrine becomes officially active only after
         * all of its associated entities exist.
         */
        shrines.put(
                stage,
                shrine
        );

        plugin.getLogger()
                .info(
                        "Shrine "
                                +
                                stage
                                +
                                " fully initialized."
                );

        if (announce) {

            world.playSound(
                    center,
                    Sound.BLOCK_RESPAWN_ANCHOR_CHARGE,
                    2.0f,
                    0.7f
            );

            world.spawnParticle(
                    Particle.SOUL_FIRE_FLAME,
                    center.clone()
                            .add(
                                    0,
                                    2.0,
                                    0
                            ),
                    50,
                    1.5,
                    2.0,
                    1.5,
                    0.04
            );
        }
    }

    /*
     * ========================================
     * ENTITY TREE
     * ========================================
     */

    private void collectHierarchy(
            Entity entity,
            List<Entity> output
    ) {

        output.add(
                entity
        );

        for (Entity passenger :
                entity.getPassengers()) {

            collectHierarchy(
                    passenger,
                    output
            );
        }
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick() {

        tickCounter++;

        if (tickCounter % 100L == 0L) {

            ensureConfiguredShrinesPresent();
        }

        for (ShrineInstance shrine :
                new ArrayList<>(
                        shrines.values()
                )) {

            rotateOchre(
                    shrine
            );

            keepHitboxAligned(
                    shrine
            );

            keepHealthTagAligned(
                    shrine
            );
        }
    }

    @EventHandler
    public void onChunkLoad(
            ChunkLoadEvent event
    ) {

        for (int stage = 1;
             stage <= 4;
             stage++) {

            Location configured =
                    loadShrineLocation(
                            stage
                    );

            if (configured == null
                    ||
                    configured.getWorld()
                            !=
                            event.getWorld()) {

                continue;
            }

            if ((configured.getBlockX() >> 4)
                    !=
                    event.getChunk().getX()
                    ||
                    (configured.getBlockZ() >> 4)
                            !=
                            event.getChunk().getZ()) {

                continue;
            }

            final int shrineStage =
                    stage;

            Bukkit.getScheduler()
                    .runTaskLater(
                            plugin,
                            () -> ensureShrinePresent(
                                    shrineStage
                            ),
                            2L
                    );
        }
    }

    private void ensureConfiguredShrinesPresent() {

        for (int stage = 1;
             stage <= 4;
             stage++) {

            ensureShrinePresent(
                    stage
            );
        }
    }

    private void ensureShrinePresent(
            int stage
    ) {

        Location configured =
                loadShrineLocation(
                        stage
                );

        if (configured == null
                ||
                configured.getWorld()
                        ==
                        null) {

            return;
        }

        World world =
                configured.getWorld();

        int chunkX =
                configured.getBlockX()
                        >>
                        4;

        int chunkZ =
                configured.getBlockZ()
                        >>
                        4;

        /*
         * Never force-load distant shrine chunks. As soon as the configured
         * chunk naturally loads, onChunkLoad() reconstructs the shrine.
         */
        if (!world.isChunkLoaded(
                chunkX,
                chunkZ
        )) {

            return;
        }

        ShrineInstance current =
                shrines.get(
                        stage
                );

        if (isRuntimeShrineHealthy(
                current
        )) {

            return;
        }

        plugin.getLogger()
                .warning(
                        "Configured Shrine "
                                +
                                stage
                                +
                                " was missing after chunk load; reconstructing it."
                );

        spawnShrine(
                stage,
                configured,
                false
        );
    }

    private boolean isRuntimeShrineHealthy(
            ShrineInstance shrine
    ) {

        if (shrine == null
                ||
                shrine.root
                        ==
                        null
                ||
                !shrine.root.isValid()
                ||
                shrine.root.isDead()
                ||
                shrine.hitbox
                        ==
                        null
                ||
                !shrine.hitbox.isValid()
                ||
                shrine.hitbox.isDead()) {

            return false;
        }

        return true;
    }

    /*
     * ========================================
     * HITBOX FOLLOW
     *
     * SAME CONCEPT AS WalkerCombat.updateHitboxes()
     * ========================================
     */

    private void keepHitboxAligned(
            ShrineInstance shrine
    ) {

        Interaction hitbox =
                shrine.hitbox;

        if (hitbox == null
                ||
                hitbox.isDead()
                ||
                !hitbox.isValid()) {

            return;
        }

        hitbox.setInteractionWidth(
                HITBOX_WIDTH
        );

        hitbox.setInteractionHeight(
                HITBOX_HEIGHT
        );

        hitbox.teleport(
                shrine.center
                        .clone()
                        .add(
                                0,
                                HITBOX_Y_OFFSET,
                                0
                        )
        );
    }

    /*
     * ========================================
     * OCHRE ROTATION
     * ========================================
     */

    private void rotateOchre(
            ShrineInstance shrine
    ) {

        BlockDisplay ochre =
                shrine.ochre;

        if (ochre == null
                ||
                ochre.isDead()
                ||
                !ochre.isValid()) {

            return;
        }

        float yaw =
                shrine.initialOchreYaw
                        +
                        (float) (
                                tickCounter
                                        *
                                        OCHRE_ROTATION_DEGREES_PER_TICK
                        );

        /*
         * Only entity rotation changes.
         *
         * Its location and transformation translation
         * are completely untouched.
         */
        ochre.setRotation(
                yaw,
                0.0f
        );
    }

    /*
     * ========================================
     * DAMAGE
     *
     * Called by ShrineHitListener.
     * ========================================
     */

    public void damageShrine(
            ShrineInstance shrine,
            Player attacker,
            double damage
    ) {

        if (shrine == null
                ||
                attacker == null
                ||
                damage <= 0.0) {

            return;
        }

        ShrineInstance active =
                shrines.get(
                        shrine.stage
                );

        if (active != shrine) {
            return;
        }

        shrine.health =
                Math.max(
                        0.0,
                        shrine.health
                                -
                                damage
                );

        updateHealthTag(
                shrine
        );

        Location impact =
                shrine.center
                        .clone()
                        .add(
                                0,
                                2.0,
                                0
                        );

        impact.getWorld()
                .spawnParticle(
                        Particle.CRIT,
                        impact,
                        12,
                        1.3,
                        1.5,
                        1.3,
                        0.05
                );

        impact.getWorld()
                .playSound(
                        impact,
                        Sound.BLOCK_ANVIL_HIT,
                        1.5f,
                        1.2f
                );

        attacker.sendMessage(
                ChatColor.GOLD
                        +
                        "Shrine: "
                        +
                        ChatColor.WHITE
                        +
                        (int) Math.ceil(
                                shrine.health
                        )
                        +
                        " / "
                        +
                        (int) MAX_HEALTH
        );

        if (shrine.health
                <=
                0.0) {

            breakShrine(
                    shrine,
                    attacker
            );
        }
    }

    /*
     * ========================================
     * HEALTH TAG
     * ========================================
     */

    private void updateHealthTag(
            ShrineInstance shrine
    ) {

        ArmorStand tag =
                shrine.healthTag;

        if (tag == null
                ||
                !tag.isValid()) {

            return;
        }

        int segments =
                10;

        double fraction =
                shrine.health
                        /
                        MAX_HEALTH;

        int filled =
                (int) Math.ceil(
                        fraction
                                *
                                segments
                );

        filled =
                Math.max(
                        0,
                        Math.min(
                                segments,
                                filled
                        )
                );

        StringBuilder bar =
                new StringBuilder();

        for (int i = 0;
             i < segments;
             i++) {

            if (i < filled) {

                bar.append(
                        ChatColor.RED
                );

                bar.append(
                        "❤"
                );

            } else {

                bar.append(
                        ChatColor.DARK_GRAY
                );

                bar.append(
                        "❤"
                );
            }
        }

        tag.setCustomName(
                ChatColor.GOLD.toString()
                        +
                        ChatColor.BOLD
                        +
                        "SHRINE "
                        +
                        ChatColor.WHITE
                        +
                        (int) Math.ceil(
                                shrine.health
                        )
                        +
                        "/"
                        +
                        (int) MAX_HEALTH
                        +
                        " "
                        +
                        bar
        );
    }

    private void keepHealthTagAligned(
            ShrineInstance shrine
    ) {

        ArmorStand tag =
                shrine.healthTag;

        if (tag == null
                ||
                !tag.isValid()) {

            return;
        }

        tag.teleport(
                shrine.center
                        .clone()
                        .add(
                                0,
                                HEALTH_LABEL_Y_OFFSET,
                                0
                        )
        );
    }

    /*
     * ========================================
     * BREAK
     * ========================================
     */

    private void breakShrine(
            ShrineInstance shrine,
            Player breaker
    ) {

        Location center =
                shrine.center.clone();

        /*
         * Remove the shrine itself first.
         */
        removeShrine(
                shrine.stage
        );

        /*
         * ========================================
         * SHRINE 4 REVEALS MATRIX COUNTDOWN
         * ========================================
         */

        if (shrine.stage == 4) {

            TeleportationMatrixManager matrixManager =
                    plugin.getMatrixManager();

            if (matrixManager != null) {

                matrixManager.revealTimerToEveryone();
            }
        }

        plugin.getConfig()
                .set(
                        shrinePath(
                                shrine.stage
                        )
                                +
                                ".broken",
                        true
                );

        plugin.saveConfig();

        /*
         * ========================================
         * SMALL HEROBRINE-STYLE EXPLOSION
         * ========================================
         */

        performShrineDeathExplosion(
                center
        );

        /*
         * ========================================
         * START MOB ENCOUNTER
         * ========================================
         */

        startShrineEncounter(
                shrine.stage,
                center
        );
    }

    private void performShrineDeathExplosion(
            Location center
    ) {

        World world =
                center.getWorld();

        /*
         * Large-looking visual effect,
         * but substantially smaller than Herobrine's.
         *
         * No createExplosion(), so no explosion damage
         * and no extra terrain destruction.
         */
        world.spawnParticle(
                Particle.EXPLOSION_EMITTER,
                center.clone()
                        .add(
                                0,
                                2.0,
                                0
                        ),
                8,
                2.5,
                2.5,
                2.5,
                0
        );

        world.spawnParticle(
                Particle.EXPLOSION,
                center.clone()
                        .add(
                                0,
                                2.0,
                                0
                        ),
                35,
                4.0,
                3.0,
                4.0,
                0.12
        );

        world.playSound(
                center,
                Sound.ENTITY_WITHER_DEATH,
                5.0f,
                1.15f
        );

        spawnShrineExplosionBlocks(
                center
        );

        knockbackPlayersFromShrineExplosion(
                center
        );
    }

    private void spawnShrineExplosionBlocks(
            Location center
    ) {

        World world =
                center.getWorld();

        int spawned =
                0;

        /*
         * Like Herobrine's death explosion:
         *
         * sample terrain
         * WITHOUT removing it,
         * then launch temporary visual copies.
         */
        for (int x = -3;
             x <= 3
                     &&
                     spawned
                             <
                             SHRINE_EXPLOSION_BLOCK_COUNT;
             x++) {

            for (int z = -3;
                 z <= 3
                         &&
                         spawned
                                 <
                                 SHRINE_EXPLOSION_BLOCK_COUNT;
                 z++) {

                int blockX =
                        center.getBlockX()
                                +
                                x;

                int blockZ =
                        center.getBlockZ()
                                +
                                z;

                int groundY =
                        world.getHighestBlockYAt(
                                blockX,
                                blockZ
                        );

                Block source =
                        world.getBlockAt(
                                blockX,
                                groundY,
                                blockZ
                        );

                if (source.getType()
                        .isAir()) {

                    continue;
                }

                BlockData data =
                        source.getBlockData()
                                .clone();

                Location spawn =
                        center.clone()
                                .add(
                                        ThreadLocalRandom
                                                .current()
                                                .nextDouble(
                                                        -1.5,
                                                        1.5
                                                ),
                                        ThreadLocalRandom
                                                .current()
                                                .nextDouble(
                                                        0.5,
                                                        3.0
                                                ),
                                        ThreadLocalRandom
                                                .current()
                                                .nextDouble(
                                                        -1.5,
                                                        1.5
                                                )
                                );

                FallingBlock debris =
                        world.spawnFallingBlock(
                                spawn,
                                data
                        );

                debris.setDropItem(
                        false
                );

                debris.setCancelDrop(
                        true
                );

                debris.setHurtEntities(
                        false
                );

                Vector velocity =
                        spawn.toVector()
                                .subtract(
                                        center.toVector()
                                );

                if (velocity.lengthSquared()
                        <
                        0.0001) {

                    velocity =
                            new Vector(
                                    1,
                                    0,
                                    0
                            );
                }

                velocity.normalize()
                        .multiply(
                                ThreadLocalRandom
                                        .current()
                                        .nextDouble(
                                                0.8,
                                                1.7
                                        )
                        );

                velocity.setY(
                        ThreadLocalRandom
                                .current()
                                .nextDouble(
                                        0.65,
                                        1.35
                                )
                );

                debris.setVelocity(
                        velocity
                );

                Bukkit.getScheduler()
                        .runTaskLater(
                                plugin,
                                () -> {

                                    if (debris.isValid()) {

                                        debris.remove();
                                    }
                                },
                                SHRINE_EXPLOSION_BLOCK_LIFETIME
                        );

                spawned++;
            }
        }
    }

    private void knockbackPlayersFromShrineExplosion(
            Location center
    ) {

        World world =
                center.getWorld();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    world) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            center
                    )
                    >
                    20.0
                            *
                            20.0) {

                continue;
            }

            Vector direction =
                    player.getLocation()
                            .toVector()
                            .subtract(
                                    center.toVector()
                            );

            direction.setY(
                    0
            );

            if (direction.lengthSquared()
                    <
                    0.0001) {

                direction =
                        new Vector(
                                1,
                                0,
                                0
                        );
            }

            direction.normalize()
                    .multiply(
                            1.8
                    );

            direction.setY(
                    0.65
            );

            player.setVelocity(
                    direction
            );

            player.setFallDistance(
                    0
            );
        }
    }

    private void startShrineEncounter(
            int stage,
            Location center
    ) {

        ShrineEncounter old =
                encounters.remove(
                        stage
                );

        if (old != null) {

            cleanupEncounterMobs(
                    old
            );
        }

        ShrineEncounter encounter =
                new ShrineEncounter(
                        stage,
                        center
                );

        /*
         * ========================================
         * SHRINE 3 -> DRIFTER
         * ========================================
         */

        if (stage == 3) {

            plugin.getDrifterManager()
                    .beginStageThreeFight();

            for (UUID playerId :
                    encounter.trappedPlayers) {

                Player player =
                        Bukkit.getPlayer(
                                playerId
                        );

                if (player == null
                        ||
                        !player.isOnline()) {

                    continue;
                }

                player.sendMessage(
                        ChatColor.DARK_PURPLE.toString()
                                +
                                ChatColor.BOLD
                                +
                                "THE DRIFTER AWAKENS."
                );

                player.sendMessage(
                        ChatColor.GRAY
                                +
                                "Bows hurt it while it flies. "
                                +
                                "Make it crash into a hard wall."
                );
            }

            return;
        }

        /*
         * ========================================
         * CAPTURE PLAYERS
         * ========================================
         */

        double joinRadiusSquared =
                SHRINE_ENCOUNTER_JOIN_RADIUS
                        *
                        SHRINE_ENCOUNTER_JOIN_RADIUS;

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            center
                    )
                    >
                    joinRadiusSquared) {

                continue;
            }

            encounter.trappedPlayers.add(
                    player.getUniqueId()
            );

            player.sendMessage(
                    ChatColor.DARK_RED.toString()
                            +
                            ChatColor.BOLD
                            +
                            "THE SHRINE HAS SEALED THE AREA!"
            );

            player.sendMessage(
                    ChatColor.RED
                            +
                            "Kill all shrine creatures to escape."
            );

            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WITHER_SPAWN,
                    2.5f,
                    1.2f
            );
        }

        encounters.put(
                stage,
                encounter
        );

        /*
         * ========================================
         * IMPORTANT:
         * DO NOT SPAWN ALL 35 MOBS THIS TICK.
         * ========================================
         *
         * Five mobs are spawned per batch.
         * Batches are separated by 5 ticks.
         */

        List<EntityType> spawnQueue =
                new ArrayList<>();

        for (int i = 0;
             i < SHRINE_ZOMBIE_COUNT;
             i++) {

            spawnQueue.add(
                    EntityType.ZOMBIE
            );
        }

        for (int i = 0;
             i < SHRINE_WITHER_SKELETON_COUNT;
             i++) {

            spawnQueue.add(
                    EntityType.WITHER_SKELETON
            );
        }

        Collections.shuffle(
                spawnQueue
        );

        spawnEncounterBatch(
                encounter,
                spawnQueue,
                0
        );
    }

    private void spawnEncounterBatch(
            ShrineEncounter encounter,
            List<EntityType> queue,
            int startIndex
    ) {

        /*
         * Encounter may have been cancelled between batches.
         */
        if (!encounters.containsKey(
                encounter.stage
        )) {

            return;
        }

        int batchSize =
                5;

        int endIndex =
                Math.min(
                        queue.size(),
                        startIndex
                                +
                                batchSize
                );

        for (int i = startIndex;
             i < endIndex;
             i++) {

            EntityType type =
                    queue.get(
                            i
                    );

            Location spawn =
                    findEncounterSpawnLocation(
                            encounter.center
                    );

            LivingEntity mob;

            if (type
                    ==
                    EntityType.ZOMBIE) {

                mob =
                        encounter.center
                                .getWorld()
                                .spawn(
                                        spawn,
                                        Zombie.class
                                );

            } else {

                mob =
                        encounter.center
                                .getWorld()
                                .spawn(
                                        spawn,
                                        WitherSkeleton.class
                                );
            }

            configureEncounterMob(
                    encounter,
                    mob
            );
        }

        /*
         * All 35 have now spawned.
         */
        if (endIndex
                >=
                queue.size()) {

            for (UUID playerId :
                    encounter.trappedPlayers) {

                Player player =
                        Bukkit.getPlayer(
                                playerId
                        );

                if (player == null
                        ||
                        !player.isOnline()) {

                    continue;
                }

                player.sendMessage(
                        ChatColor.RED
                                +
                                "35 Shrine Guardians have entered the arena."
                );
            }

            return;
        }

        /*
         * Wait 5 ticks before next batch.
         */
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () ->
                                spawnEncounterBatch(
                                        encounter,
                                        queue,
                                        endIndex
                                ),
                        5L
                );
    }

    private void configureEncounterMob(
            ShrineEncounter encounter,
            LivingEntity mob
    ) {

        if (encounter == null
                ||
                mob == null) {

            return;
        }

        /*
         * Keep the shrine guardians loaded and prevent
         * normal distance-based despawning.
         */
        mob.setPersistent(
                true
        );

        mob.setRemoveWhenFarAway(
                false
        );

        mob.setCustomName(
                ChatColor.DARK_RED
                        +
                        "Shrine Guardian"
        );

        mob.setCustomNameVisible(
                false
        );

        /*
         * Track this mob as belonging to this specific
         * shrine encounter.
         */
        encounter.remainingMobs.add(
                mob.getUniqueId()
        );

        encounterMobs.put(
                mob.getUniqueId(),
                encounter.stage
        );
    }

    private Location findEncounterSpawnLocation(
            Location center
    ) {

        World world =
                center.getWorld();

        if (world == null) {
            return center.clone();
        }

        /*
         * Try many random positions INSIDE the arena.
         *
         * IMPORTANT:
         * We search vertically around the SHRINE'S Y,
         * not from the world's highest surface.
         *
         * This allows shrines placed inside pits,
         * caves, underground arenas, etc.
         */
        for (int attempt = 0;
             attempt < 40;
             attempt++) {

            double angle =
                    ThreadLocalRandom
                            .current()
                            .nextDouble(
                                    0.0,
                                    Math.PI * 2.0
                            );

            double radius =
                    ThreadLocalRandom
                            .current()
                            .nextDouble(
                                    3.0,
                                    SHRINE_MOB_SPAWN_RADIUS
                            );

            int blockX =
                    (int) Math.floor(
                            center.getX()
                                    +
                                    Math.cos(angle)
                                            *
                                            radius
                    );

            int blockZ =
                    (int) Math.floor(
                            center.getZ()
                                    +
                                    Math.sin(angle)
                                            *
                                            radius
                    );

            Location safe =
                    findSafeEncounterFloor(
                            world,
                            blockX,
                            blockZ,
                            center.getBlockY()
                    );

            if (safe != null) {
                return safe;
            }
        }

        /*
         * Random search failed.
         *
         * Do a deterministic square search so an unusual
         * arena still has a very high chance of producing
         * a valid spawn.
         */
        int radius =
                (int) Math.ceil(
                        SHRINE_MOB_SPAWN_RADIUS
                );

        for (int r = 3;
             r <= radius;
             r++) {

            for (int x = -r;
                 x <= r;
                 x++) {

                for (int z = -r;
                     z <= r;
                     z++) {

                    if (Math.abs(x) != r
                            &&
                            Math.abs(z) != r) {

                        continue;
                    }

                    Location safe =
                            findSafeEncounterFloor(
                                    world,
                                    center.getBlockX()
                                            +
                                            x,
                                    center.getBlockZ()
                                            +
                                            z,
                                    center.getBlockY()
                            );

                    if (safe != null) {
                        return safe;
                    }
                }
            }
        }

        /*
         * Absolute fallback.
         *
         * Avoid returning some surface position outside
         * the pit.
         */
        return center.clone()
                .add(
                        0,
                        1,
                        0
                );
    }

    private Location findSafeEncounterFloor(
            World world,
            int x,
            int z,
            int shrineY
    ) {

        /*
         * The arena itself is center Y +/- 15.
         *
         * Search from the upper portion downward.
         */
        int highest =
                Math.min(
                        world.getMaxHeight() - 3,
                        shrineY
                                +
                                (int) SHRINE_ARENA_HALF_SIZE
                );

        int lowest =
                Math.max(
                        world.getMinHeight() + 1,
                        shrineY
                                -
                                (int) SHRINE_ARENA_HALF_SIZE
                );

        for (int y = highest;
             y >= lowest;
             y--) {

            Block floor =
                    world.getBlockAt(
                            x,
                            y,
                            z
                    );

            if (!floor.getType()
                    .isSolid()) {

                continue;
            }

            Block feet =
                    world.getBlockAt(
                            x,
                            y + 1,
                            z
                    );

            Block head =
                    world.getBlockAt(
                            x,
                            y + 2,
                            z
                    );

            /*
             * Need enough open space for zombie /
             * wither-skeleton body.
             */
            if (!feet.isPassable()
                    ||
                    !head.isPassable()) {

                continue;
            }

            return new Location(
                    world,
                    x + 0.5,
                    y + 1.0,
                    z + 0.5
            );
        }

        return null;
    }

    @EventHandler
    public void onEncounterBlockBreak(
            BlockBreakEvent event
    ) {

        Player player =
                event.getPlayer();

        ShrineEncounter encounter =
                findEncounterForPlayer(
                        player.getUniqueId()
                );

        if (encounter == null) {
            return;
        }

        Block block =
                event.getBlock();

        if (!isArenaBoundaryBlock(
                encounter,
                block
        )) {

            return;
        }

        event.setCancelled(
                true
        );

        player.spigot()
                .sendMessage(
                        ChatMessageType.ACTION_BAR,
                        TextComponent.fromLegacyText(
                                ChatColor.DARK_RED
                                        +
                                        "The shrine barrier prevents your escape."
                        )
                );
    }

    @EventHandler
    public void onEncounterBlockPlace(
            BlockPlaceEvent event
    ) {

        Player player =
                event.getPlayer();

        ShrineEncounter encounter =
                findEncounterForPlayer(
                        player.getUniqueId()
                );

        if (encounter == null) {
            return;
        }

        Block block =
                event.getBlockPlaced();

        if (!isArenaBoundaryBlock(
                encounter,
                block
        )) {

            return;
        }

        event.setCancelled(
                true
        );

        player.spigot()
                .sendMessage(
                        ChatMessageType.ACTION_BAR,
                        TextComponent.fromLegacyText(
                                ChatColor.DARK_RED
                                        +
                                        "The shrine barrier rejects that block."
                        )
                );
    }

    private boolean isArenaBoundaryBlock(
            ShrineEncounter encounter,
            Block block
    ) {

        Location center =
                encounter.center;

        if (block.getWorld()
                !=
                center.getWorld()) {

            return true;
        }

        double dx =
                Math.abs(
                        block.getX()
                                +
                                0.5
                                -
                                center.getX()
                );

        double dy =
                Math.abs(
                        block.getY()
                                +
                                0.5
                                -
                                center.getY()
                );

        double dz =
                Math.abs(
                        block.getZ()
                                +
                                0.5
                                -
                                center.getZ()
                );

        /*
         * Protect roughly the outer one-block shell.
         *
         * Players may mine/build INSIDE the arena,
         * including making defenses later for the Drifter,
         * but cannot dig through the sealed boundary.
         */
        double boundary =
                SHRINE_ARENA_HALF_SIZE
                        -
                        1.0;

        return dx >= boundary
                ||
                dy >= boundary
                ||
                dz >= boundary;
    }

    @EventHandler
    public void onEncounterMobDeath(
            EntityDeathEvent event
    ) {

        UUID mobId =
                event.getEntity()
                        .getUniqueId();

        Integer stage =
                encounterMobs.remove(
                        mobId
                );

        if (stage == null) {

            return;
        }

        ShrineEncounter encounter =
                encounters.get(
                        stage
                );

        if (encounter == null) {

            return;
        }

        encounter.remainingMobs.remove(
                mobId
        );

        int remaining =
                encounter.remainingMobs
                        .size();

        for (UUID playerId :
                encounter.trappedPlayers) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player == null
                    ||
                    !player.isOnline()) {

                continue;
            }

            player.spigot()
                    .sendMessage(
                            ChatMessageType.ACTION_BAR,
                            TextComponent.fromLegacyText(
                                    ChatColor.RED
                                            +
                                            "Shrine Guardians Remaining: "
                                            +
                                            ChatColor.WHITE
                                            +
                                            remaining
                            )
                    );
        }

        if (remaining > 0) {

            return;
        }

        completeShrineEncounter(
                encounter
        );
    }

    @EventHandler
    public void onEncounterPlayerMove(
            PlayerMoveEvent event
    ) {

        if (event.getTo() == null) {

            return;
        }

        Player player =
                event.getPlayer();

        ShrineEncounter encounter =
                findEncounterForPlayer(
                        player.getUniqueId()
                );

        if (encounter == null) {

            return;
        }

        Location to =
                event.getTo();

        Location center =
                encounter.center;

        /*
         * Different world = definitely outside.
         */
        if (to.getWorld()
                !=
                center.getWorld()) {

            event.setTo(
                    event.getFrom()
            );

            return;
        }

        /*
         * Exact invisible cube:
         *
         * X: center ± 15
         * Y: center ± 15
         * Z: center ± 15
         */
        boolean outside =
                Math.abs(
                        to.getX()
                                -
                                center.getX()
                )
                        >
                        SHRINE_ARENA_HALF_SIZE

                        ||

                        Math.abs(
                                to.getY()
                                        -
                                        center.getY()
                        )
                                >
                                SHRINE_ARENA_HALF_SIZE

                        ||

                        Math.abs(
                                to.getZ()
                                        -
                                        center.getZ()
                        )
                                >
                                SHRINE_ARENA_HALF_SIZE;

        if (!outside) {

            return;
        }

        /*
         * Invisible wall.
         */
        event.setTo(
                event.getFrom()
        );

        player.spigot()
                .sendMessage(
                        ChatMessageType.ACTION_BAR,
                        TextComponent.fromLegacyText(
                                ChatColor.DARK_RED
                                        +
                                        "The shrine barrier blocks your escape."
                        )
                );
    }

    private ShrineEncounter findEncounterForPlayer(
            UUID playerId
    ) {

        for (ShrineEncounter encounter :
                encounters.values()) {

            if (encounter.trappedPlayers
                    .contains(
                            playerId
                    )) {

                return encounter;
            }
        }

        return null;
    }

    private void completeShrineEncounter(
            ShrineEncounter encounter
    ) {

        encounters.remove(
                encounter.stage
        );

        cleanupEncounterMobs(
                encounter
        );

        World world =
                encounter.center
                        .getWorld();

        world.playSound(
                encounter.center,
                Sound.UI_TOAST_CHALLENGE_COMPLETE,
                2.0f,
                0.8f
        );

        world.spawnParticle(
                Particle.TOTEM_OF_UNDYING,
                encounter.center
                        .clone()
                        .add(
                                0,
                                2,
                                0
                        ),
                80,
                3,
                2,
                3,
                0.15
        );

        for (UUID playerId :
                encounter.trappedPlayers) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player == null
                    ||
                    !player.isOnline()) {

                continue;
            }

            player.sendTitle(
                    ChatColor.GOLD
                            +
                            "AREA UNSEALED",
                    ChatColor.GRAY
                            +
                            "All shrine guardians are dead.",
                    5,
                    40,
                    10
            );
        }

        rollShrineRewards();

        /*
         * ========================================
         * STORY COMPASS PROGRESSION
         * ========================================
         */

        StoryCompassManager compassManager =
                plugin.getCompassManager();

        if (compassManager != null) {

            int nextStage =
                    encounter.stage
                            +
                            1;

            if (nextStage <= 5) {

                compassManager.issueStoryCompass(
                        nextStage
                );
            }
        }

        /*
         * ========================================
         * ORIGINAL 25% CURSE ROLL
         * ========================================
         *
         * Happens after surviving the shrine encounter.
         */

        if (ThreadLocalRandom
                .current()
                .nextDouble()
                <
                CURSE_CHANCE) {

            applyCurse(
                    encounter.center
            );

            Bukkit.broadcastMessage(
                    ChatColor.DARK_RED.toString()
                            +
                            ChatColor.BOLD
                            +
                            "The shrine releases a permanent curse!"
            );

        } else {

            for (UUID playerId :
                    encounter.trappedPlayers) {

                Player player =
                        Bukkit.getPlayer(
                                playerId
                        );

                if (player != null
                        &&
                        player.isOnline()) {

                    player.sendMessage(
                            ChatColor.GRAY
                                    +
                                    "The shrine's curse fails to take hold."
                    );
                }
            }
        }
    }

    private void cleanupEncounterMobs(
            ShrineEncounter encounter
    ) {

        for (UUID mobId :
                new HashSet<>(
                        encounter.remainingMobs
                )) {

            encounterMobs.remove(
                    mobId
            );

            Entity entity =
                    Bukkit.getEntity(
                            mobId
                    );

            if (entity != null
                    &&
                    entity.isValid()) {

                entity.remove();
            }
        }

        encounter.remainingMobs.clear();
    }


    /*
     * ========================================
     * HEART CURSE
     * ========================================
     */

    private void applyCurse(
            Location center
    ) {

        double radiusSquared =
                CURSE_RADIUS
                        *
                        CURSE_RADIUS;

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            center
                    )
                    >
                    radiusSquared) {

                continue;
            }

            UUID id =
                    player.getUniqueId();

            int loss =
                    plugin.getConfig()
                            .getInt(
                                    heartPath(
                                            id
                                    ),
                                    0
                            );

            loss++;

            plugin.getConfig()
                    .set(
                            heartPath(
                                    id
                            ),
                            loss
                    );

            applyPermanentHeartLoss(
                    player
            );

            player.sendMessage(
                    ChatColor.DARK_RED
                            +
                            "The shrine permanently removed one of your hearts."
            );

            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WITHER_HURT,
                    2.0f,
                    0.6f
            );
        }

        plugin.saveConfig();
    }

    /*
     * ========================================
     * PLAYER JOIN
     * ========================================
     */

    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        Bukkit.getScheduler()
                .runTask(
                        plugin,
                        () ->
                                applyPermanentHeartLoss(
                                        event.getPlayer()
                                )
                );
    }

    private void applyPermanentHeartLoss(
            Player player
    ) {

        int lostHearts =
                plugin.getConfig()
                        .getInt(
                                heartPath(
                                        player.getUniqueId()
                                ),
                                0
                        );

        AttributeInstance attribute =
                player.getAttribute(
                        Attribute.MAX_HEALTH
                );

        if (attribute == null) {
            return;
        }

        double maximum =
                20.0
                        -
                        lostHearts
                                *
                                HEALTH_PER_HEART;

        maximum =
                Math.max(
                        MINIMUM_HEALTH,
                        maximum
                );

        attribute.setBaseValue(
                maximum
        );

        if (player.getHealth()
                >
                maximum) {

            player.setHealth(
                    maximum
            );
        }
    }

    /*
     * ========================================
     * REMOVE
     * ========================================
     */

    public void removeShrine(
            int stage
    ) {

        ShrineInstance shrine =
                shrines.remove(
                        stage
                );

        if (shrine == null) {
            return;
        }

        if (shrine.hitbox != null) {

            HITBOX_REGISTRY.remove(
                    shrine.hitbox
                            .getUniqueId()
            );
        }

        for (int i =
             shrine.entities.size()
                     -
                     1;
             i >= 0;
             i--) {

            Entity entity =
                    shrine.entities.get(
                            i
                    );

            if (entity != null
                    &&
                    entity.isValid()) {

                entity.remove();
            }
        }
    }

    private void removeTaggedShrineEntitiesNear(
            Location center
    ) {

        if (center == null
                ||
                center.getWorld()
                        ==
                        null) {

            return;
        }

        for (Entity entity :
                new ArrayList<>(
                        center.getWorld()
                                .getNearbyEntities(
                                        center,
                                        12,
                                        12,
                                        12
                                )
                )) {

            Set<String> tags =
                    entity.getScoreboardTags();

            if (tags.contains(
                    ROOT_TAG
            )
                    ||
                    tags.contains(
                            PART_TAG
                    )
                    ||
                    tags.contains(
                            HITBOX_TAG
                    )
                    ||
                    tags.contains(
                            HEALTH_TAG
                    )) {

                HITBOX_REGISTRY.remove(
                        entity.getUniqueId()
                );

                entity.remove();
            }
        }
    }

    private void removeTaggedShrines() {

        HITBOX_REGISTRY.clear();

        for (World world :
                Bukkit.getWorlds()) {

            for (Entity entity :
                    new ArrayList<>(
                            world.getEntities()
                    )) {

                if (entity
                        .getScoreboardTags()
                        .contains(
                                ROOT_TAG
                        )
                        ||
                        entity
                                .getScoreboardTags()
                                .contains(
                                        PART_TAG
                                )
                        ||
                        entity
                                .getScoreboardTags()
                                .contains(
                                        HITBOX_TAG
                                )
                        ||
                        entity
                                .getScoreboardTags()
                                .contains(
                                        HEALTH_TAG
                                )) {

                    entity.remove();
                }
            }
        }

        shrines.clear();
    }

    public void shutdown() {

        /*
         * Remove any active shrine-fight mobs first.
         */
        for (ShrineEncounter encounter :
                new ArrayList<>(
                        encounters.values()
                )) {

            cleanupEncounterMobs(
                    encounter
            );
        }

        encounters.clear();

        encounterMobs.clear();

        /*
         * Then remove shrine displays, hitboxes,
         * and health tags.
         */
        removeTaggedShrines();
    }

    /*
     * ========================================
     * CONFIG
     * ========================================
     */

    private String shrinePath(
            int stage
    ) {

        return "story.shrines."
                +
                stage;
    }

    private String heartPath(
            UUID playerId
    ) {

        return "story.permanent-heart-loss."
                +
                playerId;
    }

    private void saveShrineLocation(
            int stage,
            Location location
    ) {

        String base =
                shrinePath(
                        stage
                );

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
                        base + ".broken",
                        false
                );

        plugin.saveConfig();
    }

    private Location loadShrineLocation(
            int stage
    ) {

        String base =
                shrinePath(
                        stage
                );

        if (plugin.getConfig()
                .getBoolean(
                        base + ".broken",
                        false
                )) {

            return null;
        }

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
                        )
        );
    }
}