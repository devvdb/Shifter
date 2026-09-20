package org.spud114.shifter.walker.combat;

import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.WalkerLeg;
import org.spud114.shifter.walker.WalkerModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class WalkerCombat {

    public enum ShifterDeathCause {

        CRUSHED,

        FLUNG
    }

    /*
     * ========================================
     * HEALTH
     * ========================================
     */

    /*
     * ========================================
     * FOOT SUPPORT
     * ========================================
     *
     * A planted Shifter foot must NOT destroy the terrain
     * directly underneath itself.
     *
     * The visible foot is roughly 15-16 blocks wide.
     */
    private static final int FOOT_SUPPORT_RADIUS =
            6;

    private static final double FLYING_DEBRIS_CHANCE =
            0.45;

    private static final double FLYING_DEBRIS_MIN_UP =
            0.45;

    private static final double FLYING_DEBRIS_MAX_UP =
            1.10;

    private static final double FLYING_DEBRIS_HORIZONTAL =
            0.55;

    /*
     * Normal landing destruction extends farther than the
     * protected support area.
     */

    public static final double LEG_SEGMENT_HEALTH =
            139.0;

    public static final double CORE_HEALTH =
            2000.0;

    /*
     * ========================================
     * GROUND POUND
     * ========================================
     */

    private static final long GROUND_POUND_INTERVAL =
            20L * 30L;

    /*
     * Ground-pound animation:
     *
     * 2 ticks  = short upward preload
     * 4 ticks  = violent drop to the ground
     * 6 ticks  = return to normal Phase-2 height
     */
    private static final int GROUND_POUND_LIFT_TICKS =
            2;

    private static final int GROUND_POUND_SLAM_TICKS =
            4;

    private static final int GROUND_POUND_RECOVER_TICKS =
            6;

    private static final double GROUND_POUND_LIFT_HEIGHT =
            6.0;

    /*
     * Core-death cinematic.
     */
    private static final int DEFEAT_ASCENT_TICKS =
            40;

    private static final double DEFEAT_ASCENT_PER_TICK =
            1.60;

    /*
     * ========================================
     * NORMAL FOOT SMASH
     * ========================================
     */

    private static final int NORMAL_SMASH_RADIUS =
            9;

    private static final int NORMAL_SMASH_DEPTH =
            2;

    /*
     * ========================================
     * PHASE 2 SMASH
     * ========================================
     */

    private static final int GROUND_POUND_RADIUS =
            12;

    private static final int GROUND_POUND_DEPTH =
            3;

    /*
     * ========================================
     * KNOCKBACK
     * ========================================
     */

    private static final double MIN_KNOCKBACK =
            2.2;

    private static final double MAX_KNOCKBACK =
            3.5;

    private static final double KNOCKBACK_Y =
            0.8;

    private static final long COLLISION_COOLDOWN =
            12L;

    /*
     * How long a player is considered to have been
     * "flung by the Shifter".
     *
     * 10 seconds is enough for them to travel through
     * the air and die from the resulting fall/collision.
     */
    private static final long FLUNG_DEATH_WINDOW_MILLIS =
            10_000L;

    /*
     * ========================================
     * SEGMENT LOOKUP
     * ========================================
     */

    private static final Map<UUID, WalkerSegment>
            SEGMENT_REGISTRY =
            new ConcurrentHashMap<>();

    /*
     * ========================================
     * CUSTOM DEATH CAUSES
     * ========================================
     */

    private static final Map<UUID, ShifterDeathRecord>
            SHIFTER_DEATH_RECORDS =
            new ConcurrentHashMap<>();

    private record ShifterDeathRecord(
            ShifterDeathCause cause,
            long expiresAt
    ) {
    }

    private void smashBlockWithDebris(
            Block block,
            Location impactCenter
    ) {

        if (block == null) {
            return;
        }

        if (!canSmash(
                block.getType()
        )) {
            return;
        }

        BlockData blockData =
                block.getBlockData()
                        .clone();

        Location blockLocation =
                block.getLocation()
                        .add(
                                0.5,
                                0.5,
                                0.5
                        );

        /*
         * Remove the real terrain block first.
         */
        block.setType(
                Material.AIR,
                false
        );

        /*
         * Only 45% of destroyed blocks become flying debris.
         */
        if (ThreadLocalRandom
                .current()
                .nextDouble()
                >= FLYING_DEBRIS_CHANCE) {

            return;
        }

        FallingBlock debris =
                block.getWorld()
                        .spawnFallingBlock(
                                blockLocation,
                                blockData
                        );

        /*
         * The debris is visual/destructive fallout only.
         *
         * It should NOT duplicate terrain by placing
         * itself again when it lands.
         */
        debris.setDropItem(
                false
        );

        debris.setCancelDrop(
                true
        );

        debris.setHurtEntities(
                false
        );

        /*
         * Push mostly upward, but also outward from the
         * leg impact so the terrain bursts away from it.
         */
        Vector outward =
                blockLocation
                        .toVector()
                        .subtract(
                                impactCenter
                                        .toVector()
                        );

        outward.setY(
                0
        );

        if (outward.lengthSquared()
                >
                0.0001) {

            outward.normalize();

        } else {

            double randomAngle =
                    ThreadLocalRandom
                            .current()
                            .nextDouble(
                                    0.0,
                                    Math.PI * 2.0
                            );

            outward =
                    new Vector(
                            Math.cos(
                                    randomAngle
                            ),
                            0,
                            Math.sin(
                                    randomAngle
                            )
                    );
        }

        double horizontalStrength =
                ThreadLocalRandom
                        .current()
                        .nextDouble(
                                0.15,
                                FLYING_DEBRIS_HORIZONTAL
                        );

        double upwardStrength =
                ThreadLocalRandom
                        .current()
                        .nextDouble(
                                FLYING_DEBRIS_MIN_UP,
                                FLYING_DEBRIS_MAX_UP
                        );

        Vector velocity =
                outward.multiply(
                        horizontalStrength
                );

        velocity.setY(
                upwardStrength
        );

        debris.setVelocity(
                velocity
        );
    }

    private final Walker walker;

    private final WalkerModel model;

    private final Shifter plugin;

    private final boolean utilityMode;

    private final List<WalkerSegment> legSegments =
            new ArrayList<>();

    private WalkerSegment coreSegment;

    private final WalkerBossBar bossBar;

    private WalkerPhase phase =
            WalkerPhase.PHASE_ONE_LEGS;

    private final Map<UUID, Long> collisionCooldown =
            new HashMap<>();

    private long tickCounter =
            0;

    private long phaseTwoTicks =
            0;

    private boolean groundPoundAnimating =
            false;

    private int groundPoundAnimationTick =
            0;

    private double groundPoundTargetOffset =
            0.0;

    private int defeatCinematicTick =
            0;

    /*
     * ========================================
     * DEBUG HITBOX VISUALIZATION
     * ========================================
     */
    private boolean debugHitboxesEnabled =
            false;

    private long lastLandingA;
    private long lastLandingB;
    private long lastLandingC;

    public WalkerCombat(
            Walker walker,
            WalkerModel model
    ) {

        this.walker =
                walker;

        this.model =
                model;

        this.plugin =
                JavaPlugin.getPlugin(
                        Shifter.class
                );

        this.utilityMode =
                walker.isUtilityMode();

        bossBar =
                new WalkerBossBar(
                        walker
                );

        spawnHitboxes();

        lastLandingA =
                walker.getLegA()
                        .getLandingSerial();

        lastLandingB =
                walker.getLegB()
                        .getLandingSerial();

        lastLandingC =
                walker.getLegC()
                        .getLandingSerial();

        if (utilityMode) {

            bossBar.remove();

        } else {

            updateBossBar();
        }
    }

    public static Walker findWalkerForHitbox(
            UUID hitboxId
    ) {

        WalkerSegment segment =
                SEGMENT_REGISTRY.get(
                        hitboxId
                );

        if (segment == null
                ||
                segment.getOwner()
                        ==
                        null) {

            return null;
        }

        return segment.getOwner()
                .walker;
    }

    /*
     * ========================================
     * HITBOX CREATION
     * ========================================
     */

    private void spawnHitboxes() {

        for (WalkerModel.CombatPart part :
                model.getCombatParts()) {

            Interaction hitbox =
                    spawnInteraction(
                            part
                    );

            WalkerSegment segment;

            if (part.isCore()) {

                segment =
                        new WalkerSegment(
                                this,
                                part,
                                hitbox,
                                WalkerSegment.Type.CORE,
                                -1,
                                CORE_HEALTH
                        );

                coreSegment =
                        segment;

            } else {

                segment =
                        new WalkerSegment(
                                this,
                                part,
                                hitbox,
                                WalkerSegment.Type.LEG,
                                part.getLegIndex(),
                                LEG_SEGMENT_HEALTH
                        );

                legSegments.add(
                        segment
                );
            }

            SEGMENT_REGISTRY.put(
                    hitbox.getUniqueId(),
                    segment
            );
        }
    }

    private Interaction spawnInteraction(
            WalkerModel.CombatPart part
    ) {

        Location location =
                getCenteredHitboxLocation(
                        part
                );

        Interaction hitbox =
                location.getWorld()
                        .spawn(
                                location,
                                Interaction.class
                        );

        float width =
                Math.max(
                        part.getScaleX(),
                        part.getScaleZ()
                );

        hitbox.setInteractionWidth(
                width
        );

        hitbox.setInteractionHeight(
                part.getScaleY()
        );

        hitbox.setResponsive(
                true
        );

        hitbox.setSilent(
                true
        );

        return hitbox;
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick() {

        if (phase ==
                WalkerPhase.DEFEATED) {

            return;
        }

        tickCounter++;

        if (phase ==
                WalkerPhase.DEFEAT_CINEMATIC) {

            tickDefeatCinematic();

            return;
        }

        updateHitboxes();

        /*
         * Arc 2/3 Walker is traversal/utility, not a boss.
         *
         * It keeps Interaction hitboxes for right-click riding and can still
         * shove hostile mobs, but it never destroys terrain, throws debris,
         * damages players, exposes boss health, or enters boss phases.
         */
        if (utilityMode) {

            if (tickCounter % 2L == 0L) {

                handleSideCollisions();
            }

            handleFootLandings();

            return;
        }

        /*
         * Debug visualization refreshes 10 times/second.
         *
         * END_ROD is intentionally used instead of DUST
         * because it is much easier to see through Geyser.
         */
        if (debugHitboxesEnabled
                &&
                tickCounter % 2L == 0L) {

            renderDebugHitboxes();
        }

        /*
         * Giant leg/structure collisions.
         *
         * Every other tick avoids excessive block scanning.
         */
        if (tickCounter % 2L == 0L) {

            smashBlocksIntersectingLegs();
        }

        handleSideCollisions();

        handleFootLandings();

        if (tickCounter % 20L == 0L) {

            bossBar.updateViewers();

            cleanupCooldowns();

            cleanupDeathRecords();
        }

        if (phase == WalkerPhase.PHASE_TWO_CORE) {

            phaseTwoTicks++;

            if (groundPoundAnimating) {

                tickGroundPound();

            } else {

                /*
                 * First ground pound after 5 seconds.
                 */
                if (phaseTwoTicks == 100) {

                    groundPound();
                }

                /*
                 * Then every 30 seconds after that.
                 */
                if (phaseTwoTicks > 100
                        &&
                        (phaseTwoTicks - 100) % 600 == 0) {

                    groundPound();
                }
            }
        }
    }

    /*
     * ========================================
     * HITBOX FOLLOW
     * ========================================
     */

    private void updateHitboxes() {

        for (WalkerSegment segment :
                getAllSegments()) {

            if (segment.isDestroyed()) {
                continue;
            }

            Interaction hitbox =
                    segment.getHitbox();

            if (hitbox.isDead()) {
                continue;
            }

            WalkerModel.CombatPart part =
                    segment.getModelPart();

            /*
             * Rotation changes the AABB width, so update
             * Interaction dimensions too.
             */
            float width =
                    Math.max(
                            part.getScaleX(),
                            part.getScaleZ()
                    );

            hitbox.setInteractionWidth(
                    width
            );

            hitbox.setInteractionHeight(
                    part.getScaleY()
            );

            hitbox.teleport(
                    getCenteredHitboxLocation(
                            part
                    )
            );
        }
    }

    private Location getCenteredHitboxLocation(
            WalkerModel.CombatPart part
    ) {

        return part.getLocation()
                .clone()
                .add(
                        part.getScaleX() / 2.0,
                        0,
                        part.getScaleZ() / 2.0
                );
    }

    /*
     * ========================================
     * DAMAGE
     * ========================================
     */

    public void damageSegment(
            WalkerSegment segment,
            double damage,
            Player attacker
    ) {

        if (utilityMode) {

            return;
        }

        if (phase ==
                WalkerPhase.DEFEATED
                ||
                phase ==
                        WalkerPhase.DEFEAT_CINEMATIC) {

            return;
        }

        if (phase ==
                WalkerPhase.PHASE_ONE_LEGS
                &&
                segment.getType()
                        ==
                        WalkerSegment.Type.CORE) {

            attacker.sendMessage(
                    "§5The Shifter core is protected by its legs."
            );

            return;
        }

        if (phase ==
                WalkerPhase.PHASE_TWO_CORE
                &&
                segment.getType()
                        !=
                        WalkerSegment.Type.CORE) {

            return;
        }

        if (segment.isDestroyed()) {
            return;
        }

        boolean wasAlive =
                !segment.isDestroyed();

        segment.damage(
                damage
        );

        if (wasAlive
                &&
                segment.isDestroyed()) {

            onSegmentDestroyed(
                    segment
            );
        }

        updateBossBar();
    }

    private void onSegmentDestroyed(
            WalkerSegment segment
    ) {

        Location location =
                segment.getModelPart()
                        .getLocation();

        World world =
                location.getWorld();

        world.playSound(
                location,
                Sound.ENTITY_GENERIC_EXPLODE,
                3.0f,
                0.7f
        );

        world.spawnParticle(
                Particle.EXPLOSION,
                location.clone()
                        .add(
                                0,
                                segment.getModelPart()
                                        .getScaleY()
                                        /
                                        2.0,
                                0
                        ),
                8,
                3,
                3,
                3,
                0.1
        );

        if (segment.getType()
                ==
                WalkerSegment.Type.LEG) {

            int leg =
                    segment.getLegIndex();

            if (isLegDestroyed(
                    leg
            )) {

                model.destroyLegDecorations(
                        leg
                );
            }
        }

        if (phase ==
                WalkerPhase.PHASE_ONE_LEGS
                &&
                areAllLegsDestroyed()) {

            beginPhaseTwo();
        }

        if (segment.getType()
                ==
                WalkerSegment.Type.CORE
                &&
                segment.isDestroyed()) {

            defeat();
        }
    }

    private boolean isLegDestroyed(
            int legIndex
    ) {

        for (WalkerSegment segment :
                legSegments) {

            if (segment.getLegIndex()
                    ==
                    legIndex
                    &&
                    !segment.isDestroyed()) {

                return false;
            }
        }

        return true;
    }

    private boolean areAllLegsDestroyed() {

        for (WalkerSegment segment :
                legSegments) {

            if (!segment.isDestroyed()) {

                return false;
            }
        }

        return true;
    }

    /*
     * ========================================
     * PHASE TWO
     * ========================================
     */

    private void beginPhaseTwo() {

        phase =
                WalkerPhase.PHASE_TWO_CORE;

        phaseTwoTicks =
                0;

        Location center =
                walker.getHeavyCoreLocation();

        center.getWorld()
                .playSound(
                        center,
                        Sound.ENTITY_WITHER_SPAWN,
                        8.0f,
                        0.6f
                );

        strikeLightningRing(
                4,
                20.0
        );

        updateBossBar();
    }

    private void groundPound() {

        if (phase != WalkerPhase.PHASE_TWO_CORE
                ||
                groundPoundAnimating) {

            return;
        }

        Location core =
                walker.getHeavyCoreLocation();

        World world =
                core.getWorld();

        int groundY =
                world.getHighestBlockAt(
                        core.getBlockX(),
                        core.getBlockZ()
                ).getY()
                        +
                        1;

        /*
         * Move the BODY-group BlockDisplays until the
         * Heavy Core's anchor is on the ground.
         */
        groundPoundTargetOffset =
                groundY
                        -
                        core.getY();

        groundPoundAnimationTick =
                0;

        groundPoundAnimating =
                true;

        world.playSound(
                core,
                Sound.ENTITY_WARDEN_HEARTBEAT,
                8.0f,
                0.6f
        );
    }

    private void tickGroundPound() {

        groundPoundAnimationTick++;

        int liftEnd =
                GROUND_POUND_LIFT_TICKS;

        int slamEnd =
                liftEnd
                        +
                        GROUND_POUND_SLAM_TICKS;

        int recoverEnd =
                slamEnd
                        +
                        GROUND_POUND_RECOVER_TICKS;

        if (groundPoundAnimationTick
                <=
                liftEnd) {

            double t =
                    groundPoundAnimationTick
                            /
                            (double) GROUND_POUND_LIFT_TICKS;

            model.setCombatBodyVerticalOffset(
                    lerp(
                            0.0,
                            GROUND_POUND_LIFT_HEIGHT,
                            smoothStep(t)
                    )
            );

            return;
        }

        if (groundPoundAnimationTick
                <=
                slamEnd) {

            double t =
                    (
                            groundPoundAnimationTick
                                    -
                                    liftEnd
                    )
                            /
                            (double) GROUND_POUND_SLAM_TICKS;

            /*
             * t^2 accelerates downward: the last two ticks
             * are dramatically faster than the first two.
             */
            double accelerated =
                    t * t;

            model.setCombatBodyVerticalOffset(
                    lerp(
                            GROUND_POUND_LIFT_HEIGHT,
                            groundPoundTargetOffset,
                            accelerated
                    )
            );

            if (groundPoundAnimationTick
                    ==
                    slamEnd) {

                executeGroundPoundImpact();
            }

            return;
        }

        if (groundPoundAnimationTick
                <=
                recoverEnd) {

            double t =
                    (
                            groundPoundAnimationTick
                                    -
                                    slamEnd
                    )
                            /
                            (double) GROUND_POUND_RECOVER_TICKS;

            model.setCombatBodyVerticalOffset(
                    lerp(
                            groundPoundTargetOffset,
                            0.0,
                            smoothStep(t)
                    )
            );

            return;
        }

        model.resetCombatBodyVerticalOffset();

        groundPoundAnimating =
                false;

        groundPoundAnimationTick =
                0;
    }

    private void executeGroundPoundImpact() {

        Location core =
                walker.getHeavyCoreLocation();

        World world =
                core.getWorld();

        int groundY =
                world.getHighestBlockAt(
                        core.getBlockX(),
                        core.getBlockZ()
                ).getY()
                        +
                        1;

        Location impact =
                new Location(
                        world,
                        core.getX(),
                        groundY,
                        core.getZ()
                );

        smashTerrain(
                impact,
                GROUND_POUND_RADIUS,
                GROUND_POUND_DEPTH
        );

        crushLivingEntitiesAtFoot(
                impact,
                GROUND_POUND_RADIUS
        );

        world.playSound(
                impact,
                Sound.ENTITY_GENERIC_EXPLODE,
                10.0f,
                0.35f
        );

        world.playSound(
                impact,
                Sound.BLOCK_ANVIL_LAND,
                10.0f,
                0.50f
        );

        world.spawnParticle(
                Particle.EXPLOSION_EMITTER,
                impact,
                10,
                8,
                2,
                8,
                0
        );

        knockbackLivingEntitiesFrom(
                impact,
                45.0,
                3.5
        );

        strikeLightningRing(
                8,
                35.0
        );
    }

    private void strikeLightningRing(
            int count,
            double radius
    ) {

        Location center =
                walker.getRootLocation();

        World world =
                center.getWorld();

        for (int i = 0;
             i < count;
             i++) {

            double angle =
                    Math.PI
                            *
                            2.0
                            *
                            i
                            /
                            count;

            double distance =
                    radius
                            *
                            (
                                    0.65
                                            +
                                            Math.random()
                                                    *
                                                    0.35
                            );

            double x =
                    center.getX()
                            +
                            Math.cos(
                                    angle
                            )
                                    *
                                    distance;

            double z =
                    center.getZ()
                            +
                            Math.sin(
                                    angle
                            )
                                    *
                                    distance;

            int y =
                    world.getHighestBlockAt(
                            (int) Math.floor(
                                    x
                            ),
                            (int) Math.floor(
                                    z
                            )
                    ).getY()
                            +
                            1;

            world.strikeLightning(
                    new Location(
                            world,
                            x,
                            y,
                            z
                    )
            );
        }
    }

    private void defeat() {

        if (phase == WalkerPhase.DEFEAT_CINEMATIC
                ||
                phase == WalkerPhase.DEFEATED) {

            return;
        }

        phase =
                WalkerPhase.DEFEAT_CINEMATIC;

        groundPoundAnimating =
                false;

        groundPoundAnimationTick =
                0;

        model.resetCombatBodyVerticalOffset();

        defeatCinematicTick =
                0;

        bossBar.defeated();

        walker.setMovementInput(
                false,
                false,
                false,
                false
        );

        Location core =
                walker.getHeavyCoreLocation();

        core.getWorld()
                .playSound(
                        core,
                        Sound.ENTITY_WITHER_DEATH,
                        10.0f,
                        0.5f
                );

        core.getWorld()
                .spawnParticle(
                        Particle.EXPLOSION_EMITTER,
                        core,
                        15,
                        8,
                        8,
                        8,
                        0
                );
    }

    private void tickDefeatCinematic() {

        defeatCinematicTick++;

        double offset =
                defeatCinematicTick
                        *
                        DEFEAT_ASCENT_PER_TICK;

        model.setCombatBodyVerticalOffset(
                offset
        );

        Location visualCore =
                walker.getHeavyCoreLocation()
                        .clone()
                        .add(
                                0,
                                offset,
                                0
                        );

        World world =
                visualCore.getWorld();

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                visualCore,
                25,
                6,
                6,
                6,
                0.15
        );

        if (defeatCinematicTick % 5 == 0) {

            spawnDefeatFirework(
                    visualCore
            );
        }

        if (defeatCinematicTick % 8 == 0) {

            world.spawnParticle(
                    Particle.EXPLOSION,
                    visualCore,
                    4,
                    5,
                    5,
                    5,
                    0.05
            );

            world.playSound(
                    visualCore,
                    Sound.ENTITY_FIREWORK_ROCKET_BLAST,
                    6.0f,
                    0.8f
            );
        }

        if (defeatCinematicTick
                <
                DEFEAT_ASCENT_TICKS) {

            return;
        }

        /*
         * The Shifter vanishes at the top of the ascent.
         */
        model.remove();

        bossBar.remove();

        phase =
                WalkerPhase.DEFEATED;

        /*
         * ShiftManager now removes the Walker from normal
         * Shift state and hands the player to FinaleManager.
         */
        walker.completeDefeatCinematic();
    }

    private void spawnDefeatFirework(
            Location location
    ) {

        Firework firework =
                location.getWorld()
                        .spawn(
                                location,
                                Firework.class
                        );

        FireworkMeta meta =
                firework.getFireworkMeta();

        meta.clearEffects();

        meta.addEffect(
                FireworkEffect.builder()
                        .with(
                                FireworkEffect.Type.BURST
                        )
                        .withColor(
                                Color.PURPLE,
                                Color.RED,
                                Color.WHITE
                        )
                        .trail(
                                true
                        )
                        .flicker(
                                true
                        )
                        .build()
        );

        meta.setPower(
                0
        );

        firework.setFireworkMeta(
                meta
        );
    }

    /*
     * ========================================
     * FOOT LANDINGS
     * ========================================
     */

    private void handleFootLandings() {

        long a =
                walker.getLegA()
                        .getLandingSerial();

        long b =
                walker.getLegB()
                        .getLandingSerial();

        long c =
                walker.getLegC()
                        .getLandingSerial();

        if (a != lastLandingA) {

            lastLandingA =
                    a;

            normalFootImpact(
                    walker.getLegA()
                            .getCurrentFoot()
            );
        }

        if (b != lastLandingB) {

            lastLandingB =
                    b;

            normalFootImpact(
                    walker.getLegB()
                            .getCurrentFoot()
            );
        }

        if (c != lastLandingC) {

            lastLandingC =
                    c;

            normalFootImpact(
                    walker.getLegC()
                            .getCurrentFoot()
            );
        }
    }

    private void normalFootImpact(
            Location foot
    ) {

        if (foot == null) {
            return;
        }

        World world =
                foot.getWorld();

        if (utilityMode) {

            world.playSound(
                    foot,
                    Sound.ENTITY_GENERIC_EXPLODE,
                    2.0f,
                    0.9f
            );

            world.spawnParticle(
                    Particle.CLOUD,
                    foot.clone().add(
                            0,
                            1,
                            0
                    ),
                    12,
                    3,
                    0.8,
                    3,
                    0.03
            );

            knockbackHostileEntitiesFrom(
                    foot,
                    NORMAL_SMASH_RADIUS + 10.0,
                    2.4
            );

            return;
        }

        world.playSound(
                foot,
                Sound.ENTITY_GENERIC_EXPLODE,
                5.0f,
                0.6f
        );

        world.spawnParticle(
                Particle.EXPLOSION,
                foot.clone()
                        .add(
                                0,
                                1,
                                0
                        ),
                7,
                4,
                1,
                4,
                0
        );

        /*
         * IMPORTANT:
         *
         * Create destruction AROUND the foot.
         *
         * Do not remove the blocks supporting the actual
         * planted foot.
         */
        smashTerrainAroundFoot(
                foot,
                NORMAL_SMASH_RADIUS,
                FOOT_SUPPORT_RADIUS,
                NORMAL_SMASH_DEPTH
        );

        /*
         * Players genuinely underneath the foot can
         * still be crushed.
         */
        crushLivingEntitiesAtFoot(
                foot,
                FOOT_SUPPORT_RADIUS
        );

        /*
         * Players near the edge get thrown.
         */
        knockbackLivingEntitiesFrom(
                foot,
                NORMAL_SMASH_RADIUS
                        +
                        10.0,
                2.4
        );
    }

    private boolean isProtectedFootSupport(
            Block block
    ) {

        Location blockCenter =
                block.getLocation()
                        .add(
                                0.5,
                                0.5,
                                0.5
                        );

        WalkerLeg[] legs = {
                walker.getLegA(),
                walker.getLegB(),
                walker.getLegC()
        };

        for (WalkerLeg leg :
                legs) {

            Location foot =
                    leg.getCurrentFoot();

            if (foot == null) {
                continue;
            }

            /*
             * Only protect terrain immediately underneath
             * the foot.
             */
            double blockTopY =
                    block.getY()
                            +
                            1.0;

            if (Math.abs(
                    blockTopY
                            -
                            foot.getY()
            )
                    >
                    0.25) {

                continue;
            }

            double dx =
                    blockCenter.getX()
                            -
                            foot.getX();

            double dz =
                    blockCenter.getZ()
                            -
                            foot.getZ();

            if (dx * dx
                    +
                    dz * dz
                    <=
                    FOOT_SUPPORT_RADIUS
                            *
                            FOOT_SUPPORT_RADIUS) {

                return true;
            }
        }

        return false;
    }

    /*
     * ========================================
     * CONTINUOUS STRUCTURE SMASH
     * ========================================
     */

    private void smashBlocksIntersectingLegs() {

        for (WalkerSegment segment :
                legSegments) {

            if (segment.isDestroyed()) {
                continue;
            }

            Interaction hitbox =
                    segment.getHitbox();

            if (hitbox.isDead()) {
                continue;
            }

            /*
             * Use the actual leg segment center as the
             * explosion/debris origin.
             */
            Location impactCenter =
                    hitbox.getLocation()
                            .clone();

            smashBlocksInsideHitbox(
                    hitbox.getBoundingBox(),
                    hitbox.getWorld(),
                    impactCenter
            );
        }
    }

    /*
     * ========================================
     * SAFE FOOT IMPACT CRATER
     * ========================================
     *
     * Creates a ring-shaped impact zone.
     *
     *             destroyed
     *        ###################
     *      ####               ####
     *     ###     SUPPORT       ###
     *     ###      FOOT         ###
     *     ###                   ###
     *      ####               ####
     *        ###################
     *
     * The center remains solid so the Shifter cannot
     * continually dig itself downward.
     */
    private void smashTerrainAroundFoot(
            Location center,
            int outerRadius,
            int protectedRadius,
            int depth
    ) {

        World world =
                center.getWorld();

        int centerX =
                center.getBlockX();

        int centerY =
                (int) Math.floor(
                        center.getY()
                )
                        - 1;

        int centerZ =
                center.getBlockZ();

        int outerRadiusSquared =
                outerRadius
                        *
                        outerRadius;

        int protectedRadiusSquared =
                protectedRadius
                        *
                        protectedRadius;

        for (int x = -outerRadius;
             x <= outerRadius;
             x++) {

            for (int z = -outerRadius;
                 z <= outerRadius;
                 z++) {

                int distanceSquared =
                        x * x
                                +
                                z * z;

                /*
                 * Outside impact circle.
                 */
                if (distanceSquared
                        >
                        outerRadiusSquared) {

                    continue;
                }

                /*
                 * CRITICAL FIX:
                 *
                 * Leave the support platform beneath
                 * the planted foot alone.
                 */
                if (distanceSquared
                        <=
                        protectedRadiusSquared) {

                    continue;
                }

                for (int d = 0;
                     d < depth;
                     d++) {

                    int y =
                            centerY - d;

                    if (y
                            <
                            world.getMinHeight()
                            ||
                            y
                                    >=
                                    world.getMaxHeight()) {

                        continue;
                    }

                    Block block =
                            world.getBlockAt(
                                    centerX + x,
                                    y,
                                    centerZ + z
                            );

                    if (!canSmash(
                            block.getType()
                    )) {

                        continue;
                    }

                    smashBlock(
                            block,
                            center
                    );
                }
            }
        }
    }

    private void smashBlocksInsideHitbox(
            BoundingBox box,
            World world,
            Location impactCenter
    ) {

        double padding =
                0.15;

        int minX =
                (int) Math.floor(
                        box.getMinX() - padding
                );

        int maxX =
                (int) Math.floor(
                        box.getMaxX() + padding
                );

        int minY =
                (int) Math.floor(
                        box.getMinY() - padding
                );

        int maxY =
                (int) Math.floor(
                        box.getMaxY() + padding
                );

        int minZ =
                (int) Math.floor(
                        box.getMinZ() - padding
                );

        int maxZ =
                (int) Math.floor(
                        box.getMaxZ() + padding
                );

        for (int x = minX;
             x <= maxX;
             x++) {

            for (int y = minY;
                 y <= maxY;
                 y++) {

                if (y < world.getMinHeight()
                        ||
                        y >= world.getMaxHeight()) {

                    continue;
                }

                for (int z = minZ;
                     z <= maxZ;
                     z++) {

                    Block block =
                            world.getBlockAt(
                                    x,
                                    y,
                                    z
                            );

                    if (!canSmash(
                            block.getType()
                    )) {

                        continue;
                    }

                    /*
                     * CRITICAL:
                     *
                     * Check foot support BEFORE destroying
                     * anything.
                     */
                    if (isProtectedFootSupport(
                            block
                    )) {

                        continue;
                    }

                    BoundingBox blockBox =
                            new BoundingBox(
                                    x,
                                    y,
                                    z,
                                    x + 1.0,
                                    y + 1.0,
                                    z + 1.0
                            );

                    if (!box.overlaps(
                            blockBox
                    )) {

                        continue;
                    }

                    smashBlock(
                            block,
                            impactCenter
                    );
                }
            }
        }
    }

    private void smashBlock(
            Block block,
            Location impactCenter
    ) {

        if (block == null
                ||
                !canSmash(
                        block.getType()
                )) {

            return;
        }

        BlockData oldData =
                block.getBlockData()
                        .clone();

        Location center =
                block.getLocation()
                        .add(
                                0.5,
                                0.5,
                                0.5
                        );

        World world =
                block.getWorld();

        /*
         * This performs the actual removal and has
         * a 45% chance of spawning the same block
         * as flying debris.
         */
        smashBlockWithDebris(
                block,
                impactCenter
        );

        /*
         * Extra block particles on some destroyed blocks.
         */
        if (Math.random()
                <
                0.12) {

            world.spawnParticle(
                    Particle.BLOCK,
                    center,
                    5,
                    0.3,
                    0.3,
                    0.3,
                    0.05,
                    oldData
            );
        }
    }

    /*
     * ========================================
     * FOOT CRATER
     * ========================================
     */

    private void smashTerrain(
            Location center,
            int radius,
            int depth
    ) {

        World world =
                center.getWorld();

        int centerX =
                center.getBlockX();

        int centerY =
                (int) Math.floor(
                        center.getY()
                )
                        -
                        1;

        int centerZ =
                center.getBlockZ();

        int radiusSquared =
                radius
                        *
                        radius;

        for (int x = -radius;
             x <= radius;
             x++) {

            for (int z = -radius;
                 z <= radius;
                 z++) {

                if (x * x
                        +
                        z * z
                        >
                        radiusSquared) {

                    continue;
                }

                for (int d = 0;
                     d < depth;
                     d++) {

                    Block block =
                            world.getBlockAt(
                                    centerX + x,
                                    centerY - d,
                                    centerZ + z
                            );

                    if (!canSmash(
                            block.getType()
                    )) {

                        continue;
                    }

                    smashBlock(
                            block,
                            center
                    );
                }
            }
        }
    }

    private boolean canSmash(
            Material material
    ) {

        if (material.isAir()) {
            return false;
        }

        return switch (material) {

            case BEDROCK,
                 BARRIER,
                 END_PORTAL,
                 END_PORTAL_FRAME,
                 END_GATEWAY,
                 COMMAND_BLOCK,
                 CHAIN_COMMAND_BLOCK,
                 REPEATING_COMMAND_BLOCK,
                 STRUCTURE_BLOCK,
                 STRUCTURE_VOID,
                 JIGSAW -> false;

            default -> true;
        };
    }

    /*
     * ========================================
     * CRUSH
     * ========================================
     */

    private void crushLivingEntitiesAtFoot(
            Location foot,
            double radius
    ) {

        double radiusSquared =
                radius * radius;

        for (LivingEntity entity :
                getNearbyLivingEntities(
                        foot,
                        radius + 4.0
                )) {

            /*
             * Never kill the Shifter controller.
             */
            if (entity instanceof Player player
                    &&
                    isWalkerController(player)) {

                continue;
            }

            if (entity.isDead()
                    ||
                    !entity.isValid()) {

                continue;
            }

            Location location =
                    entity.getLocation();

            double dx =
                    location.getX()
                            -
                            foot.getX();

            double dz =
                    location.getZ()
                            -
                            foot.getZ();

            if (dx * dx
                    +
                    dz * dz
                    >
                    radiusSquared) {

                continue;
            }

            /*
             * Entity actually has to be underneath the
             * foot near ground level.
             */
            if (location.getY()
                    >
                    foot.getY()
                            +
                            3.0) {

                continue;
            }

            if (location.getY()
                    <
                    foot.getY()
                            -
                            4.0) {

                continue;
            }

            /*
             * Kill through the shared Shifter helper.
             *
             * This preserves the custom player death
             * message and safely removes mannequins
             * without putting them into the invalid
             * DYING serialization state.
             */
            killLivingEntityByShifter(
                    entity,
                    true
            );
        }
    }

    private void killLivingEntityByShifter(
            LivingEntity entity,
            boolean crushed
    ) {

        if (entity == null
                ||
                entity.isDead()
                ||
                !entity.isValid()) {

            return;
        }

        /*
         * ========================================
         * MANNEQUIN SPECIAL CASE
         * ========================================
         *
         * Never send a mannequin through the normal
         * death lifecycle on this server version.
         */
        if (entity instanceof Mannequin mannequin) {

            mannequin.remove();

            return;
        }

        /*
         * ========================================
         * PLAYER
         * ========================================
         */
        if (entity instanceof Player player) {

            /*
             * ========================================
             * STORY LIFE ATTRIBUTION
             * ========================================
             *
             * This player is about to die directly to the
             * Shifter, so tell StoryLifeManager BEFORE
             * setting their health to zero.
             */
            if (plugin.getStoryLifeManager() != null) {

                plugin.getStoryLifeManager()
                        .markShifterDamage(
                                player
                        );
            }

            /*
             * Existing custom Shifter death-message
             * tracking.
             */
            if (crushed) {

                markCrushed(
                        player
                );
            }

            player.setHealth(
                    0.0
            );

            return;
        }

        /*
         * ========================================
         * OTHER LIVING ENTITIES
         * ========================================
         */
        entity.setHealth(
                0.0
        );
    }

    /*
     * ========================================
     * SIDE COLLISION
     * ========================================
     */

    private void handleSideCollisions() {

        for (WalkerSegment segment :
                legSegments) {

            if (segment.isDestroyed()) {
                continue;
            }

            Interaction hitbox =
                    segment.getHitbox();

            if (hitbox.isDead()) {
                continue;
            }

            BoundingBox segmentBox =
                    hitbox.getBoundingBox();

            Location center =
                    hitbox.getLocation();

            double radius =
                    Math.max(
                            segment.getModelPart()
                                    .getScaleX(),
                            segment.getModelPart()
                                    .getScaleZ()
                    )
                            +
                            5.0;

            for (LivingEntity entity :
                    getNearbyLivingEntities(
                            center,
                            radius
                    )) {

                if (utilityMode
                        &&
                        !isUtilityHostile(
                                entity
                        )) {

                    continue;
                }

                /*
                 * Never launch the player controlling
                 * this Shifter.
                 */
                if (entity instanceof Player player
                        &&
                        isWalkerController(player)) {

                    continue;
                }

                if (entity.isDead()
                        ||
                        !entity.isValid()) {

                    continue;
                }

                if (!segmentBox.overlaps(
                        entity.getBoundingBox()
                )) {

                    continue;
                }

                if (isCollisionCoolingDown(
                        entity
                )) {

                    continue;
                }

                knockbackLivingEntity(
                        entity,
                        center
                );

                collisionCooldown.put(
                        entity.getUniqueId(),
                        tickCounter
                );
            }
        }
    }

    private void knockbackLivingEntity(
            LivingEntity entity,
            Location source
    ) {

        Vector direction =
                entity.getLocation()
                        .toVector()
                        .subtract(
                                source.toVector()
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

        direction.normalize();

        double strength =
                MIN_KNOCKBACK
                        +
                        Math.random()
                                *
                                (
                                        MAX_KNOCKBACK
                                                -
                                                MIN_KNOCKBACK
                                );

        direction.multiply(
                strength
        );

        direction.setY(
                KNOCKBACK_Y
        );

        /*
         * Only players need the custom
         * "flung by the Shifter" death tracking.
         */
        if (entity instanceof Player player) {


            if (plugin.getStoryLifeManager() != null) {

                plugin.getStoryLifeManager()
                        .markShifterDamage(
                                player
                        );
            }
            markFlung(
                    player
            );
        }

        entity.setVelocity(
                direction
        );
    }

    private boolean isCollisionCoolingDown(
            LivingEntity entity
    ) {

        Long last =
                collisionCooldown.get(
                        entity.getUniqueId()
                );

        return last != null
                &&
                tickCounter
                        -
                        last
                        <
                        COLLISION_COOLDOWN;
    }

    private boolean isUtilityHostile(
            LivingEntity entity
    ) {

        return entity instanceof Enemy;
    }

    private void knockbackHostileEntitiesFrom(
            Location center,
            double radius,
            double strength
    ) {

        for (LivingEntity entity :
                getNearbyLivingEntities(
                        center,
                        radius
                )) {

            if (!isUtilityHostile(
                    entity
            )) {

                continue;
            }

            knockbackLivingEntity(
                    entity,
                    center
            );
        }
    }

    private void knockbackLivingEntitiesFrom(
            Location source,
            double radius,
            double strength
    ) {

        for (LivingEntity entity :
                getNearbyLivingEntities(
                        source,
                        radius
                )) {

            if (entity instanceof Player player
                    &&
                    isWalkerController(player)) {

                continue;
            }

            if (entity.isDead()
                    ||
                    !entity.isValid()) {

                continue;
            }

            Vector direction =
                    entity.getLocation()
                            .toVector()
                            .subtract(
                                    source.toVector()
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
                            strength
                    );

            direction.setY(
                    1.0
            );

            if (entity instanceof Player player) {

                /*
                 * This covers Shifter-generated blast/foot
                 * knockback, including the ground pound.
                 */
                if (plugin.getStoryLifeManager() != null) {

                    plugin.getStoryLifeManager()
                            .markShifterDamage(
                                    player
                            );
                }

                markFlung(
                        player
                );
            }

            entity.setVelocity(
                    direction
            );
        }
    }

    /*
     * ========================================
     * CUSTOM DEATH TRACKING
     * ========================================
     */

    private void markCrushed(
            Player player
    ) {

        SHIFTER_DEATH_RECORDS.put(
                player.getUniqueId(),
                new ShifterDeathRecord(
                        ShifterDeathCause.CRUSHED,

                        /*
                         * Crushing kills immediately.
                         * A short window is sufficient.
                         */
                        System.currentTimeMillis()
                                +
                                2_000L
                )
        );
    }

    private void markFlung(
            Player player
    ) {

        /*
         * Do NOT replace CRUSHED with FLUNG if the player
         * is already in the middle of being killed by a foot.
         */
        ShifterDeathRecord existing =
                SHIFTER_DEATH_RECORDS.get(
                        player.getUniqueId()
                );

        if (existing != null
                &&
                existing.cause()
                        ==
                        ShifterDeathCause.CRUSHED
                &&
                existing.expiresAt()
                        >
                        System.currentTimeMillis()) {

            return;
        }

        SHIFTER_DEATH_RECORDS.put(
                player.getUniqueId(),
                new ShifterDeathRecord(
                        ShifterDeathCause.FLUNG,
                        System.currentTimeMillis()
                                +
                                FLUNG_DEATH_WINDOW_MILLIS
                )
        );
    }

    /*
     * Called by WalkerDeathListener.
     *
     * Consuming it means the record cannot leak into
     * another death after respawn.
     */
    public static ShifterDeathCause consumeDeathCause(
            UUID playerId
    ) {

        ShifterDeathRecord record =
                SHIFTER_DEATH_RECORDS.remove(
                        playerId
                );

        if (record == null) {
            return null;
        }

        if (record.expiresAt()
                <
                System.currentTimeMillis()) {

            return null;
        }

        return record.cause();
    }

    private void cleanupDeathRecords() {

        long now =
                System.currentTimeMillis();

        SHIFTER_DEATH_RECORDS
                .entrySet()
                .removeIf(
                        entry ->
                                entry.getValue()
                                        .expiresAt()
                                        <
                                        now
                );
    }

    /*
     * ========================================
     * BOSS BAR
     * ========================================
     */

    private void updateBossBar() {

        if (utilityMode) {

            return;
        }

        if (phase ==
                WalkerPhase.PHASE_ONE_LEGS) {

            double health =
                    0.0;

            double maxHealth =
                    0.0;

            for (WalkerSegment segment :
                    legSegments) {

                health +=
                        segment.getHealth();

                maxHealth +=
                        segment.getMaxHealth();
            }

            bossBar.updatePhaseOne(
                    health,
                    maxHealth
            );

            return;
        }

        if (phase ==
                WalkerPhase.PHASE_TWO_CORE) {

            bossBar.updatePhaseTwo(
                    coreSegment.getHealth(),
                    coreSegment.getMaxHealth()
            );
        }
    }

    /*
     * ========================================
     * HELPERS
     * ========================================
     */

    private boolean isWalkerController(
            Player player
    ) {

        return player.getUniqueId()
                .equals(
                        walker.getPlayer()
                                .getUniqueId()
                );
    }

    private List<LivingEntity> getNearbyLivingEntities(
            Location center,
            double radius
    ) {

        List<LivingEntity> livingEntities =
                new ArrayList<>();

        for (Entity entity :
                center.getWorld()
                        .getNearbyEntities(
                                center,
                                radius,
                                radius,
                                radius
                        )) {

            if (entity instanceof LivingEntity livingEntity) {

                livingEntities.add(
                        livingEntity
                );
            }
        }

        return livingEntities;
    }

    private void cleanupCooldowns() {

        collisionCooldown
                .entrySet()
                .removeIf(
                        entry ->
                                tickCounter
                                        -
                                        entry.getValue()
                                        >
                                        COLLISION_COOLDOWN
                                                *
                                                4
                );
    }

    private double lerp(
            double start,
            double end,
            double t
    ) {

        return start
                +
                (
                        end
                                -
                                start
                )
                        *
                        t;
    }

    private double smoothStep(
            double value
    ) {

        double t =
                Math.max(
                        0.0,
                        Math.min(
                                1.0,
                                value
                        )
                );

        return t
                *
                t
                *
                (
                        3.0
                                -
                                2.0
                                        *
                                        t
                );
    }

    private List<WalkerSegment> getAllSegments() {

        List<WalkerSegment> result =
                new ArrayList<>(
                        legSegments
                );

        if (coreSegment != null) {

            result.add(
                    coreSegment
            );
        }

        return result;
    }

    public WalkerPhase getPhase() {

        return phase;
    }

    public boolean isDefeated() {

        return phase ==
                WalkerPhase.DEFEATED;
    }

    public static WalkerSegment findSegment(
            UUID entityId
    ) {

        return SEGMENT_REGISTRY.get(
                entityId
        );
    }

    public void remove() {

        for (WalkerSegment segment :
                getAllSegments()) {

            SEGMENT_REGISTRY.remove(
                    segment.getHitbox()
                            .getUniqueId()
            );

            if (!segment.getHitbox()
                    .isDead()) {

                segment.getHitbox()
                        .remove();
            }
        }

        bossBar.remove();

        collisionCooldown.clear();

        debugHitboxesEnabled =
                false;
    }

    /*
     * ========================================
     * DEBUG HITBOX VISUALIZATION
     * ========================================
     *
     * END_ROD lines = actual Interaction bounding boxes.
     *
     * FLAME markers = entity origin markers:
     * - Java BlockDisplay anchor
     * - Interaction entity location
     */

    private void renderDebugHitboxes() {

        if (!debugHitboxesEnabled) {
            return;
        }

        for (WalkerSegment segment :
                getAllSegments()) {

            if (segment.isDestroyed()) {
                continue;
            }

            Interaction hitbox =
                    segment.getHitbox();

            if (hitbox == null
                    ||
                    hitbox.isDead()
                    ||
                    !hitbox.isValid()) {

                continue;
            }

            /*
             * Actual attackable Interaction bounding box.
             */
            drawBoundingBox(
                    hitbox.getWorld(),
                    hitbox.getBoundingBox()
            );

            /*
             * Exact Java BlockDisplay entity anchor.
             */
            drawMarker(
                    segment.getModelPart()
                            .getDisplayAnchorLocation()
            );

            /*
             * Exact Interaction entity location.
             */
            drawMarker(
                    hitbox.getLocation()
            );
        }
    }

    private void drawBoundingBox(
            World world,
            BoundingBox box
    ) {

        double minX =
                box.getMinX();

        double maxX =
                box.getMaxX();

        double minY =
                box.getMinY();

        double maxY =
                box.getMaxY();

        double minZ =
                box.getMinZ();

        double maxZ =
                box.getMaxZ();

        /*
         * Bottom rectangle.
         */
        drawParticleLine(
                world,
                minX, minY, minZ,
                maxX, minY, minZ
        );

        drawParticleLine(
                world,
                maxX, minY, minZ,
                maxX, minY, maxZ
        );

        drawParticleLine(
                world,
                maxX, minY, maxZ,
                minX, minY, maxZ
        );

        drawParticleLine(
                world,
                minX, minY, maxZ,
                minX, minY, minZ
        );

        /*
         * Top rectangle.
         */
        drawParticleLine(
                world,
                minX, maxY, minZ,
                maxX, maxY, minZ
        );

        drawParticleLine(
                world,
                maxX, maxY, minZ,
                maxX, maxY, maxZ
        );

        drawParticleLine(
                world,
                maxX, maxY, maxZ,
                minX, maxY, maxZ
        );

        drawParticleLine(
                world,
                minX, maxY, maxZ,
                minX, maxY, minZ
        );

        /*
         * Vertical edges.
         */
        drawParticleLine(
                world,
                minX, minY, minZ,
                minX, maxY, minZ
        );

        drawParticleLine(
                world,
                maxX, minY, minZ,
                maxX, maxY, minZ
        );

        drawParticleLine(
                world,
                maxX, minY, maxZ,
                maxX, maxY, maxZ
        );

        drawParticleLine(
                world,
                minX, minY, maxZ,
                minX, maxY, maxZ
        );
    }

    private void drawParticleLine(
            World world,
            double startX,
            double startY,
            double startZ,
            double endX,
            double endY,
            double endZ
    ) {

        Vector start =
                new Vector(
                        startX,
                        startY,
                        startZ
                );

        Vector end =
                new Vector(
                        endX,
                        endY,
                        endZ
                );

        Vector difference =
                end.clone()
                        .subtract(
                                start
                        );

        double length =
                difference.length();

        /*
         * Dense enough to read as an actual wireframe,
         * without flooding the client every tick.
         */
        int steps =
                Math.max(
                        1,
                        (int) Math.ceil(
                                length / 0.75
                        )
                );

        for (int i = 0;
             i <= steps;
             i++) {

            double t =
                    i
                            /
                            (double) steps;

            Vector point =
                    start.clone()
                            .add(
                                    difference.clone()
                                            .multiply(
                                                    t
                                            )
                            );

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

    private void drawMarker(
            Location location
    ) {

        if (location == null
                ||
                location.getWorld() == null) {

            return;
        }

        World world =
                location.getWorld();

        double radius =
                0.75;

        /*
         * A small flame cluster centered around the
         * exact entity origin.
         */
        world.spawnParticle(
                Particle.FLAME,
                location,
                6,
                radius,
                radius,
                radius,
                0.01
        );
    }

    /*
     * ========================================
     * DEBUG / TEST CONTROLS
     * ========================================
     *
     * These deliberately use the REAL combat paths.
     *
     * We do not simply set:
     *
     *     phase = PHASE_TWO_CORE
     *
     * because that would skip leg destruction,
     * model updates, boss bars, Phase 2 setup, etc.
     */

    public boolean debugToggleHitboxes(
            Player viewer
    ) {

        debugHitboxesEnabled =
                !debugHitboxesEnabled;

        System.out.println(
                "[Shifter] DEBUG HITBOXES = "
                        + debugHitboxesEnabled
                        + " requested by "
                        + viewer.getName()
        );

        return debugHitboxesEnabled;
    }

    public boolean areDebugHitboxesEnabled() {

        return debugHitboxesEnabled;
    }

    public List<String> getDebugStatus() {

        List<String> lines = new ArrayList<>();

        lines.add("§6§lSHIFTER DEBUG");
        lines.add("§7Phase: §f" + phase);
        lines.add("§7Phase 2 ticks: §f" + phaseTwoTicks);

        List<Integer> legIndexes =
                legSegments.stream()
                        .map(WalkerSegment::getLegIndex)
                        .distinct()
                        .sorted()
                        .toList();

        for (int i = 0; i < legIndexes.size(); i++) {

            int internalIndex = legIndexes.get(i);

            int alive = 0;
            double health = 0.0;
            double maxHealth = 0.0;

            for (WalkerSegment segment : legSegments) {

                if (segment.getLegIndex() != internalIndex) {
                    continue;
                }

                if (!segment.isDestroyed()) {
                    alive++;
                }

                health += segment.getHealth();
                maxHealth += segment.getMaxHealth();
            }

            lines.add(
                    "§7Leg " + (i + 1)
                            + ": §f"
                            + alive
                            + "/5 segments §8("
                            + (int) health
                            + "/"
                            + (int) maxHealth
                            + " HP)"
            );
        }

        if (coreSegment != null) {

            lines.add(
                    "§7Core: §f"
                            + (int) coreSegment.getHealth()
                            + "/"
                            + (int) coreSegment.getMaxHealth()
                            + " HP"
            );
        }

        return lines;
    }

    public int debugDestroyLeg(int displayLeg) {

        if (phase != WalkerPhase.PHASE_ONE_LEGS) {
            return 0;
        }

        List<Integer> legIndexes =
                legSegments.stream()
                        .map(WalkerSegment::getLegIndex)
                        .distinct()
                        .sorted()
                        .toList();

        if (displayLeg < 1 || displayLeg > legIndexes.size()) {
            return 0;
        }

        int internalIndex =
                legIndexes.get(displayLeg - 1);

        int destroyed = 0;

        for (WalkerSegment segment :
                new ArrayList<>(legSegments)) {

            if (segment.getLegIndex() != internalIndex) {
                continue;
            }

            if (segment.isDestroyed()) {
                continue;
            }

            debugDestroySegment(segment);
            destroyed++;
        }

        updateBossBar();

        return destroyed;
    }

    public int debugEnterPhaseTwo() {

        if (phase != WalkerPhase.PHASE_ONE_LEGS) {
            return 0;
        }

        int destroyed = 0;

        for (WalkerSegment segment :
                new ArrayList<>(legSegments)) {

            if (segment.isDestroyed()) {
                continue;
            }

            debugDestroySegment(segment);
            destroyed++;
        }

        if (phase == WalkerPhase.PHASE_ONE_LEGS
                && areAllLegsDestroyed()) {

            beginPhaseTwo();
        }

        updateBossBar();

        return destroyed;
    }

    public boolean debugGroundPound() {

        if (phase != WalkerPhase.PHASE_TWO_CORE) {
            return false;
        }

        groundPound();
        return true;
    }

    public double debugSetCoreHealth(double targetHealth) {

        if (phase != WalkerPhase.PHASE_TWO_CORE) {
            return -1.0;
        }

        if (coreSegment == null || coreSegment.isDestroyed()) {
            return -1.0;
        }

        if (targetHealth <= 0.0) {
            debugKillCore();
            return 0.0;
        }

        targetHealth =
                Math.min(
                        targetHealth,
                        coreSegment.getMaxHealth()
                );

        double current =
                coreSegment.getHealth();

        /*
         * Debug command only lowers health.
         */
        if (targetHealth >= current) {
            return current;
        }

        coreSegment.damage(
                current - targetHealth
        );

        if (coreSegment.isDestroyed()) {
            onSegmentDestroyed(coreSegment);
        }

        updateBossBar();

        return coreSegment.getHealth();
    }

    public boolean debugKillCore() {

        if (phase != WalkerPhase.PHASE_TWO_CORE) {
            return false;
        }

        if (coreSegment == null || coreSegment.isDestroyed()) {
            return false;
        }

        debugDestroySegment(coreSegment);

        updateBossBar();

        return true;
    }

    public void debugDefeat() {

        if (phase == WalkerPhase.DEFEATED) {
            return;
        }

        defeat();
    }

    private void debugDestroySegment(
            WalkerSegment segment
    ) {

        if (segment == null || segment.isDestroyed()) {
            return;
        }

        segment.damage(
                segment.getMaxHealth() + 1.0
        );

        if (segment.isDestroyed()) {
            onSegmentDestroyed(segment);
        }
    }
}