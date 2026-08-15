package org.spud114.shifter.walker.combat;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.WalkerLeg;
import org.spud114.shifter.walker.WalkerModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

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

    private final Walker walker;

    private final WalkerModel model;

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

        updateBossBar();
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

        updateHitboxes();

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

        if (phase ==
                WalkerPhase.DEFEATED) {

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

            smashTerrain(
                    foot,
                    GROUND_POUND_RADIUS,
                    GROUND_POUND_DEPTH
            );

            crushLivingEntitiesAtFoot(
                    foot,
                    GROUND_POUND_RADIUS
            );
        }

        Location center =
                walker.getRootLocation();

        World world =
                center.getWorld();

        world.playSound(
                center,
                Sound.ENTITY_GENERIC_EXPLODE,
                10.0f,
                0.4f
        );

        world.spawnParticle(
                Particle.EXPLOSION_EMITTER,
                center,
                8,
                20,
                4,
                20,
                0
        );

        knockbackLivingEntitiesFrom(
                center,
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

        phase =
                WalkerPhase.DEFEATED;

        bossBar.defeated();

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

            smashBlocksInsideHitbox(
                    hitbox.getBoundingBox(),
                    hitbox.getWorld()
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
                            block
                    );
                }
            }
        }
    }

    private void smashBlocksInsideHitbox(
            BoundingBox box,
            World world
    ) {

        double padding =
                0.15;

        int minX =
                (int) Math.floor(
                        box.getMinX()
                                -
                                padding
                );

        int maxX =
                (int) Math.floor(
                        box.getMaxX()
                                +
                                padding
                );

        int minY =
                (int) Math.floor(
                        box.getMinY()
                                -
                                padding
                );

        int maxY =
                (int) Math.floor(
                        box.getMaxY()
                                +
                                padding
                );

        int minZ =
                (int) Math.floor(
                        box.getMinZ()
                                -
                                padding
                );

        int maxZ =
                (int) Math.floor(
                        box.getMaxZ()
                                +
                                padding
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
                            block
                    );

                    /*
                     * A walking Shifter may destroy structures,
                     * but never excavate the platform its current
                     * feet are standing on.
                     */
                    if (isProtectedFootSupport(
                            block
                    )) {

                        continue;
                    }

                    smashBlock(
                            block
                    );
                }
            }
        }
    }

    private void smashBlock(
            Block block
    ) {

        BlockData oldData =
                block.getBlockData();

        Location center =
                block.getLocation()
                        .add(
                                0.5,
                                0.5,
                                0.5
                        );

        World world =
                block.getWorld();

        block.setType(
                Material.AIR,
                false
        );

        /*
         * Don't spawn thousands of particles.
         */
        if (Math.random() <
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

                    block.setType(
                            Material.AIR,
                            false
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
             * Players receive the custom death message.
             */
            if (entity instanceof Player player) {

                markCrushed(
                        player
                );
            }

            /*
             * This works for:
             *
             * players
             * villagers
             * mannequins
             * armor stands
             * zombies
             * animals
             * etc.
             */
            entity.setHealth(
                    0.0
            );
        }
    }

    private void killLivingEntityByShifter(
            LivingEntity entity,
            boolean crushed
    ) {

        if (entity == null
                || entity.isDead()
                || !entity.isValid()) {

            return;
        }

        /*
         * ========================================
         * MANNEQUIN SPECIAL CASE
         * ========================================
         *
         * Do NOT use setHealth(0) on mannequins.
         *
         * On this server/version that puts them into
         * a DYING pose which Minecraft then cannot
         * serialize when the chunk saves.
         *
         * Remove them directly instead.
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

        killLivingEntityByShifter(
                entity,
                true
        );

        /*
         * ========================================
         * OTHER LIVING ENTITIES
         * ========================================
         *
         * Villagers, zombies, animals, etc.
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
    }
}