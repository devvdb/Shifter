package org.spud114.shifter.story;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spud114.shifter.Shifter;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Boss 1 after the Crawler-wave puzzle.
 *
 * This is the old Crawler boss model repurposed as a lava /
 * squid-like boss:
 *
 * - NO planted/procedural legs.
 * - Three configurable lava pits.
 * - Jumps from pit to pit once per minute.
 * - Grab/drag attack.
 * - Airborne magma spray + expanding jump-over ring.
 * - Bow/crossbow/snowball vulnerability in the airborne attack.
 * - Snowballs deal much more damage.
 */
public class LavaCrawlerBossManager
        implements Listener {

    private static final String BASE =
            "story.lava-crawler";

    private static final String PITS =
            BASE + ".pits";

    private static final String COMPLETED =
            BASE + ".completed";

    private static final String BONUS_HEARTS =
            "story.bonus-hearts";

    private static final String TAG =
            "shifter_lava_crawler";

    private static final double MAX_HEALTH =
            700.0;

    private static final int PIT_WAIT_TICKS =
            20 * 60;

    private static final int RISE_TICKS =
            30;

    private static final int GRAB_HOLD_TICKS =
            20 * 5;

    private static final int TRAVEL_TICKS =
            45;

    private static final int AIR_HOLD_TICKS =
            20 * 7;

    private static final int RING_TICKS =
            44;

    private static final double ATTACK_HEIGHT =
            10.0;

    private static final double GRAB_RANGE =
            20.0;

    private static final double RING_MAX_RADIUS =
            30.0;

    private static final double RING_DAMAGE =
            8.0;

    private static final double BOW_DAMAGE =
            8.0;

    private static final double CROSSBOW_DAMAGE =
            11.0;

    private static final double SNOWBALL_DAMAGE =
            30.0;

    private static final double MODEL_SCALE =
            5.5;

    private record ModelPart(
            Material material,
            double tx,
            double ty,
            double tz,
            double sx,
            double sy,
            double sz,
            double yaw,
            int legGroup,
            int legDepth
    ) {
    }

    /*
     * Same model as the earlier Great Crawler.
     *
     * The difference is locomotion: these "legs" now trail and
     * undulate like squid limbs. They never plant on terrain.
     */
    private static final List<ModelPart> MODEL =
            List.of(
                    new ModelPart(Material.NETHERITE_BLOCK,-0.875,0,-0.1875,.3,.3,.3,75,0,0),
                    new ModelPart(Material.NETHERITE_BLOCK,-0.754375,.25,-0.155,.3,.3,.3,75,0,1),
                    new ModelPart(Material.NETHERITE_BLOCK,-0.63375,.5,-0.123125,.3,.3,.3,75,0,2),
                    new ModelPart(Material.NETHERITE_BLOCK,-0.5125,.75,-0.09,.3,.3,.3,75,0,3),

                    new ModelPart(Material.NETHERITE_BLOCK,.425625,0,.81,.3,.3,.3,-160.75,1,0),
                    new ModelPart(Material.NETHERITE_BLOCK,.384375,.268125,.691875,.3,.3,.3,-160.75,1,1),
                    new ModelPart(Material.NETHERITE_BLOCK,.343125,.57625,.574375,.3,.3,.3,-160.75,1,2),
                    new ModelPart(Material.NETHERITE_BLOCK,.301875,.928125,.45625,.3,.3,.3,-160.75,1,3),

                    new ModelPart(Material.NETHERITE_BLOCK,.726875,0,-.66625,.3,.3,.3,-60,2,0),
                    new ModelPart(Material.NETHERITE_BLOCK,.61875,.25,-.60375,.3,.3,.3,-60,2,1),
                    new ModelPart(Material.NETHERITE_BLOCK,.513125,.5,-.54125,.3,.3,.3,-60,2,2),

                    new ModelPart(Material.RESIN_BRICKS,.125,1.1875,-.375,.4875,.6125,.4875,-60,-1,0),
                    new ModelPart(Material.RESIN_BRICKS,.125,1,-.3125,.3625,.6125,.3625,-60,-1,0),

                    new ModelPart(Material.NETHERITE_BLOCK,.375,.76625,-.4375,.3,.3,.3,-60,2,3)
            );

    private enum State {
        SUBMERGED,
        RISING_GRAB,
        GRAB_HOLD,
        DRAGGING,
        RISING_AIR,
        AIRBORNE,
        RING,
        TRAVEL,
        DYING,
        DEAD
    }

    private static final class RenderedPart {

        final ModelPart definition;

        final BlockDisplay display;

        RenderedPart(
                ModelPart definition,
                BlockDisplay display
        ) {

            this.definition =
                    definition;

            this.display =
                    display;
        }
    }

    private final Shifter plugin;

    private final NamespacedKey setterKey;

    private final List<RenderedPart> parts =
            new ArrayList<>();

    private final Set<UUID> participants =
            new HashSet<>();

    private Interaction hitbox;

    private BossBar bossBar;

    private State state =
            State.DEAD;

    private double health =
            MAX_HEALTH;

    private int stateTicks;

    private int currentPit =
            1;

    private int targetPit =
            2;

    private int jumpNumber;

    private Location bossLocation;

    private Location stateStart;

    private UUID grabbedPlayer;

    private boolean grabBroken;

    private int ringHitGeneration;

    private final Map<UUID, Integer> lastRingHit =
            new HashMap<>();

    private double animationPhase;

    public LavaCrawlerBossManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.setterKey =
                new NamespacedKey(
                        plugin,
                        "lava_crawler_pit_setter"
                );
    }

    /*
     * ========================================
     * PIT SETTERS
     * ========================================
     */

    public void givePitSetter(
            Player player,
            int pit
    ) {

        if (pit < 1
                ||
                pit > 3) {

            return;
        }

        ItemStack item =
                new ItemStack(
                        Material.STICK
                );

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return;
        }

        meta.setDisplayName(
                "§6§lLava Pit "
                        +
                        pit
                        +
                        " Setter"
        );

        meta.setLore(
                List.of(
                        "§7Right-click the center lava block",
                        "§7for Lava Pit "
                                +
                                pit
                                +
                                "."
                )
        );

        meta.getPersistentDataContainer()
                .set(
                        setterKey,
                        PersistentDataType.INTEGER,
                        pit
                );

        item.setItemMeta(
                meta
        );

        player.getInventory()
                .addItem(
                        item
                );
    }

    @EventHandler
    public void onPitSetterUse(
            PlayerInteractEvent event
    ) {

        if (event.getHand()
                !=
                EquipmentSlot.HAND
                ||
                event.getAction()
                        !=
                        Action.RIGHT_CLICK_BLOCK
                ||
                event.getClickedBlock()
                        ==
                        null) {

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

        Integer pit =
                meta.getPersistentDataContainer()
                        .get(
                                setterKey,
                                PersistentDataType.INTEGER
                        );

        if (pit == null) {
            return;
        }

        event.setCancelled(
                true
        );

        Location location =
                event.getClickedBlock()
                        .getLocation()
                        .add(
                                0.5,
                                0.5,
                                0.5
                        );

        saveLocation(
                PITS
                        +
                        "."
                        +
                        pit,
                location
        );

        event.getPlayer()
                .sendMessage(
                        "§aLava Pit "
                                +
                                pit
                                +
                                " saved at "
                                +
                                location.getBlockX()
                                +
                                ", "
                                +
                                location.getBlockY()
                                +
                                ", "
                                +
                                location.getBlockZ()
                );
    }

    /*
     * ========================================
     * START
     * ========================================
     */

    public boolean debugStartBoss(
            Player player
    ) {

        if (!allPitsConfigured()) {

            player.sendMessage(
                    "§cConfigure all three lava pits first."
            );

            return false;
        }

        participants.clear();

        for (Player participant :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {

            participants.add(
                    participant.getUniqueId()
            );
        }

        participants.add(
                player.getUniqueId()
        );

        startBoss();

        return true;
    }

    public void phasePlayersAndStart(
            Collection<UUID> playerIds
    ) {

        if (!allPitsConfigured()) {

            plugin.getLogger()
                    .warning(
                            "Boss 1 cannot start: all three lava pits are not configured."
                    );

            return;
        }

        participants.clear();

        participants.addAll(
                playerIds
        );

        for (Player player :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {

            participants.add(
                    player.getUniqueId()
            );
        }

        Location center =
                arenaCenter();

        if (center == null) {
            return;
        }

        List<Player> online =
                onlineParticipants();

        if (online.isEmpty()) {

            startBoss();

            return;
        }

        Map<UUID, Location> starts =
                new HashMap<>();

        Map<UUID, Location> ends =
                new HashMap<>();

        for (int i = 0;
             i < online.size();
             i++) {

            Player player =
                    online.get(
                            i
                    );

            starts.put(
                    player.getUniqueId(),
                    player.getLocation()
                            .clone()
            );

            double angle =
                    online.size()
                            <=
                            1
                            ?
                            0
                            :
                            Math.PI
                            *
                            2
                            *
                            i
                            /
                                    online.size();

            Location end =
                    findSafeArenaSpot(
                            center.clone()
                                    .add(
                                            Math.cos(
                                                    angle
                                            )
                                                    *
                                                    8,
                                            0,
                                            Math.sin(
                                                    angle
                                            )
                                                    *
                                                    8
                                    )
                    );

            ends.put(
                    player.getUniqueId(),
                    end
            );

            player.setInvulnerable(
                    true
            );

            player.sendTitle(
                    "§6§lTHE HEAT BELOW",
                    "§7The chamber pulls you downward.",
                    6,
                    45,
                    10
            );
        }

        new BukkitRunnable() {

            private int step;

            private static final int DURATION =
                    65;

            @Override
            public void run() {

                step++;

                double t =
                        Math.min(
                                1.0,
                                step
                                        /
                                        (double) DURATION
                        );

                double eased =
                        t
                                *
                                t
                                *
                                (
                                        3
                                                -
                                                2
                                                        *
                                                        t
                                );

                for (Player player :
                        online) {

                    if (!player.isOnline()) {
                        continue;
                    }

                    Location start =
                            starts.get(
                                    player.getUniqueId()
                            );

                    Location end =
                            ends.get(
                                    player.getUniqueId()
                            );

                    if (start == null
                            ||
                            end == null) {

                        continue;
                    }

                    double wobble =
                            Math.sin(
                                    Math.PI
                                            *
                                            t
                            )
                                    *
                                    0.40;

                    double angle =
                            step
                                    *
                                    0.45;

                    Location next =
                            new Location(
                                    end.getWorld(),
                                    lerp(
                                            start.getX(),
                                            end.getX(),
                                            eased
                                    )
                                            +
                                            Math.cos(
                                                    angle
                                            )
                                                    *
                                                    wobble,
                                    lerp(
                                            start.getY(),
                                            end.getY(),
                                            eased
                                    ),
                                    lerp(
                                            start.getZ(),
                                            end.getZ(),
                                            eased
                                    )
                                            +
                                            Math.sin(
                                                    angle
                                            )
                                                    *
                                                    wobble,
                                    end.getYaw(),
                                    end.getPitch()
                            );

                    player.teleport(
                            next
                    );

                    player.setFallDistance(
                            0
                    );
                }

                if (step
                        <
                        DURATION) {

                    return;
                }

                cancel();

                for (Player player :
                        online) {

                    if (!player.isOnline()) {
                        continue;
                    }

                    Location end =
                            ends.get(
                                    player.getUniqueId()
                            );

                    if (end != null) {

                        player.teleport(
                                end
                        );
                    }

                    player.setInvulnerable(
                            false
                    );

                    player.setFallDistance(
                            0
                    );
                }

                startBoss();
            }
        }.runTaskTimer(
                plugin,
                1L,
                1L
        );
    }

    private void startBoss() {

        removeBossEntities();

        health =
                MAX_HEALTH;

        currentPit =
                1;

        targetPit =
                2;

        jumpNumber =
                0;

        state =
                State.SUBMERGED;

        stateTicks =
                0;

        grabbedPlayer =
                null;

        grabBroken =
                false;

        Location pit =
                getPit(
                        currentPit
                );

        bossLocation =
                pit.clone()
                        .add(
                                0,
                                -2.5,
                                0
                        );

        spawnBossModel(
                bossLocation
        );

        bossBar =
                Bukkit.createBossBar(
                        "LAVA CRAWLER",
                        BarColor.RED,
                        BarStyle.SEGMENTED_10
                );

        bossBar.setVisible(
                true
        );

        updateBossBar();

        broadcastTitle(
                "§6§lLAVA CRAWLER",
                "§7Something moves beneath the magma."
        );

        pit.getWorld()
                .playSound(
                        pit,
                        Sound.ENTITY_WARDEN_EMERGE,
                        2.2f,
                        0.6f
                );
    }

    /*
     * ========================================
     * MAIN TICK
     * ========================================
     */

    public void tick() {

        if (state
                ==
                State.DEAD) {

            return;
        }

        stateTicks++;

        animationPhase +=
                0.16;

        switch (state) {

            case SUBMERGED ->
                    tickSubmerged();

            case RISING_GRAB ->
                    tickRisingGrab();

            case GRAB_HOLD ->
                    tickGrabHold();

            case DRAGGING ->
                    tickDragging();

            case RISING_AIR ->
                    tickRisingAir();

            case AIRBORNE ->
                    tickAirborne();

            case RING ->
                    tickRing();

            case TRAVEL ->
                    tickTravel();

            case DYING ->
                    tickDying();

            case DEAD -> {
            }
        }

        if (state
                !=
                State.DEAD) {

            updateBossVisual();

            updateBossBar();
        }
    }

    private void tickSubmerged() {

        if (stateTicks
                <
                PIT_WAIT_TICKS) {

            if (stateTicks % 40
                    ==
                    0) {

                Location pit =
                        getPit(
                                currentPit
                        );

                pit.getWorld()
                        .spawnParticle(
                                Particle.LAVA,
                                pit,
                                12,
                                1.5,
                                0.3,
                                1.5,
                                0.05
                        );
            }

            return;
        }

        beginJump();
    }

    private void beginJump() {

        jumpNumber++;

        targetPit =
                chooseDifferentPit(
                        currentPit
                );

        boolean grabEligibleJump =
                jumpNumber % 2
                        ==
                        1;

        Player grabTarget =
                grabEligibleJump
                        &&
                        ThreadLocalRandom.current()
                                .nextDouble()
                                <
                                0.50
                        ?
                        randomPlayerWithin(
                                getPit(
                                        currentPit
                                ),
                                GRAB_RANGE
                        )
                        :
                        null;

        stateTicks =
                0;

        stateStart =
                bossLocation.clone();

        if (grabTarget != null) {

            grabbedPlayer =
                    grabTarget.getUniqueId();

            grabBroken =
                    false;

            state =
                    State.RISING_GRAB;

            broadcast(
                    "§4The Lava Crawler reaches for "
                            +
                            grabTarget.getName()
                            +
                            "!"
            );

        } else {

            state =
                    State.RISING_AIR;

            broadcast(
                    "§6The Lava Crawler erupts from the pit!"
            );
        }
    }

    private void tickRisingGrab() {

        Location pit =
                getPit(
                        currentPit
                );

        double t =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double) RISE_TICKS
                );

        bossLocation =
                interpolate(
                        stateStart,
                        pit.clone()
                                .add(
                                        0,
                                        ATTACK_HEIGHT,
                                        0
                                ),
                        smoothStep(
                                t
                        )
                );

        if (stateTicks
                >=
                RISE_TICKS) {

            state =
                    State.GRAB_HOLD;

            stateTicks =
                    0;

            Player grabbed =
                    Bukkit.getPlayer(
                            grabbedPlayer
                    );

            if (grabbed != null
                    &&
                    grabbed.isOnline()) {

                grabbed.sendTitle(
                        "§4§lGRABBED",
                        "§cHit it with your sword before it dives!",
                        4,
                        45,
                        8
                );
            }
        }
    }

    private void tickGrabHold() {

        Player grabbed =
                Bukkit.getPlayer(
                        grabbedPlayer
                );

        if (grabbed == null
                ||
                !grabbed.isOnline()
                ||
                grabBroken) {

            releaseGrab();

            beginTravelWithoutAttack();

            return;
        }

        Location hold =
                bossLocation.clone()
                        .add(
                                0,
                                -1.2,
                                0
                        );

        grabbed.teleport(
                hold
        );

        grabbed.setFallDistance(
                0
        );

        if (stateTicks
                <
                GRAB_HOLD_TICKS) {

            return;
        }

        state =
                State.DRAGGING;

        stateTicks =
                0;

        stateStart =
                bossLocation.clone();

        broadcast(
                "§4The Lava Crawler dives with "
                        +
                        grabbed.getName()
                        +
                        "!"
        );
    }

    private void tickDragging() {

        Location target =
                getPit(
                        targetPit
                )
                        .clone()
                        .add(
                                0,
                                -1.3,
                                0
                        );

        double t =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double) TRAVEL_TICKS
                );

        bossLocation =
                arcTravel(
                        stateStart,
                        target,
                        t,
                        5.0
                );

        Player grabbed =
                Bukkit.getPlayer(
                        grabbedPlayer
                );

        if (grabbed != null
                &&
                grabbed.isOnline()) {

            grabbed.teleport(
                    bossLocation.clone()
                            .add(
                                    0,
                                    -1.0,
                                    0
                            )
            );

            grabbed.setFallDistance(
                    0
            );
        }

        if (stateTicks
                <
                TRAVEL_TICKS) {

            return;
        }

        /*
         * Release the player in/just above the destination
         * lava pit. From here natural lava damage applies and
         * they have to get themselves out.
         */
        if (grabbed != null
                &&
                grabbed.isOnline()) {

            grabbed.teleport(
                    getPit(
                            targetPit
                    )
                            .clone()
                            .add(
                                    0,
                                    0.25,
                                    0
                            )
            );

            grabbed.setFallDistance(
                    0
            );
        }

        grabbedPlayer =
                null;

        finishAtTargetPit();
    }

    private void tickRisingAir() {

        Location pit =
                getPit(
                        currentPit
                );

        double t =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double) RISE_TICKS
                );

        bossLocation =
                interpolate(
                        stateStart,
                        pit.clone()
                                .add(
                                        0,
                                        ATTACK_HEIGHT,
                                        0
                                ),
                        smoothStep(
                                t
                        )
                );

        if (stateTicks
                >=
                RISE_TICKS) {

            state =
                    State.AIRBORNE;

            stateTicks =
                    0;

            broadcast(
                    "§e§lAIRBORNE! §fBows and snowballs can hurt it now."
            );
        }
    }

    private void tickAirborne() {

        /*
         * Float upright with a slight squid-like pulse.
         */
        bossLocation.add(
                0,
                Math.sin(
                        animationPhase
                )
                        *
                        0.018,
                0
        );

        if (stateTicks
                ==
                20
                ||
                stateTicks
                        ==
                        55) {

            magmaSpray();
        }

        if (stateTicks
                <
                AIR_HOLD_TICKS) {

            return;
        }

        state =
                State.RING;

        stateTicks =
                0;

        ringHitGeneration++;

        broadcast(
                "§c§lJUMP THE RING!"
        );
    }

    private void tickRing() {

        double t =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double) RING_TICKS
                );

        double radius =
                1.0
                        +
                        (
                                RING_MAX_RADIUS
                                        -
                                        1.0
                        )
                                *
                                t;

        Location center =
                bossLocation.clone();

        double floorY =
                arenaFloorY();

        renderRing(
                center,
                floorY + 0.35,
                radius
        );

        damageRingCrossings(
                center,
                floorY,
                radius
        );

        if (stateTicks
                <
                RING_TICKS) {

            return;
        }

        beginTravelWithoutAttack();
    }

    private void beginTravelWithoutAttack() {

        state =
                State.TRAVEL;

        stateTicks =
                0;

        stateStart =
                bossLocation.clone();
    }

    private void tickTravel() {

        Location target =
                getPit(
                        targetPit
                )
                        .clone()
                        .add(
                                0,
                                -2.5,
                                0
                        );

        double t =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double) TRAVEL_TICKS
                );

        bossLocation =
                arcTravel(
                        stateStart,
                        target,
                        t,
                        5.5
                );

        if (stateTicks
                <
                TRAVEL_TICKS) {

            return;
        }

        finishAtTargetPit();
    }

    private void finishAtTargetPit() {

        currentPit =
                targetPit;

        bossLocation =
                getPit(
                        currentPit
                )
                        .clone()
                        .add(
                                0,
                                -2.5,
                                0
                        );

        state =
                State.SUBMERGED;

        stateTicks =
                0;

        getPit(
                currentPit
        )
                .getWorld()
                .playSound(
                        getPit(
                                currentPit
                        ),
                        Sound.ENTITY_GENERIC_SPLASH,
                        2.0f,
                        0.5f
                );
    }

    /*
     * ========================================
     * GRAB BREAK
     * ========================================
     */

    @EventHandler(
            ignoreCancelled = true
    )
    public void onMeleeHit(
            EntityDamageByEntityEvent event
    ) {

        if (hitbox == null
                ||
                !hitbox.isValid()
                ||
                !event.getEntity()
                        .getUniqueId()
                        .equals(
                                hitbox.getUniqueId()
                        )) {

            return;
        }

        event.setCancelled(
                true
        );

        if (!(event.getDamager()
                instanceof Player player)) {

            return;
        }

        Material weapon =
                player.getInventory()
                        .getItemInMainHand()
                        .getType();

        boolean sword =
                weapon.name()
                        .endsWith(
                                "_SWORD"
                        );

        if (state
                ==
                State.GRAB_HOLD) {

            if (!sword) {

                player.sendMessage(
                        "§cUse a sword to break the grab."
                );

                return;
            }

            grabBroken =
                    true;

            player.sendMessage(
                    "§aThe Lava Crawler releases its victim!"
            );

            bossLocation
                    .getWorld()
                    .playSound(
                            bossLocation,
                            Sound.ENTITY_SPIDER_HURT,
                            1.5f,
                            0.75f
                    );

            return;
        }

        player.sendMessage(
                "§cIts body cannot be damaged with melee attacks."
        );
    }

    private void releaseGrab() {

        Player grabbed =
                Bukkit.getPlayer(
                        grabbedPlayer
                );

        if (grabbed != null
                &&
                grabbed.isOnline()) {

            grabbed.setFallDistance(
                    0
            );

            grabbed.setVelocity(
                    new Vector(
                            0,
                            0.4,
                            0
                    )
            );
        }

        grabbedPlayer =
                null;

        grabBroken =
                false;
    }

    /*
     * ========================================
     * AIR PROJECTILE DAMAGE
     * ========================================
     */

    @EventHandler
    public void onProjectileHit(
            ProjectileHitEvent event
    ) {

        if (hitbox == null
                ||
                !hitbox.isValid()
                ||
                event.getHitEntity()
                        ==
                        null
                ||
                !event.getHitEntity()
                        .getUniqueId()
                        .equals(
                                hitbox.getUniqueId()
                        )) {

            return;
        }

        if (state
                !=
                State.AIRBORNE
                &&
                state
                        !=
                        State.RING) {

            return;
        }

        double damage;

        if (event.getEntity()
                instanceof Snowball) {

            damage =
                    SNOWBALL_DAMAGE;

        } else if (event.getEntity()
                instanceof AbstractArrow arrow) {

            if (!(arrow.getShooter()
                    instanceof Player)) {

                return;
            }

            /*
             * Crossbow arrows are difficult to distinguish
             * after launch without tagging the shoot event.
             * The current combat intent is preserved by
             * treating normal arrows as bow damage. If your
             * existing projectile tagger is present it can be
             * extended later for exact crossbow damage.
             */
            damage =
                    BOW_DAMAGE;

        } else {

            return;
        }

        damageBoss(
                damage
        );

        event.getEntity()
                .remove();
    }

    public void damageFromCrossbow(
            double damage
    ) {

        if (state
                ==
                State.AIRBORNE
                ||
                state
                        ==
                        State.RING) {

            damageBoss(
                    damage <= 0
                            ?
                            CROSSBOW_DAMAGE
                            :
                            damage
            );
        }
    }

    private void damageBoss(
            double damage
    ) {

        health =
                Math.max(
                        0,
                        health
                                -
                                damage
                );

        bossLocation
                .getWorld()
                .spawnParticle(
                        Particle.DAMAGE_INDICATOR,
                        bossLocation,
                        14,
                        2.5,
                        2.5,
                        2.5,
                        0.04
                );

        bossLocation
                .getWorld()
                .playSound(
                        bossLocation,
                        Sound.ENTITY_SPIDER_HURT,
                        1.4f,
                        0.6f
                );

        if (health
                <=
                0) {

            beginDeath();
        }
    }

    /*
     * ========================================
     * MAGMA + RING
     * ========================================
     */

    private void magmaSpray() {

        World world =
                bossLocation.getWorld();

        world.playSound(
                bossLocation,
                Sound.BLOCK_LAVA_POP,
                2.5f,
                0.55f
        );

        for (int i = 0;
             i < 96;
             i++) {

            double yaw =
                    ThreadLocalRandom.current()
                            .nextDouble(
                                    Math.PI
                                            *
                                            2
                            );

            double pitch =
                    ThreadLocalRandom.current()
                            .nextDouble(
                                    -0.35,
                                    0.55
                            );

            Vector direction =
                    new Vector(
                            Math.cos(
                                    yaw
                            ),
                            pitch,
                            Math.sin(
                                    yaw
                            )
                    )
                            .normalize()
                            .multiply(
                                    ThreadLocalRandom.current()
                                            .nextDouble(
                                                    0.4,
                                                    1.2
                                            )
                            );

            world.spawnParticle(
                    Particle.LAVA,
                    bossLocation.clone()
                            .add(
                                    direction
                            ),
                    2,
                    0.1,
                    0.1,
                    0.1,
                    0.02
            );
        }
    }

    private void renderRing(
            Location center,
            double y,
            double radius
    ) {

        World world =
                center.getWorld();

        int points =
                Math.max(
                        30,
                        (int) (
                                radius
                                        *
                                        4
                        )
                );

        for (int i = 0;
             i < points;
             i++) {

            double angle =
                    Math.PI
                            *
                            2
                            *
                            i
                            /
                            points;

            Location point =
                    new Location(
                            world,
                            center.getX()
                                    +
                                    Math.cos(
                                            angle
                                    )
                                            *
                                            radius,
                            y,
                            center.getZ()
                                    +
                                    Math.sin(
                                            angle
                                    )
                                            *
                                            radius
                    );

            world.spawnParticle(
                    Particle.FLAME,
                    point,
                    1,
                    0,
                    0,
                    0,
                    0
            );
        }
    }

    private void damageRingCrossings(
            Location center,
            double floorY,
            double radius
    ) {

        for (Player player :
                onlineParticipants()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            Vector flat =
                    player.getLocation()
                            .toVector()
                            .subtract(
                                    center.toVector()
                            );

            flat.setY(
                    0
            );

            double distance =
                    flat.length();

            if (Math.abs(
                    distance
                            -
                            radius
            )
                    >
                    1.25) {

                continue;
            }

            if (lastRingHit.getOrDefault(
                    player.getUniqueId(),
                    -1
            )
                    ==
                    ringHitGeneration) {

                continue;
            }

            /*
             * Jumping raises the player's feet enough to clear
             * the low horizontal ring.
             */
            boolean jumped =
                    player.getLocation()
                            .getY()
                            >
                            floorY
                                    +
                                    1.05;

            if (jumped) {
                continue;
            }

            lastRingHit.put(
                    player.getUniqueId(),
                    ringHitGeneration
            );

            player.damage(
                    RING_DAMAGE
            );

            player.setVelocity(
                    player.getVelocity()
                            .add(
                                    new Vector(
                                            0,
                                            0.28,
                                            0
                                    )
                            )
            );
        }
    }

    /*
     * ========================================
     * DEATH + REWARDS
     * ========================================
     */

    private void beginDeath() {

        if (state
                ==
                State.DYING
                ||
                state
                        ==
                        State.DEAD) {

            return;
        }

        releaseGrab();

        state =
                State.DYING;

        stateTicks =
                0;

        broadcastTitle(
                "§6§lLAVA CRAWLER DEFEATED",
                "§7The magma goes still."
        );
    }

    private void tickDying() {

        bossLocation.add(
                0,
                0.06,
                0
        );

        if (stateTicks % 2
                ==
                0) {

            bossLocation
                    .getWorld()
                    .spawnParticle(
                            Particle.LAVA,
                            bossLocation,
                            10,
                            3,
                            2,
                            3,
                            0.05
                    );
        }

        if (stateTicks
                <
                50) {

            return;
        }

        bossLocation
                .getWorld()
                .spawnParticle(
                        Particle.EXPLOSION_EMITTER,
                        bossLocation,
                        8,
                        4,
                        3,
                        4,
                        0
                );

        bossLocation
                .getWorld()
                .playSound(
                        bossLocation,
                        Sound.ENTITY_WARDEN_DEATH,
                        3.5f,
                        0.7f
                );

        rewardPlayers();

        plugin.getConfig()
                .set(
                        COMPLETED,
                        true
                );

        plugin.saveConfig();

        plugin.getNetherBossGatewayManager()
                .beginGatewayStage(
                        participants
                );

        removeBossEntities();

        state =
                State.DEAD;
    }

    private void rewardPlayers() {

        for (Player player :
                onlineParticipants()) {

            boolean gotAnything =
                    false;

            if (ThreadLocalRandom.current()
                    .nextDouble()
                    <
                    0.45) {

                givePermanentBonusHeart(
                        player
                );

                player.sendMessage(
                        "§cBoss reward: §f+1 permanent heart."
                );

                gotAnything =
                        true;
            }

            if (ThreadLocalRandom.current()
                    .nextDouble()
                    <
                    0.30) {

                player.getInventory()
                        .addItem(
                                new ItemStack(
                                        Material.TOTEM_OF_UNDYING,
                                        2
                                )
                        );

                player.sendMessage(
                        "§6Boss reward: §f2 Totems of Undying."
                );

                gotAnything =
                        true;
            }

            if (ThreadLocalRandom.current()
                    .nextDouble()
                    <
                    0.02) {

                player.getInventory()
                        .addItem(
                                new ItemStack(
                                        Material.MACE,
                                        1
                                )
                        );

                player.sendMessage(
                        "§d§lRARE DROP: §fMace"
                );

                gotAnything =
                        true;
            }

            if (!gotAnything) {

                player.sendMessage(
                        "§7The Lava Crawler left no personal drop for you."
                );
            }
        }
    }

    private void givePermanentBonusHeart(
            Player player
    ) {

        String path =
                BONUS_HEARTS
                        +
                        "."
                        +
                        player.getUniqueId();

        int hearts =
                plugin.getConfig()
                        .getInt(
                                path,
                                0
                        )
                        +
                        1;

        plugin.getConfig()
                .set(
                        path,
                        hearts
                );

        plugin.saveConfig();

        applyBonusHearts(
                player
        );
    }

    public void applyBonusHearts(
            Player player
    ) {

        int hearts =
                plugin.getConfig()
                        .getInt(
                                BONUS_HEARTS
                                        +
                                        "."
                                        +
                                        player.getUniqueId(),
                                0
                        );

        AttributeInstance maxHealth =
                player.getAttribute(
                        Attribute.MAX_HEALTH
                );

        if (maxHealth == null) {
            return;
        }

        /*
         * Add to whatever value the Shrine curse currently
         * established instead of resetting the player to 20.
         */
        double currentBase =
                maxHealth.getBaseValue();

        double expectedBonus =
                hearts
                        *
                        2.0;

        /*
         * Avoid double-adding on repeated joins by deriving
         * the no-bonus baseline from config's curse count.
         */
        int lostHearts =
                plugin.getConfig()
                        .getInt(
                                "story.permanent-heart-loss."
                                        +
                                        player.getUniqueId(),
                                0
                        );

        double baseline =
                Math.max(
                        2.0,
                        20.0
                                -
                                lostHearts
                                        *
                                        2.0
                );

        double newMaximum =
                baseline
                        +
                        expectedBonus;

        maxHealth.setBaseValue(
                newMaximum
        );

        if (player.getHealth()
                >
                newMaximum) {

            player.setHealth(
                    newMaximum
            );
        }
    }

    /*
     * ========================================
     * RESTORE PERMANENT BOSS HEART REWARDS
     * ========================================
     */

    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        /*
         * ShrineManager reapplies its permanent heart curse
         * during join. Run one tick later so our earned heart
         * reward is layered back on top of that value.
         */
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {

                            if (event.getPlayer()
                                    .isOnline()) {

                                applyBonusHearts(
                                        event.getPlayer()
                                );
                            }
                        },
                        2L
                );
    }

    /*
     * ========================================
     * MODEL
     * ========================================
     */

    private void spawnBossModel(
            Location location
    ) {

        World world =
                location.getWorld();

        for (ModelPart definition :
                MODEL) {

            BlockDisplay display =
                    world.spawn(
                            location,
                            BlockDisplay.class
                    );

            display.addScoreboardTag(
                    TAG
            );

            display.setPersistent(
                    false
            );

            display.setGravity(
                    false
            );

            display.setInvulnerable(
                    true
            );

            display.setTeleportDuration(
                    1
            );

            display.setInterpolationDuration(
                    2
            );

            display.setBlock(
                    definition.material()
                            .createBlockData()
            );

            parts.add(
                    new RenderedPart(
                            definition,
                            display
                    )
            );
        }

        hitbox =
                world.spawn(
                        location,
                        Interaction.class
                );

        hitbox.addScoreboardTag(
                TAG
        );

        hitbox.setPersistent(
                false
        );

        hitbox.setInteractionWidth(
                9.0f
        );

        hitbox.setInteractionHeight(
                8.0f
        );

        hitbox.setResponsive(
                true
        );

        hitbox.setSilent(
                true
        );

        updateBossVisual();
    }

    private void updateBossVisual() {

        if (bossLocation == null) {
            return;
        }

        /*
         * Squid-like locomotion:
         *
         * - whole body pulses/pitches during movement
         * - each former leg chain trails with a phase offset
         * - NO feet are planted and no CrawlerLeg objects exist
         */
        double bodyPitch =
                Math.sin(
                        animationPhase
                )
                        *
                        0.10;

        boolean upright =
                state
                        ==
                        State.AIRBORNE
                        ||
                        state
                                ==
                                State.RING
                        ||
                        state
                                ==
                                State.GRAB_HOLD;

        Quaternionf bodyRotation =
                new Quaternionf()
                        .rotateX(
                                upright
                                        ?
                                        0
                                        :
                                        (float) bodyPitch
                        );

        for (RenderedPart rendered :
                parts) {

            ModelPart definition =
                    rendered.definition;

            BlockDisplay display =
                    rendered.display;

            if (!display.isValid()) {
                continue;
            }

            double tx =
                    definition.tx();

            double ty =
                    definition.ty();

            double tz =
                    definition.tz();

            Quaternionf partRotation =
                    new Quaternionf(
                            bodyRotation
                    );

            if (definition.legGroup()
                    >=
                    0) {

                double phase =
                        animationPhase
                                +
                                definition.legGroup()
                                        *
                                        2.1
                                +
                                definition.legDepth()
                                        *
                                        0.45;

                double wave =
                        Math.sin(
                                phase
                        )
                                *
                                0.18
                                *
                                (
                                        definition.legDepth()
                                                +
                                                1
                                )
                                /
                                4.0;

                partRotation.rotateZ(
                        (float) wave
                );

                partRotation.rotateX(
                        (float) (
                                Math.cos(
                                        phase
                                )
                                        *
                                        0.08
                        )
                );
            }

            partRotation.rotateY(
                    (float) Math.toRadians(
                            definition.yaw()
                    )
            );

            Vector3f translation =
                    new Vector3f(
                            (float) (
                                    tx
                                            *
                                            MODEL_SCALE
                            ),
                            (float) (
                                    ty
                                            *
                                            MODEL_SCALE
                            ),
                            (float) (
                                    tz
                                            *
                                            MODEL_SCALE
                            )
                    );

            bodyRotation.transform(
                    translation
            );

            display.teleport(
                    bossLocation.clone()
                            .add(
                                    translation.x,
                                    translation.y,
                                    translation.z
                            )
            );

            display.setTransformation(
                    new Transformation(
                            new Vector3f(),
                            partRotation,
                            new Vector3f(
                                    (float) (
                                            definition.sx()
                                                    *
                                                    MODEL_SCALE
                                    ),
                                    (float) (
                                            definition.sy()
                                                    *
                                                    MODEL_SCALE
                                    ),
                                    (float) (
                                            definition.sz()
                                                    *
                                                    MODEL_SCALE
                                    )
                            ),
                            new Quaternionf()
                    )
            );
        }

        if (hitbox != null
                &&
                hitbox.isValid()) {

            hitbox.teleport(
                    bossLocation
            );
        }
    }

    /*
     * ========================================
     * HELPERS
     * ========================================
     */

    private void updateBossBar() {

        if (bossBar == null) {
            return;
        }

        bossBar.setProgress(
                Math.max(
                        0,
                        Math.min(
                                1,
                                health
                                        /
                                        MAX_HEALTH
                        )
                )
        );

        bossBar.setTitle(
                "LAVA CRAWLER — "
                        +
                        state.name()
                                .replace(
                                        '_',
                                        ' '
                                )
                        +
                        " — "
                        +
                        (int) Math.ceil(
                                health
                        )
                        +
                        "/"
                        +
                        (int) MAX_HEALTH
        );

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (bossLocation != null
                    &&
                    player.getWorld()
                            ==
                            bossLocation.getWorld()) {

                bossBar.addPlayer(
                        player
                );

            } else {

                bossBar.removePlayer(
                        player
                );
            }
        }
    }

    private Player randomPlayerWithin(
            Location center,
            double radius
    ) {

        List<Player> candidates =
                new ArrayList<>();

        for (Player player :
                onlineParticipants()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            center
                    )
                    <=
                    radius
                            *
                            radius) {

                candidates.add(
                        player
                );
            }
        }

        if (candidates.isEmpty()) {
            return null;
        }

        return candidates.get(
                ThreadLocalRandom.current()
                        .nextInt(
                                candidates.size()
                        )
        );
    }

    private int chooseDifferentPit(
            int current
    ) {

        List<Integer> options =
                new ArrayList<>(
                        List.of(
                                1,
                                2,
                                3
                        )
                );

        options.remove(
                Integer.valueOf(
                        current
                )
        );

        return options.get(
                ThreadLocalRandom.current()
                        .nextInt(
                                options.size()
                        )
        );
    }

    private Location arenaCenter() {

        if (!allPitsConfigured()) {
            return null;
        }

        Location first =
                getPit(
                        1
                );

        Location second =
                getPit(
                        2
                );

        Location third =
                getPit(
                        3
                );

        if (first.getWorld()
                !=
                second.getWorld()
                ||
                first.getWorld()
                        !=
                        third.getWorld()) {

            return first;
        }

        return new Location(
                first.getWorld(),
                (
                        first.getX()
                                +
                                second.getX()
                                +
                                third.getX()
                )
                        /
                        3.0,
                (
                        first.getY()
                                +
                                second.getY()
                                +
                                third.getY()
                )
                        /
                        3.0
                        +
                        1.0,
                (
                        first.getZ()
                                +
                                second.getZ()
                                +
                                third.getZ()
                )
                        /
                        3.0
        );
    }

    private double arenaFloorY() {

        Location center =
                arenaCenter();

        return center == null
                ?
                0
                :
                center.getY()
                -
                1.0;
    }

    private Location findSafeArenaSpot(
            Location preferred
    ) {

        World world =
                preferred.getWorld();

        for (int radius = 0;
             radius <= 8;
             radius++) {

            for (int dx = -radius;
                 dx <= radius;
                 dx++) {

                for (int dz = -radius;
                     dz <= radius;
                     dz++) {

                    int x =
                            preferred.getBlockX()
                                    +
                                    dx;

                    int z =
                            preferred.getBlockZ()
                                    +
                                    dz;

                    for (int yOffset = 4;
                         yOffset >= -6;
                         yOffset--) {

                        int y =
                                preferred.getBlockY()
                                        +
                                        yOffset;

                        if (y <= world.getMinHeight()
                                ||
                                y >= world.getMaxHeight() - 2) {

                            continue;
                        }

                        Material floor =
                                world.getBlockAt(
                                                x,
                                                y - 1,
                                                z
                                        )
                                        .getType();

                        if (!floor.isSolid()
                                ||
                                floor
                                        ==
                                        Material.MAGMA_BLOCK) {

                            continue;
                        }

                        if (!world.getBlockAt(
                                        x,
                                        y,
                                        z
                                )
                                .isPassable()
                                ||
                                !world.getBlockAt(
                                                x,
                                                y + 1,
                                                z
                                        )
                                        .isPassable()) {

                            continue;
                        }

                        return new Location(
                                world,
                                x + 0.5,
                                y,
                                z + 0.5
                        );
                    }
                }
            }
        }

        return preferred.clone()
                .add(
                        0,
                        1,
                        0
                );
    }

    private Location arcTravel(
            Location start,
            Location end,
            double t,
            double height
    ) {

        return new Location(
                end.getWorld(),
                lerp(
                        start.getX(),
                        end.getX(),
                        t
                ),
                lerp(
                        start.getY(),
                        end.getY(),
                        t
                )
                        +
                        Math.sin(
                                Math.PI
                                        *
                                        t
                        )
                                *
                                height,
                lerp(
                        start.getZ(),
                        end.getZ(),
                        t
                )
        );
    }

    private Location interpolate(
            Location start,
            Location end,
            double t
    ) {

        return new Location(
                end.getWorld(),
                lerp(
                        start.getX(),
                        end.getX(),
                        t
                ),
                lerp(
                        start.getY(),
                        end.getY(),
                        t
                ),
                lerp(
                        start.getZ(),
                        end.getZ(),
                        t
                )
        );
    }

    private double smoothStep(
            double value
    ) {

        double t =
                Math.max(
                        0,
                        Math.min(
                                1,
                                value
                        )
                );

        return t
                *
                t
                *
                (
                        3
                                -
                                2
                                        *
                                        t
                );
    }

    private double lerp(
            double a,
            double b,
            double t
    ) {

        return a
                +
                (
                        b
                                -
                                a
                )
                        *
                        t;
    }

    private boolean allPitsConfigured() {

        return getPit(
                1
        )
                !=
                null
                &&
                getPit(
                        2
                )
                        !=
                        null
                &&
                getPit(
                        3
                )
                        !=
                        null;
    }

    private Location getPit(
            int pit
    ) {

        return loadLocation(
                PITS
                        +
                        "."
                        +
                        pit
        );
    }

    private List<Player> onlineParticipants() {

        List<Player> result =
                new ArrayList<>();

        for (UUID playerId :
                participants) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                result.add(
                        player
                );
            }
        }

        return result;
    }

    private void broadcast(
            String message
    ) {

        for (Player player :
                onlineParticipants()) {

            player.sendMessage(
                    message
            );
        }
    }

    private void broadcastTitle(
            String title,
            String subtitle
    ) {

        for (Player player :
                onlineParticipants()) {

            player.sendTitle(
                    title,
                    subtitle,
                    8,
                    50,
                    12
            );
        }
    }

    private void saveLocation(
            String path,
            Location location
    ) {

        plugin.getConfig()
                .set(
                        path + ".world",
                        location.getWorld()
                                .getName()
                );

        plugin.getConfig()
                .set(
                        path + ".x",
                        location.getX()
                );

        plugin.getConfig()
                .set(
                        path + ".y",
                        location.getY()
                );

        plugin.getConfig()
                .set(
                        path + ".z",
                        location.getZ()
                );

        plugin.saveConfig();
    }

    private Location loadLocation(
            String path
    ) {

        String worldName =
                plugin.getConfig()
                        .getString(
                                path + ".world"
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
                        path + ".x"
                )) {

            return null;
        }

        return new Location(
                world,
                plugin.getConfig()
                        .getDouble(
                                path + ".x"
                        ),
                plugin.getConfig()
                        .getDouble(
                                path + ".y"
                        ),
                plugin.getConfig()
                        .getDouble(
                                path + ".z"
                        )
        );
    }

    private void removeBossEntities() {

        for (RenderedPart part :
                new ArrayList<>(
                        parts
                )) {

            if (part.display != null
                    &&
                    part.display.isValid()) {

                part.display.remove();
            }
        }

        parts.clear();

        if (hitbox != null
                &&
                hitbox.isValid()) {

            hitbox.remove();
        }

        hitbox =
                null;

        if (bossBar != null) {

            bossBar.removeAll();

            bossBar.setVisible(
                    false
            );
        }

        bossBar =
                null;

        for (World world :
                Bukkit.getWorlds()) {

            for (Entity entity :
                    new ArrayList<>(
                            world.getEntities()
                    )) {

                if (entity.getScoreboardTags()
                        .contains(
                                TAG
                        )) {

                    entity.remove();
                }
            }
        }
    }

    public void resetStoryState() {

        removeBossEntities();

        state =
                State.DEAD;

        stateTicks =
                0;

        participants.clear();

        grabbedPlayer =
                null;

        plugin.getConfig()
                .set(
                        COMPLETED,
                        false
                );

        /*
         * Three configured lava pit locations are preserved.
         * Permanent earned bonus hearts are also preserved;
         * they are player rewards, not encounter runtime.
         */
        plugin.saveConfig();
    }

    public void shutdown() {

        removeBossEntities();

        state =
                State.DEAD;
    }
}
