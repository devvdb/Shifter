package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The real second miniboss.
 *
 * PHASE 1
 * - full supplied BlockDisplay model
 * - walks around the arena
 * - slams its two Bedrock fists at players
 * - axes can chip it directly
 * - Sniper Disruptor shot disables it
 * - while disabled, a Mace hit on its HEAD removes exactly
 *   18% of max health
 *
 * PHASE 2 (50% HP)
 * - body breaks away and only the head remains
 * - head flies around through lightning
 * - bow / crossbow hits lower the flying head
 * - Technician Magnet drags the lowered head toward them
 * - while Magnet-held, axes and maces can damage the head
 *
 * Death hands progression back to NetherBossGatewayManager,
 * which issues Story Compass 6 and the final Matrix message.
 */
public class NetherTitanBossManager
        implements Listener {

    private static final String TAG =
            "shifter_nether_titan";

    private static final double MAX_HEALTH =
            1000.0;

    private static final double PHASE_TWO_HEALTH =
            MAX_HEALTH * 0.50;

    private static final double MACE_HEAD_FRACTION =
            0.18;

    private static final int PHASE_ONE_STUN_TICKS =
            20 * 8;

    private static final int WALK_BEFORE_SLAM_TICKS =
            20 * 6;

    private static final int SLAM_WINDUP_TICKS =
            24;

    private static final int SLAM_RECOVER_TICKS =
            24;

    private static final double SLAM_RADIUS =
            6.0;

    private static final double SLAM_DAMAGE =
            10.0;

    /*
     * The original summon-model transforms are stored in MODEL.
     *
     * User requirement: The Divider should be 1.5x smaller than
     * that original display model.
     *
     * 1 / 1.5 = 0.666666...
     */
    private static final float MODEL_SCALE =
            2.0f / 3.0f;

    private static final double WALK_SPEED =
            0.22;

    private static final double AXE_DAMAGE =
            18.0;

    private static final double PHASE_TWO_BOW_DAMAGE =
            12.0;

    private static final double PHASE_TWO_CROSSBOW_DAMAGE =
            16.0;

    private static final double PHASE_TWO_MACE_DAMAGE =
            70.0;

    private static final double PHASE_TWO_AXE_DAMAGE =
            24.0;

    private static final double PHASE_TWO_ORBIT_RADIUS =
            22.0;

    private static final double PHASE_TWO_BASE_HEIGHT =
            26.0;

    private static final double MAGNET_REQUIRED_HEIGHT =
            17.0;

    private static final double BOW_LOWER_AMOUNT =
            2.25;

    private static final int MAGNET_PULL_TICKS =
            20 * 3;

    private static final int MAGNET_HELD_TICKS =
            20 * 7;

    private static final double MAGNET_RANGE =
            36.0;

    private static final int LIGHTNING_INTERVAL_TICKS =
            30;

    private enum State {
        WALKING,
        SLAM_WINDUP,
        SLAM_RECOVER,
        DISABLED,
        PHASE_TWO_FLYING,
        PHASE_TWO_MAGNET_PULL,
        PHASE_TWO_HELD,
        DYING,
        DEAD
    }

    /*
     * The transforms below are a decomposition of the exact
     * matrices supplied by the user.
     *
     * Translation and scale are exact from the original summon.
     * Quaternion is the normalized rotation component of each
     * original orthogonal matrix.
     */
    private record PartDefinition(
            Material material,
            float tx,
            float ty,
            float tz,
            float sx,
            float sy,
            float sz,
            float qx,
            float qy,
            float qz,
            float qw,
            boolean head,
            boolean fist
    ) {
    }

    private static final List<PartDefinition> MODEL =
            List.of(
                    new PartDefinition(Material.BEDROCK,5.125f,0f,-10.5f,8f,5f,6f,0f,-0.5f,0f,0.8660254f,false,false),
                    new PartDefinition(Material.BEDROCK,-9.75f,0f,11.8125f,8f,5f,6f,0f,0f,0f,1f,false,false),

                    new PartDefinition(Material.CRYING_OBSIDIAN,3.5f,4.5f,-1.1875f,6.0625f,11.875f,5f,-0.0773645f,0.2547079f,0.0306303f,0.9634316f,false,false),
                    new PartDefinition(Material.CRYING_OBSIDIAN,-2.528125f,4.2925f,17.80875f,6.0625f,11.875f,5f,-0.0516845f,0.7022993f,0.0652089f,0.7070023f,false,false),

                    new PartDefinition(Material.CRYING_OBSIDIAN,2.1875f,16.9375f,-2.1875f,6.0625f,9.4375f,5f,0.0964292f,0.2532599f,-0.0336099f,0.9619934f,false,false),
                    new PartDefinition(Material.CRYING_OBSIDIAN,-4.948125f,17.4125f,17.998125f,6.0625f,9.4375f,5f,0.0815909f,0.6987394f,-0.0853307f,0.7055671f,false,false),

                    new PartDefinition(Material.NETHERITE_BLOCK,4f,26f,-0.25f,5.75f,2.8125f,14.4375f,0f,-0.2254612f,0f,0.9742521f,false,false),
                    new PartDefinition(Material.NETHERITE_BLOCK,2.875f,29.125f,-2.875f,9.1875f,4.0625f,16.8125f,0f,-0.2254612f,0f,0.9742521f,false,false),

                    new PartDefinition(Material.CRYING_OBSIDIAN,0.1875f,29.4375f,-6.4375f,19.125f,21.5f,22.5f,-0.0663673f,-0.2128509f,0.235979f,0.9458349f,false,false),

                    /*
                     * The End Portal Frame is the detachable
                     * flying head and the Mace target.
                     */
                    new PartDefinition(Material.END_PORTAL_FRAME,-6.125f,44.3125f,-2.8125f,10f,10f,10f,-0.1129352f,-0.165043f,0.6274561f,0.7525326f,true,false),

                    new PartDefinition(Material.CRYING_OBSIDIAN,3.125f,43.875f,-7.0625f,6.0625f,9.4375f,5f,0.1751478f,0.4381588f,0.2914005f,0.8321213f,false,false),
                    new PartDefinition(Material.CRYING_OBSIDIAN,3.125f,38.1875f,-9.75f,6.0625f,9.4375f,7.1875f,0.078149f,0.4826294f,0.0551283f,0.8705874f,false,false),
                    new PartDefinition(Material.CRYING_OBSIDIAN,-4.9375f,44.25f,17.5f,6.0625f,9.4375f,5f,0.2914005f,0.8321213f,-0.1751478f,-0.4381588f,false,false),
                    new PartDefinition(Material.CRYING_OBSIDIAN,-4.9375f,38.5625f,20.1875f,6.0625f,9.4375f,7.1875f,0.0551283f,0.8705874f,-0.078149f,-0.4826294f,false,false),

                    /*
                     * Two giant Bedrock fists.
                     */
                    new PartDefinition(Material.BEDROCK,9.625f,29.6875f,-16.0625f,9f,9f,9f,0f,-0.5f,0f,0.8660254f,false,true),
                    new PartDefinition(Material.BEDROCK,-5.4375f,29.6875f,16.25f,9f,9f,9f,0f,0.7071068f,0f,-0.7071068f,false,true)
            );

    private static final class Part {

        final PartDefinition definition;

        final BlockDisplay display;

        Part(
                PartDefinition definition,
                BlockDisplay display
        ) {

            this.definition =
                    definition;

            this.display =
                    display;
        }
    }

    private final Shifter plugin;

    private final NamespacedKey sniperProjectileKey;

    private final NamespacedKey crossbowProjectileKey;

    private final List<Part> parts =
            new ArrayList<>();

    private final Set<UUID> participants =
            new HashSet<>();

    private Interaction bodyHitbox;

    /*
     * Separate lower-body hitboxes are required because the main
     * body Interaction starts above the feet. Without these,
     * swinging an axe directly at either visible leg/foot never
     * generates EntityDamageByEntityEvent for the Divider.
     */
    private Interaction rightLegHitbox;

    private Interaction leftLegHitbox;

    private Interaction headHitbox;

    private BossBar bossBar;

    private State state =
            State.DEAD;

    private Location arenaCenter;

    private Location root;

    private Location slamTarget;

    /*
     * The player selected for the next Hulk-style smash.
     * We keep the UUID so the head and slam target can continue
     * following that player during the windup instead of aiming
     * at a stale snapshot.
     */
    private UUID slamVictimId;

    /*
     * Visual walking cycle for the six lower leg pieces.
     */
    private double walkCycle;

    private boolean walkingVisual;

    private Location phaseTwoHeadLocation;

    private UUID magnetTechnician;

    private double health =
            MAX_HEALTH;

    private int stateTicks;

    private int slamCountdown =
            WALK_BEFORE_SLAM_TICKS;

    private double modelYaw;

    private double phaseTwoAngle;

    private double phaseTwoHeight =
            PHASE_TWO_BASE_HEIGHT;

    private int lightningTicks;

    public NetherTitanBossManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.sniperProjectileKey =
                new NamespacedKey(
                        plugin,
                        "nether_titan_sniper_shot"
                );

        this.crossbowProjectileKey =
                new NamespacedKey(
                        plugin,
                        "nether_titan_crossbow_shot"
                );
    }

    /*
     * ========================================
     * START
     * ========================================
     */

    public boolean debugStart(
            Player player
    ) {

        Location configured =
                plugin.getNetherBossGatewayManager()
                        .getBossArena();

        if (configured == null) {

            player.sendMessage(
                    "§cSet the second miniboss arena first with /shift item setnetherbossarena."
            );

            return false;
        }

        Set<UUID> ids =
                new HashSet<>();

        for (Player participant :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {

            ids.add(
                    participant.getUniqueId()
            );
        }

        ids.add(
                player.getUniqueId()
        );

        start(
                configured,
                ids
        );

        return true;
    }

    public void start(
            Location center,
            Collection<UUID> playerIds
    ) {

        if (center == null
                ||
                center.getWorld() == null) {

            return;
        }

        shutdown();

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

        arenaCenter =
                center.clone();

        root =
                center.clone();

        health =
                MAX_HEALTH;

        state =
                State.WALKING;

        stateTicks =
                0;

        slamCountdown =
                WALK_BEFORE_SLAM_TICKS;

        slamVictimId =
                null;

        walkCycle =
                0.0;

        walkingVisual =
                false;

        /*
         * The supplied original model faces -Z.
         * A 180-degree base yaw makes its visual front agree
         * with our +Z movement convention.
         */
        modelYaw =
                180.0;

        phaseTwoAngle =
                0;

        phaseTwoHeight =
                PHASE_TWO_BASE_HEIGHT;

        lightningTicks =
                0;

        spawnFullModel();

        createBossBar();

        for (Player player :
                onlineParticipants()) {

            player.sendTitle(
                    "§8§lTHE DIVIDER",
                    "§7The Divider has chosen its prey.",
                    10,
                    55,
                    15
            );

            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WARDEN_EMERGE,
                    2.2f,
                    0.65f
            );
        }
    }

    public boolean isActive() {

        return state
                !=
                State.DEAD;
    }

    /**
     * /shift debug dividerkill
     *
     * Runs the Divider's normal death animation and normal
     * second-miniboss progression.
     */
    public boolean debugKill(
            Player player
    ) {

        if (!isActive()) {

            if (player != null) {

                player.sendMessage(
                        "§cThere is no active Divider to kill."
                );
            }

            return false;
        }

        health =
                0.0;

        beginDeath();

        if (player != null) {

            player.sendMessage(
                    "§6DEBUG: §fDivider death sequence started."
            );
        }

        return true;
    }

    /**
     * /shift debug boss2complete
     *
     * Immediate bypass. Unlike dividerkill, this does not wait
     * for the 60-tick death animation. It removes the active
     * Divider if present and immediately advances the story.
     */
    public boolean debugComplete(
            Player player
    ) {

        if (isActive()) {

            state =
                    State.DEAD;

            removeEntities();
        }

        plugin.getNetherBossGatewayManager()
                .completeSecondBoss();

        if (player != null) {

            player.sendMessage(
                    "§6DEBUG: §fDivider stage completed."
            );
        }

        return true;
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick() {

        if (state
                ==
                State.DEAD) {

            return;
        }

        stateTicks++;

        /*
         * Interaction hitboxes are excellent for melee, but
         * projectile collision against them can vary by server
         * implementation. Proximity scanning makes the Sniper
         * and Phase-2 ranged mechanics deterministic.
         */
        checkNearbyProjectiles();

        switch (state) {

            case WALKING ->
                    tickWalking();

            case SLAM_WINDUP ->
                    tickSlamWindup();

            case SLAM_RECOVER ->
                    tickSlamRecover();

            case DISABLED ->
                    tickDisabled();

            case PHASE_TWO_FLYING ->
                    tickPhaseTwoFlying();

            case PHASE_TWO_MAGNET_PULL ->
                    tickPhaseTwoMagnetPull();

            case PHASE_TWO_HELD ->
                    tickPhaseTwoHeld();

            case DYING ->
                    tickDying();

            case DEAD -> {
            }
        }

        updateVisuals();

        updateBossBar();
    }

    /*
     * ========================================
     * PHASE 1 — WALK + FIST SLAM
     * ========================================
     */

    private void tickWalking() {

        walkingVisual =
                false;

        Player target =
                closestParticipant(
                        root,
                        90.0
                );

        if (target != null) {

            Vector toTarget =
                    target.getLocation()
                            .toVector()
                            .subtract(
                                    root.toVector()
                            );

            toTarget.setY(
                    0
            );

            double distance =
                    toTarget.length();

            if (distance
                    >
                    14.0) {

                Vector movement =
                        toTarget.normalize()
                                .multiply(
                                        WALK_SPEED
                                );

                root.add(
                        movement
                );

                walkingVisual =
                        true;

                walkCycle +=
                        0.34;

                /*
                 * The original display model's forward axis is -Z,
                 * so add 180 degrees to the movement-facing yaw.
                 */
                modelYaw =
                        Math.toDegrees(
                                Math.atan2(
                                        -movement.getX(),
                                        movement.getZ()
                                )
                        )
                                +
                                180.0;
            }
        }

        slamCountdown--;

        if (slamCountdown
                >
                0) {

            return;
        }

        Player slamVictim =
                closestParticipant(
                        root,
                        70.0
                );

        if (slamVictim == null) {

            slamCountdown =
                    40;

            return;
        }

        slamVictimId =
                slamVictim.getUniqueId();

        slamTarget =
                slamVictim.getLocation()
                        .clone();

        state =
                State.SLAM_WINDUP;

        stateTicks =
                0;

        broadcast(
                "§4The Divider raises both arms!"
        );

        slamVictim.playSound(
                slamVictim.getLocation(),
                Sound.ENTITY_WARDEN_HEARTBEAT,
                1.4f,
                0.7f
        );
    }

    private void tickSlamWindup() {

        /*
         * The Divider keeps watching the selected player while
         * both arms rise. The smash therefore follows the live
         * target instead of the location where the target stood
         * when the windup first began.
         */
        if (slamVictimId != null) {

            Player victim =
                    Bukkit.getPlayer(
                            slamVictimId
                    );

            if (victim != null
                    &&
                    victim.isOnline()
                    &&
                    root != null
                    &&
                    victim.getWorld()
                            ==
                            root.getWorld()) {

                slamTarget =
                        victim.getLocation()
                                .clone();
            }
        }

        if (stateTicks
                <
                SLAM_WINDUP_TICKS) {

            return;
        }

        executeSlam();

        state =
                State.SLAM_RECOVER;

        stateTicks =
                0;
    }

    private void executeSlam() {

        if (slamTarget == null) {
            return;
        }

        World world =
                slamTarget.getWorld();

        world.spawnParticle(
                Particle.EXPLOSION_EMITTER,
                slamTarget.clone()
                        .add(
                                0,
                                1,
                                0
                        ),
                4,
                2.2,
                1.0,
                2.2,
                0
        );

        world.playSound(
                slamTarget,
                Sound.ENTITY_IRON_GOLEM_ATTACK,
                3.0f,
                0.45f
        );

        world.playSound(
                slamTarget,
                Sound.ENTITY_GENERIC_EXPLODE,
                2.2f,
                0.75f
        );

        for (Player player :
                onlineParticipants()) {

            if (player.getWorld()
                    !=
                    world) {

                continue;
            }

            double distance =
                    player.getLocation()
                            .distance(
                                    slamTarget
                            );

            if (distance
                    >
                    SLAM_RADIUS) {

                continue;
            }

            player.damage(
                    SLAM_DAMAGE
            );

            Vector knock =
                    player.getLocation()
                            .toVector()
                            .subtract(
                                    slamTarget.toVector()
                            );

            knock.setY(
                    0
            );

            if (knock.lengthSquared()
                    <
                    0.001) {

                knock =
                        new Vector(
                                1,
                                0,
                                0
                        );
            }

            knock.normalize()
                    .multiply(
                            1.25
                    );

            knock.setY(
                    0.55
            );

            player.setVelocity(
                    knock
            );
        }
    }

    private void tickSlamRecover() {

        if (stateTicks
                <
                SLAM_RECOVER_TICKS) {

            return;
        }

        state =
                State.WALKING;

        stateTicks =
                0;

        slamCountdown =
                WALK_BEFORE_SLAM_TICKS;

        slamTarget =
                null;

        slamVictimId =
                null;
    }

    /*
     * ========================================
     * PROJECTILE PROXIMITY
     * ========================================
     */

    private void checkNearbyProjectiles() {

        Location targetLocation =
                isPhaseTwo()
                        ?
                        phaseTwoHeadLocation
                        :
                        headWorldLocation();

        if (targetLocation == null
                ||
                targetLocation.getWorld() == null) {

            return;
        }

        double hitRadius =
                isPhaseTwo()
                        ?
                        7.0
                        :
                        18.0;

        for (AbstractArrow arrow :
                new ArrayList<>(
                        targetLocation.getWorld()
                                .getEntitiesByClass(
                                        AbstractArrow.class
                                )
                )) {

            if (!arrow.isValid()) {
                continue;
            }

            if (arrow.getLocation()
                    .distanceSquared(
                            targetLocation
                    )
                    >
                    hitRadius
                            *
                            hitRadius) {

                continue;
            }

            if (isPhaseOne()) {

                Byte sniper =
                        arrow.getPersistentDataContainer()
                                .get(
                                        sniperProjectileKey,
                                        PersistentDataType.BYTE
                                );

                if (sniper == null
                        ||
                        sniper
                                !=
                                (byte) 1) {

                    continue;
                }

                disablePhaseOne();

                arrow.remove();

                continue;
            }

            if (!isPhaseTwo()) {
                continue;
            }

            Byte crossbow =
                    arrow.getPersistentDataContainer()
                            .get(
                                    crossbowProjectileKey,
                                    PersistentDataType.BYTE
                            );

            double rangedDamage =
                    crossbow != null
                            &&
                            crossbow
                                    ==
                                    (byte) 1
                            ?
                            PHASE_TWO_CROSSBOW_DAMAGE
                            :
                            PHASE_TWO_BOW_DAMAGE;

            damage(
                    rangedDamage
            );

            phaseTwoHeight =
                    Math.max(
                            8.0,
                            phaseTwoHeight
                                    -
                                    BOW_LOWER_AMOUNT
                    );

            arrow.remove();
        }
    }

    /*
     * ========================================
     * SNIPER DISABLE
     * ========================================
     */

    @EventHandler
    public void onShoot(
            EntityShootBowEvent event
    ) {

        if (!(event.getEntity()
                instanceof Player)) {

            return;
        }

        ItemStack weapon =
                event.getBow();

        if (weapon == null) {
            return;
        }

        if (weapon.getType()
                ==
                Material.CROSSBOW) {

            event.getProjectile()
                    .getPersistentDataContainer()
                    .set(
                            crossbowProjectileKey,
                            PersistentDataType.BYTE,
                            (byte) 1
                    );
        }

        if (!isSniperDisruptor(
                weapon
        )) {

            return;
        }

        event.getProjectile()
                .getPersistentDataContainer()
                .set(
                        sniperProjectileKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );
    }

    @EventHandler
    public void onProjectileHit(
            ProjectileHitEvent event
    ) {

        if (state
                ==
                State.DEAD
                ||
                state
                        ==
                        State.DYING
                ||
                event.getHitEntity()
                        ==
                        null) {

            return;
        }

        Entity hit =
                event.getHitEntity();

        boolean body =
                bodyHitbox != null
                        &&
                        bodyHitbox.isValid()
                        &&
                        hit.getUniqueId()
                                .equals(
                                        bodyHitbox.getUniqueId()
                                );

        boolean head =
                headHitbox != null
                        &&
                        headHitbox.isValid()
                        &&
                        hit.getUniqueId()
                                .equals(
                                        headHitbox.getUniqueId()
                                );

        if (!body
                &&
                !head) {

            return;
        }

        Entity projectile =
                event.getEntity();

        if (isPhaseOne()) {

            Byte sniper =
                    projectile.getPersistentDataContainer()
                            .get(
                                    sniperProjectileKey,
                                    PersistentDataType.BYTE
                            );

            if (sniper != null
                    &&
                    sniper
                            ==
                            (byte) 1) {

                disablePhaseOne();

                projectile.remove();
            }

            return;
        }

        if (state
                !=
                State.PHASE_TWO_FLYING
                &&
                state
                        !=
                        State.PHASE_TWO_MAGNET_PULL
                &&
                state
                        !=
                        State.PHASE_TWO_HELD) {

            return;
        }

        if (!(projectile
                instanceof AbstractArrow)) {

            return;
        }

        Byte crossbow =
                projectile.getPersistentDataContainer()
                        .get(
                                crossbowProjectileKey,
                                PersistentDataType.BYTE
                        );

        double damage =
                crossbow != null
                        &&
                        crossbow
                                ==
                                (byte) 1
                        ?
                        PHASE_TWO_CROSSBOW_DAMAGE
                        :
                        PHASE_TWO_BOW_DAMAGE;

        damage(
                damage
        );

        /*
         * "Bow him down":
         * each ranged hit lowers the flying head, making the
         * Technician's eventual Magnet capture possible.
         */
        phaseTwoHeight =
                Math.max(
                        8.0,
                        phaseTwoHeight
                                -
                                BOW_LOWER_AMOUNT
                );

        projectile.remove();
    }

    private void disablePhaseOne() {

        if (!isPhaseOne()) {
            return;
        }

        state =
                State.DISABLED;

        stateTicks =
                0;

        setGlow(
                true,
                Color.AQUA
        );

        broadcast(
                "§b§lSNIPER DISRUPTION! §fThe Titan is disabled — strike its head with a Mace!"
        );

        if (root != null) {

            root.getWorld()
                    .playSound(
                            root,
                            Sound.BLOCK_BEACON_DEACTIVATE,
                            2.0f,
                            0.65f
                    );
        }
    }

    private void tickDisabled() {

        if (stateTicks
                <
                PHASE_ONE_STUN_TICKS) {

            return;
        }

        setGlow(
                false,
                null
        );

        state =
                State.WALKING;

        stateTicks =
                0;

        slamCountdown =
                40;
    }

    /*
     * ========================================
     * MELEE DAMAGE
     * ========================================
     */

    @EventHandler(
            ignoreCancelled = true
    )
    public void onMeleeDamage(
            EntityDamageByEntityEvent event
    ) {

        if (state
                ==
                State.DEAD
                ||
                state
                        ==
                        State.DYING
                ||
                !(event.getDamager()
                        instanceof Player player)) {

            return;
        }

        UUID hitId =
                event.getEntity()
                        .getUniqueId();

        boolean body =
                bodyHitbox != null
                        &&
                        bodyHitbox.isValid()
                        &&
                        bodyHitbox.getUniqueId()
                                .equals(
                                        hitId
                                );

        boolean rightLeg =
                rightLegHitbox != null
                        &&
                        rightLegHitbox.isValid()
                        &&
                        rightLegHitbox.getUniqueId()
                                .equals(
                                        hitId
                                );

        boolean leftLeg =
                leftLegHitbox != null
                        &&
                        leftLegHitbox.isValid()
                        &&
                        leftLegHitbox.getUniqueId()
                                .equals(
                                        hitId
                                );

        boolean leg =
                rightLeg
                        ||
                        leftLeg;

        boolean head =
                headHitbox != null
                        &&
                        headHitbox.isValid()
                        &&
                        headHitbox.getUniqueId()
                                .equals(
                                        hitId
                                );

        if (!body
                &&
                !leg
                &&
                !head) {

            return;
        }

        event.setCancelled(
                true
        );

        Material weapon =
                player.getInventory()
                        .getItemInMainHand()
                        .getType();

        if (isPhaseOne()) {

            if (head
                    &&
                    state
                            ==
                            State.DISABLED
                    &&
                    weapon
                            ==
                            Material.MACE) {

                double exactDamage =
                        MAX_HEALTH
                                *
                                MACE_HEAD_FRACTION;

                damage(
                        exactDamage
                );

                player.sendMessage(
                        "§6§lHEAD CRUSH: §f-18% Titan health"
                );

                root.getWorld()
                        .spawnParticle(
                                Particle.EXPLOSION,
                                headWorldLocation(),
                                14,
                                2,
                                2,
                                2,
                                0.05
                        );

                /*
                 * One precision Mace hit per disable window.
                 */
                if (health
                        >
                        PHASE_TWO_HEALTH) {

                    setGlow(
                            false,
                            null
                    );

                    state =
                            State.WALKING;

                    stateTicks =
                            0;

                    slamCountdown =
                            45;
                }

                return;
            }

            if (isAxe(
                    weapon
            )) {

                damage(
                        AXE_DAMAGE
                );

                return;
            }

            player.sendMessage(
                    state
                            ==
                            State.DISABLED
                            ?
                            "§cUse a Mace on its head, or keep using an axe."
                            :
                            "§cUse the Sniper Disruptor to disable it, or chip it with an axe."
            );

            return;
        }

        /*
         * Phase 2 requires the Technician to bring the head
         * into the melee window.
         */
        if (state
                !=
                State.PHASE_TWO_HELD) {

            player.sendMessage(
                    "§cBow the head lower, then have the Technician drag it in with The Magnet."
            );

            return;
        }

        if (weapon
                ==
                Material.MACE) {

            damage(
                    PHASE_TWO_MACE_DAMAGE
            );

            return;
        }

        if (isAxe(
                weapon
        )) {

            damage(
                    PHASE_TWO_AXE_DAMAGE
            );

            return;
        }

        player.sendMessage(
                "§cUse an axe or Mace while the Technician is holding the head."
        );
    }

    /*
     * ========================================
     * PHASE 2
     * ========================================
     */

    private void beginPhaseTwo() {

        if (state
                ==
                State.PHASE_TWO_FLYING
                ||
                state
                        ==
                        State.PHASE_TWO_MAGNET_PULL
                ||
                state
                        ==
                        State.PHASE_TWO_HELD
                ||
                state
                        ==
                        State.DYING
                ||
                state
                        ==
                        State.DEAD) {

            return;
        }

        Location head =
                headWorldLocation();

        /*
         * Remove everything except the End Portal Frame head.
         */
        Iterator<Part> iterator =
                parts.iterator();

        while (iterator.hasNext()) {

            Part part =
                    iterator.next();

            if (part.definition.head()) {
                continue;
            }

            if (part.display.isValid()) {

                part.display.remove();
            }

            iterator.remove();
        }

        if (bodyHitbox != null
                &&
                bodyHitbox.isValid()) {

            bodyHitbox.remove();
        }

        bodyHitbox =
                null;

        if (rightLegHitbox != null
                &&
                rightLegHitbox.isValid()) {

            rightLegHitbox.remove();
        }

        rightLegHitbox =
                null;

        if (leftLegHitbox != null
                &&
                leftLegHitbox.isValid()) {

            leftLegHitbox.remove();
        }

        leftLegHitbox =
                null;

        phaseTwoHeadLocation =
                head.clone();

        phaseTwoHeight =
                Math.max(
                        PHASE_TWO_BASE_HEIGHT,
                        phaseTwoHeadLocation.getY()
                                -
                                arenaCenter.getY()
                );

        phaseTwoAngle =
                0;

        state =
                State.PHASE_TWO_FLYING;

        stateTicks =
                0;

        setGlow(
                true,
                Color.RED
        );

        for (Player player :
                onlineParticipants()) {

            player.sendTitle(
                    "§4§lPHASE TWO",
                    "§cIts head tears free.",
                    8,
                    50,
                    12
            );
        }

        arenaCenter.getWorld()
                .strikeLightningEffect(
                        phaseTwoHeadLocation
                );
    }

    private void tickPhaseTwoFlying() {

        phaseTwoAngle +=
                0.045;

        double verticalWave =
                Math.sin(
                        phaseTwoAngle
                                *
                                2.0
                )
                        *
                        2.2;

        phaseTwoHeadLocation =
                arenaCenter.clone()
                        .add(
                                Math.cos(
                                        phaseTwoAngle
                                )
                                        *
                                        PHASE_TWO_ORBIT_RADIUS,
                                phaseTwoHeight
                                        +
                                        verticalWave,
                                Math.sin(
                                        phaseTwoAngle
                                )
                                        *
                                        PHASE_TWO_ORBIT_RADIUS
                        );

        lightningTicks++;

        if (lightningTicks
                >=
                LIGHTNING_INTERVAL_TICKS) {

            lightningTicks =
                    0;

            Player target =
                    randomParticipant();

            Location strike =
                    target == null
                            ?
                            phaseTwoHeadLocation
                            :
                            target.getLocation()
                                    .clone()
                                    .add(
                                            ThreadLocalRandom.current()
                                                    .nextDouble(
                                                            -3,
                                                            3
                                                    ),
                                            0,
                                            ThreadLocalRandom.current()
                                                    .nextDouble(
                                                            -3,
                                                            3
                                                    )
                                    );

            strike.getWorld()
                    .strikeLightningEffect(
                            strike
                    );
        }
    }

    /*
     * Called by DrifterManager's existing Technician Magnet
     * listener before Drifter-specific logic.
     */
    public boolean tryUseMagnet(
            Player technician
    ) {

        if (state
                !=
                State.PHASE_TWO_FLYING) {

            return false;
        }

        if (phaseTwoHeadLocation == null
                ||
                technician.getWorld()
                        !=
                        phaseTwoHeadLocation.getWorld()) {

            return false;
        }

        double distance =
                technician.getLocation()
                        .distance(
                                phaseTwoHeadLocation
                        );

        if (distance
                >
                MAGNET_RANGE) {

            technician.sendMessage(
                    "§cMove within "
                            +
                            (int) MAGNET_RANGE
                            +
                            " blocks of the Titan's head."
            );

            return true;
        }

        double relativeHeight =
                phaseTwoHeadLocation.getY()
                        -
                        technician.getLocation()
                                .getY();

        if (relativeHeight
                >
                MAGNET_REQUIRED_HEIGHT) {

            technician.sendMessage(
                    "§cThe head is still too high. Bow it down first!"
            );

            return true;
        }

        magnetTechnician =
                technician.getUniqueId();

        state =
                State.PHASE_TWO_MAGNET_PULL;

        stateTicks =
                0;

        technician.sendMessage(
                "§b§lMAGNET LOCK! §fDrag it in!"
        );

        technician.playSound(
                technician.getLocation(),
                Sound.BLOCK_BEACON_ACTIVATE,
                1.8f,
                1.45f
        );

        return true;
    }

    private void tickPhaseTwoMagnetPull() {

        Player technician =
                Bukkit.getPlayer(
                        magnetTechnician
                );

        if (technician == null
                ||
                !technician.isOnline()
                ||
                technician.getWorld()
                        !=
                        phaseTwoHeadLocation.getWorld()) {

            releasePhaseTwoHead();

            return;
        }

        Vector forward =
                technician.getLocation()
                        .getDirection();

        forward.setY(
                0
        );

        if (forward.lengthSquared()
                <
                0.001) {

            forward =
                    new Vector(
                            0,
                            0,
                            1
                    );
        }

        forward.normalize();

        Location lockPoint =
                technician.getLocation()
                        .clone()
                        .add(
                                forward.multiply(
                                        6.0
                                )
                        )
                        .add(
                                0,
                                3.0,
                                0
                        );

        Vector pull =
                lockPoint.toVector()
                        .subtract(
                                phaseTwoHeadLocation.toVector()
                        );

        double distance =
                pull.length();

        if (distance
                >
                0.15) {

            phaseTwoHeadLocation.add(
                    pull.normalize()
                            .multiply(
                                    Math.min(
                                            0.85,
                                            distance
                                    )
                            )
            );
        }

        /*
         * Visual tug-of-war:
         * the Technician is pulled a little toward the head
         * while holding the Magnet.
         */
        Vector technicianPull =
                phaseTwoHeadLocation.toVector()
                        .subtract(
                                technician.getLocation()
                                        .toVector()
                        );

        technicianPull.setY(
                0
        );

        if (technicianPull.lengthSquared()
                >
                0.01) {

            technician.setVelocity(
                    technician.getVelocity()
                            .multiply(
                                    0.65
                            )
                            .add(
                                    technicianPull.normalize()
                                            .multiply(
                                                    0.055
                                            )
                            )
            );
        }

        if (stateTicks
                >=
                MAGNET_PULL_TICKS
                ||
                distance
                        <=
                        6.5) {

            state =
                    State.PHASE_TWO_HELD;

            stateTicks =
                    0;

            setGlow(
                    true,
                    Color.ORANGE
            );

            broadcast(
                    "§6§lHEAD CAPTURED! §fAxes and Maces now!"
            );
        }
    }

    private void tickPhaseTwoHeld() {

        Player technician =
                Bukkit.getPlayer(
                        magnetTechnician
                );

        if (technician != null
                &&
                technician.isOnline()
                &&
                technician.getWorld()
                        ==
                        phaseTwoHeadLocation.getWorld()) {

            Vector forward =
                    technician.getLocation()
                            .getDirection();

            forward.setY(
                    0
            );

            if (forward.lengthSquared()
                    <
                    0.001) {

                forward =
                        new Vector(
                                0,
                                0,
                                1
                        );
            }

            forward.normalize();

            Location hold =
                    technician.getLocation()
                            .clone()
                            .add(
                                    forward.multiply(
                                            6.0
                                    )
                            )
                            .add(
                                    0,
                                    3.0,
                                    0
                            );

            phaseTwoHeadLocation =
                    phaseTwoHeadLocation.toVector()
                            .multiply(
                                    0.70
                            )
                            .add(
                                    hold.toVector()
                                            .multiply(
                                                    0.30
                                            )
                            )
                            .toLocation(
                                    hold.getWorld()
                            );
        }

        if (stateTicks
                <
                MAGNET_HELD_TICKS) {

            return;
        }

        releasePhaseTwoHead();
    }

    private void releasePhaseTwoHead() {

        magnetTechnician =
                null;

        state =
                State.PHASE_TWO_FLYING;

        stateTicks =
                0;

        setGlow(
                true,
                Color.RED
        );

        phaseTwoHeight =
                Math.max(
                        phaseTwoHeight,
                        20.0
                );
    }

    /*
     * ========================================
     * HEALTH / DEATH
     * ========================================
     */

    private void damage(
            double amount
    ) {

        health =
                Math.max(
                        0,
                        health
                                -
                                amount
                );

        Location effect =
                currentDamageLocation();

        if (effect != null) {

            effect.getWorld()
                    .spawnParticle(
                            Particle.DAMAGE_INDICATOR,
                            effect,
                            16,
                            2,
                            2,
                            2,
                            0.04
                    );

            effect.getWorld()
                    .playSound(
                            effect,
                            Sound.ENTITY_IRON_GOLEM_HURT,
                            1.5f,
                            0.7f
                    );
        }

        if (health
                <=
                0) {

            beginDeath();

            return;
        }

        if (health
                <=
                PHASE_TWO_HEALTH
                &&
                isPhaseOne()) {

            beginPhaseTwo();
        }
    }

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

        state =
                State.DYING;

        stateTicks =
                0;

        magnetTechnician =
                null;

        setGlow(
                true,
                Color.WHITE
        );

        broadcast(
                "§f§lTHE DIVIDER IS BREAKING APART."
        );
    }

    private void tickDying() {

        Location effect =
                currentDamageLocation();

        if (effect != null
                &&
                stateTicks % 2
                        ==
                        0) {

            effect.getWorld()
                    .spawnParticle(
                            Particle.ELECTRIC_SPARK,
                            effect,
                            20,
                            3,
                            3,
                            3,
                            0.08
                    );
        }

        if (stateTicks
                <
                60) {

            return;
        }

        if (effect != null) {

            effect.getWorld()
                    .spawnParticle(
                            Particle.EXPLOSION_EMITTER,
                            effect,
                            10,
                            5,
                            4,
                            5,
                            0
                    );

            effect.getWorld()
                    .playSound(
                            effect,
                            Sound.ENTITY_WARDEN_DEATH,
                            4.0f,
                            0.65f
                    );
        }

        for (Player player :
                onlineParticipants()) {

            player.sendTitle(
                    "§6§lSECOND MINIBOSS DEFEATED",
                    "§7The final signal awakens.",
                    8,
                    55,
                    15
            );
        }

        state =
                State.DEAD;

        removeEntities();

        plugin.getNetherBossGatewayManager()
                .completeSecondBoss();
    }

    /*
     * ========================================
     * MODEL
     * ========================================
     */

    private BlockData exactBlockData(
            Material material
    ) {

        return switch (material) {

            case BEDROCK ->
                    Bukkit.createBlockData(
                            "minecraft:bedrock"
                    );

            case CRYING_OBSIDIAN ->
                    Bukkit.createBlockData(
                            "minecraft:crying_obsidian"
                    );

            case NETHERITE_BLOCK ->
                    Bukkit.createBlockData(
                            "minecraft:netherite_block"
                    );

            case END_PORTAL_FRAME ->
                    Bukkit.createBlockData(
                            "minecraft:end_portal_frame[eye=false,facing=east]"
                    );

            default ->
                    material.createBlockData();
        };
    }

    /**
     * World-space origin for one model part, including the same
     * scaled translation, walking offset and model yaw used by
     * updateVisuals().
     */
    private Location partWorldLocation(
            int partIndex
    ) {

        if (root == null
                ||
                partIndex < 0
                ||
                partIndex >= MODEL.size()) {

            return root == null
                    ?
                    null
                    :
                    root.clone();
        }

        PartDefinition definition =
                MODEL.get(
                        partIndex
                );

        Quaternionf modelRotation =
                new Quaternionf()
                        .rotateY(
                                (float) Math.toRadians(
                                        modelYaw
                                )
                        );

        Vector3f offset =
                new Vector3f(
                        definition.tx()
                                *
                                MODEL_SCALE,
                        definition.ty()
                                *
                                MODEL_SCALE,
                        definition.tz()
                                *
                                MODEL_SCALE
                );

        applyWalkingLegOffset(
                partIndex,
                offset
        );

        modelRotation.transform(
                offset
        );

        return root.clone()
                .add(
                        offset.x,
                        offset.y,
                        offset.z
                );
    }

    /**
     * The leg Interaction starts around the visible Bedrock foot
     * and extends upward through the attached Crying-Obsidian leg.
     */
    private Location legHitboxLocation(
            boolean right
    ) {

        int footPartIndex =
                right
                        ?
                        0
                        :
                        1;

        Location foot =
                partWorldLocation(
                        footPartIndex
                );

        if (foot == null) {

            return root == null
                    ?
                    null
                    :
                    root.clone();
        }

        /*
         * Interaction height extends upward from its entity location.
         * Keep the origin close to floor level so the Bedrock foot
         * itself is hittable too.
         */
        return foot.clone()
                .add(
                        0,
                        0.25,
                        0
                );
    }

    private void spawnFullModel() {

        parts.clear();

        World world =
                root.getWorld();

        for (PartDefinition definition :
                MODEL) {

            BlockDisplay display =
                    world.spawn(
                            root,
                            BlockDisplay.class
                    );

            tag(
                    display
            );

            display.setBlock(
                    exactBlockData(
                            definition.material()
                    )
            );

            /*
             * Re-send the final BlockData one tick after spawn.
             *
             * This is intentional: Bedrock/Geyser display bridges can
             * otherwise render later BlockDisplay parts using the previous
             * part's netherite state.
             */
            Bukkit.getScheduler()
                    .runTask(
                            plugin,
                            () -> {

                                if (display.isValid()) {

                                    display.setBlock(
                                            exactBlockData(
                                                    definition.material()
                                            )
                                    );
                                }
                            }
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

            parts.add(
                    new Part(
                            definition,
                            display
                    )
            );
        }

        bodyHitbox =
                world.spawn(
                        root.clone()
                                .add(
                                        0,
                                        24
                                                *
                                                MODEL_SCALE,
                                        0
                                ),
                        Interaction.class
                );

        tag(
                bodyHitbox
        );

        bodyHitbox.setInteractionWidth(
                28.0f
                        *
                        MODEL_SCALE
        );

        bodyHitbox.setInteractionHeight(
                42.0f
                        *
                        MODEL_SCALE
        );

        bodyHitbox.setResponsive(
                true
        );

        bodyHitbox.setSilent(
                true
        );

        /*
         * Right and left leg hitboxes.
         *
         * These are intentionally separate from the torso hitbox so
         * axes can strike the visible legs and Bedrock feet directly.
         */
        rightLegHitbox =
                world.spawn(
                        legHitboxLocation(
                                true
                        ),
                        Interaction.class
                );

        tag(
                rightLegHitbox
        );

        rightLegHitbox.setInteractionWidth(
                10.0f
                        *
                        MODEL_SCALE
        );

        rightLegHitbox.setInteractionHeight(
                25.0f
                        *
                        MODEL_SCALE
        );

        rightLegHitbox.setResponsive(
                true
        );

        rightLegHitbox.setSilent(
                true
        );

        leftLegHitbox =
                world.spawn(
                        legHitboxLocation(
                                false
                        ),
                        Interaction.class
                );

        tag(
                leftLegHitbox
        );

        leftLegHitbox.setInteractionWidth(
                10.0f
                        *
                        MODEL_SCALE
        );

        leftLegHitbox.setInteractionHeight(
                25.0f
                        *
                        MODEL_SCALE
        );

        leftLegHitbox.setResponsive(
                true
        );

        leftLegHitbox.setSilent(
                true
        );

        headHitbox =
                world.spawn(
                        headWorldLocation(),
                        Interaction.class
                );

        tag(
                headHitbox
        );

        headHitbox.setInteractionWidth(
                11.0f
                        *
                        MODEL_SCALE
        );

        headHitbox.setInteractionHeight(
                11.0f
                        *
                        MODEL_SCALE
        );

        headHitbox.setResponsive(
                true
        );

        headHitbox.setSilent(
                true
        );

        updateVisuals();
    }

    private boolean isRightLegPart(
            int index
    ) {

        return index == 0
                ||
                index == 2
                ||
                index == 4;
    }

    private boolean isLeftLegPart(
            int index
    ) {

        return index == 1
                ||
                index == 3
                ||
                index == 5;
    }

    private boolean isRightArmPart(
            int index
    ) {

        return index == 10
                ||
                index == 11
                ||
                index == 14;
    }

    private boolean isLeftArmPart(
            int index
    ) {

        return index == 12
                ||
                index == 13
                ||
                index == 15;
    }

    /**
     * Giant walking animation.
     *
     * The model's first six pieces are the two three-piece leg
     * chains. They remain attached to the moving root, but the
     * two sides alternate forward/backward and lift slightly so
     * the Divider visibly strides instead of sliding.
     */
    private void applyWalkingLegOffset(
            int index,
            Vector3f offset
    ) {

        if (!walkingVisual
                ||
                state
                        !=
                        State.WALKING) {

            return;
        }

        boolean right =
                isRightLegPart(
                        index
                );

        boolean left =
                isLeftLegPart(
                        index
                );

        if (!right
                &&
                !left) {

            return;
        }

        /*
         * Parts 0,2,4 are one complete leg chain.
         * Parts 1,3,5 are the other complete leg chain.
         *
         * IMPORTANT:
         * Every part in a given chain receives the SAME translation.
         * The previous version weighted the Bedrock foot differently
         * from the Crying-Obsidian leg pieces, which physically pulled
         * the foot away from its leg.
         */
        double phase =
                walkCycle
                        +
                        (
                                right
                                        ?
                                        0.0
                                        :
                                        Math.PI
                        );

        float forward =
                (float) (
                        Math.sin(
                                phase
                        )
                                *
                                2.15
                                *
                                MODEL_SCALE
                );

        float lift =
                (float) (
                        Math.max(
                                0.0,
                                Math.sin(
                                        phase
                                )
                        )
                                *
                                1.10
                                *
                                MODEL_SCALE
                );

        offset.z +=
                forward;

        offset.y +=
                lift;
    }

    /**
     * During the first part of the smash windup both complete
     * arms rise together like a Hulk overhead smash. During the
     * second part they accelerate down toward the chosen player.
     */
    private Location animateArmLocation(
            int index,
            Location home
    ) {

        if (slamTarget == null
                ||
                (
                        state
                                !=
                                State.SLAM_WINDUP
                                &&
                                state
                                        !=
                                        State.SLAM_RECOVER
                )) {

            return home;
        }

        boolean right =
                isRightArmPart(
                        index
                );

        boolean left =
                isLeftArmPart(
                        index
                );

        if (!right
                &&
                !left) {

            return home;
        }

        if (state
                ==
                State.SLAM_RECOVER) {

            double recover =
                    smoothStep(
                            Math.min(
                                    1.0,
                                    stateTicks
                                            /
                                            (double)
                                                    SLAM_RECOVER_TICKS
                            )
                    );

            Location low =
                    armImpactLocation(
                            index
                    );

            return interpolate(
                    low,
                    home,
                    recover
            );
        }

        double raw =
                Math.min(
                        1.0,
                        stateTicks
                                /
                                (double)
                                        SLAM_WINDUP_TICKS
                );

        /*
         * 0 -> 0.58 = both arms rise.
         * 0.58 -> 1 = both arms slam down.
         */
        if (raw
                <=
                0.58) {

            double rise =
                    smoothStep(
                            raw
                                    /
                                    0.58
                    );

            Location raised =
                    home.clone()
                            .add(
                                    0,
                                    11.5
                                            *
                                            MODEL_SCALE,
                                    0
                            );

            /*
             * Bring the arms slightly inward above the head.
             */
            raised.add(
                    right
                            ?
                            -2.0
                                    *
                                    MODEL_SCALE
                            :
                            2.0
                                    *
                                    MODEL_SCALE,
                    0,
                    0
            );

            return interpolate(
                    home,
                    raised,
                    rise
            );
        }

        Location raised =
                home.clone()
                        .add(
                                right
                                        ?
                                        -2.0
                                                *
                                                MODEL_SCALE
                                        :
                                        2.0
                                                *
                                                MODEL_SCALE,
                                11.5
                                        *
                                        MODEL_SCALE,
                                0
                        );

        double smash =
                smoothStep(
                        (
                                raw
                                        -
                                        0.58
                        )
                                /
                                0.42
                );

        return interpolate(
                raised,
                armImpactLocation(
                        index
                ),
                smash
        );
    }

    private Location armImpactLocation(
            int index
    ) {

        boolean right =
                isRightArmPart(
                        index
                );

        double side;

        if (index == 14
                ||
                index == 15) {

            side =
                    right
                            ?
                            1.8
                            :
                            -1.8;

        } else {

            /*
             * Upper arm pieces stop slightly above/behind the
             * fists so the entire arm appears connected.
             */
            side =
                    right
                            ?
                            3.0
                            :
                            -3.0;
        }

        double y;

        if (index == 14
                ||
                index == 15) {

            y =
                    1.0;

        } else if (index == 11
                ||
                index == 13) {

            y =
                    5.5;

        } else {

            y =
                    10.0;
        }

        return slamTarget.clone()
                .add(
                        side
                                *
                                MODEL_SCALE,
                        y
                                *
                                MODEL_SCALE,
                        0
                );
    }

    /**
     * Makes the detachable head track the selected smash victim
     * during the windup. This rotates only the head display;
     * the whole Divider does not snap around.
     */
    private Quaternionf applyHeadTracking(
            PartDefinition definition,
            Quaternionf baseRotation
    ) {

        if (!definition.head()
                ||
                state
                        !=
                        State.SLAM_WINDUP
                ||
                slamTarget == null) {

            return baseRotation;
        }

        Location head =
                headWorldLocation();

        if (head == null) {

            return baseRotation;
        }

        double dx =
                slamTarget.getX()
                        -
                        head.getX();

        double dy =
                (
                        slamTarget.getY()
                                +
                                1.4
                )
                        -
                        head.getY();

        double dz =
                slamTarget.getZ()
                        -
                        head.getZ();

        double horizontal =
                Math.sqrt(
                        dx * dx
                                +
                                dz * dz
                );

        if (horizontal
                <
                0.001) {

            return baseRotation;
        }

        double worldYaw =
                Math.atan2(
                        -dx,
                        dz
                );

        double relativeYaw =
                worldYaw
                        -
                        Math.toRadians(
                                modelYaw
                        );

        /*
         * Clamp the head so it turns dramatically toward the
         * player without spinning completely backward.
         */
        relativeYaw =
                Math.max(
                        Math.toRadians(
                                -75.0
                        ),
                        Math.min(
                                Math.toRadians(
                                        75.0
                                ),
                                relativeYaw
                        )
                );

        double pitch =
                -Math.atan2(
                        dy,
                        horizontal
                );

        pitch =
                Math.max(
                        Math.toRadians(
                                -35.0
                        ),
                        Math.min(
                                Math.toRadians(
                                        35.0
                                ),
                                pitch
                        )
                );

        return new Quaternionf(
                baseRotation
        )
                .rotateY(
                        (float) relativeYaw
                )
                .rotateX(
                        (float) pitch
                );
    }

    private void updateVisuals() {

        if (state
                ==
                State.DEAD
                ||
                parts.isEmpty()) {

            return;
        }

        if (isPhaseTwo()) {

            updatePhaseTwoVisual();

            return;
        }

        double yawRadians =
                Math.toRadians(
                        modelYaw
                );

        Quaternionf modelRotation =
                new Quaternionf()
                        .rotateY(
                                (float) yawRadians
                        );

        for (int partIndex = 0;
             partIndex < parts.size();
             partIndex++) {

            Part part =
                    parts.get(
                            partIndex
                    );

            PartDefinition definition =
                    part.definition;

            BlockDisplay display =
                    part.display;

            if (!display.isValid()) {
                continue;
            }

            Vector3f offset =
                    new Vector3f(
                            definition.tx()
                                    *
                                    MODEL_SCALE,
                            definition.ty()
                                    *
                                    MODEL_SCALE,
                            definition.tz()
                                    *
                                    MODEL_SCALE
                    );

            applyWalkingLegOffset(
                    partIndex,
                    offset
            );

            modelRotation.transform(
                    offset
            );

            Location location =
                    root.clone()
                            .add(
                                    offset.x,
                                    offset.y,
                                    offset.z
                            );

            /*
             * Hulk-style smash animation: both complete arms
             * rise first, then slam down toward the selected
             * player's live position.
             */
            location =
                    animateArmLocation(
                            partIndex,
                            location
                    );

            display.teleport(
                    location
            );

            Quaternionf local =
                    new Quaternionf(
                            definition.qx(),
                            definition.qy(),
                            definition.qz(),
                            definition.qw()
                    );

            Quaternionf finalRotation =
                    new Quaternionf(
                            modelRotation
                    )
                            .mul(
                                    local
                            );

            finalRotation =
                    applyHeadTracking(
                            definition,
                            finalRotation
                    );

            display.setTransformation(
                    new Transformation(
                            new Vector3f(),
                            finalRotation,
                            new Vector3f(
                                    definition.sx()
                                            *
                                            MODEL_SCALE,
                                    definition.sy()
                                            *
                                            MODEL_SCALE,
                                    definition.sz()
                                            *
                                            MODEL_SCALE
                            ),
                            new Quaternionf()
                    )
            );
        }

        if (bodyHitbox != null
                &&
                bodyHitbox.isValid()) {

            bodyHitbox.teleport(
                    root.clone()
                            .add(
                                    0,
                                    23
                                            *
                                            MODEL_SCALE,
                                    0
                            )
            );
        }

        if (rightLegHitbox != null
                &&
                rightLegHitbox.isValid()) {

            Location rightLeg =
                    legHitboxLocation(
                            true
                    );

            if (rightLeg != null) {

                rightLegHitbox.teleport(
                        rightLeg
                );
            }
        }

        if (leftLegHitbox != null
                &&
                leftLegHitbox.isValid()) {

            Location leftLeg =
                    legHitboxLocation(
                            false
                    );

            if (leftLeg != null) {

                leftLegHitbox.teleport(
                        leftLeg
                );
            }
        }

        if (headHitbox != null
                &&
                headHitbox.isValid()) {

            headHitbox.teleport(
                    headWorldLocation()
            );
        }
    }

    private void updatePhaseTwoVisual() {

        if (phaseTwoHeadLocation == null) {
            return;
        }

        for (Part part :
                parts) {

            if (!part.definition.head()
                    ||
                    !part.display.isValid()) {

                continue;
            }

            part.display.teleport(
                    phaseTwoHeadLocation
            );

            Quaternionf spin =
                    new Quaternionf(
                            part.definition.qx(),
                            part.definition.qy(),
                            part.definition.qz(),
                            part.definition.qw()
                    )
                            .rotateY(
                                    (float) (
                                            phaseTwoAngle
                                                    *
                                                    1.8
                                    )
                            );

            part.display.setTransformation(
                    new Transformation(
                            new Vector3f(),
                            spin,
                            new Vector3f(
                                    part.definition.sx()
                                            *
                                            MODEL_SCALE,
                                    part.definition.sy()
                                            *
                                            MODEL_SCALE,
                                    part.definition.sz()
                                            *
                                            MODEL_SCALE
                            ),
                            new Quaternionf()
                    )
            );
        }

        if (headHitbox != null
                &&
                headHitbox.isValid()) {

            headHitbox.teleport(
                    phaseTwoHeadLocation
            );
        }
    }

    private Location headWorldLocation() {

        if (isPhaseTwo()
                &&
                phaseTwoHeadLocation != null) {

            return phaseTwoHeadLocation.clone();
        }

        if (root == null) {
            return arenaCenter == null
                    ?
                    null
                    :
                    arenaCenter.clone();
        }

        PartDefinition headDefinition =
                MODEL.stream()
                        .filter(
                                PartDefinition::head
                        )
                        .findFirst()
                        .orElseThrow();

        Quaternionf rotation =
                new Quaternionf()
                        .rotateY(
                                (float) Math.toRadians(
                                        modelYaw
                                )
                        );

        Vector3f offset =
                new Vector3f(
                        headDefinition.tx()
                                *
                                MODEL_SCALE,
                        headDefinition.ty()
                                *
                                MODEL_SCALE,
                        headDefinition.tz()
                                *
                                MODEL_SCALE
                );

        rotation.transform(
                offset
        );

        return root.clone()
                .add(
                        offset.x,
                        offset.y,
                        offset.z
                );
    }

    private void setGlow(
            boolean glowing,
            Color color
    ) {

        for (Part part :
                parts) {

            if (!part.display.isValid()) {
                continue;
            }

            part.display.setGlowing(
                    glowing
            );

            part.display.setGlowColorOverride(
                    glowing
                            ?
                            color
                            :
                            null
            );
        }
    }

    /*
     * ========================================
     * BOSS BAR
     * ========================================
     */

    private void createBossBar() {

        bossBar =
                Bukkit.createBossBar(
                        "THE DIVIDER",
                        BarColor.PURPLE,
                        BarStyle.SEGMENTED_10
                );

        bossBar.setVisible(
                true
        );
    }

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

        String phase =
                isPhaseTwo()
                        ?
                        "PHASE 2 — FLYING HEAD"
                        :
                        (
                                state
                                        ==
                                        State.DISABLED
                                        ?
                                        "DISABLED — MACE THE HEAD"
                                        :
                                        "PHASE 1"
                        );

        bossBar.setTitle(
                "THE DIVIDER — "
                        +
                        phase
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

        World world =
                currentDamageLocation() == null
                        ?
                        null
                        :
                        currentDamageLocation()
                                .getWorld();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (world != null
                    &&
                    player.getWorld()
                            ==
                            world) {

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

    /*
     * ========================================
     * HELPERS
     * ========================================
     */

    private boolean isSniperDisruptor(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.CROSSBOW) {

            return false;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null
                ||
                !meta.hasDisplayName()) {

            return false;
        }

        String plain =
                org.bukkit.ChatColor.stripColor(
                        meta.getDisplayName()
                );

        return plain != null
                &&
                plain.toLowerCase()
                        .contains(
                                "sniper disruptor"
                        );
    }

    private boolean isAxe(
            Material material
    ) {

        return material
                ==
                Material.WOODEN_AXE
                ||
                material
                        ==
                        Material.STONE_AXE
                ||
                material
                        ==
                        Material.IRON_AXE
                ||
                material
                        ==
                        Material.GOLDEN_AXE
                ||
                material
                        ==
                        Material.DIAMOND_AXE
                ||
                material
                        ==
                        Material.NETHERITE_AXE;
    }

    private boolean isPhaseOne() {

        return state
                ==
                State.WALKING
                ||
                state
                        ==
                        State.SLAM_WINDUP
                ||
                state
                        ==
                        State.SLAM_RECOVER
                ||
                state
                        ==
                        State.DISABLED;
    }

    private boolean isPhaseTwo() {

        return state
                ==
                State.PHASE_TWO_FLYING
                ||
                state
                        ==
                        State.PHASE_TWO_MAGNET_PULL
                ||
                state
                        ==
                        State.PHASE_TWO_HELD;
    }

    private Location currentDamageLocation() {

        return isPhaseTwo()
                ?
                phaseTwoHeadLocation
                :
                root;
    }

    private Player closestParticipant(
            Location location,
            double range
    ) {

        if (location == null) {
            return null;
        }

        Player closest =
                null;

        double best =
                range
                        *
                        range;

        for (Player player :
                onlineParticipants()) {

            if (player.getWorld()
                    !=
                    location.getWorld()) {

                continue;
            }

            double distance =
                    player.getLocation()
                            .distanceSquared(
                                    location
                            );

            if (distance
                    <
                    best) {

                best =
                        distance;

                closest =
                        player;
            }
        }

        return closest;
    }

    private Player randomParticipant() {

        List<Player> players =
                onlineParticipants();

        if (players.isEmpty()) {
            return null;
        }

        return players.get(
                ThreadLocalRandom.current()
                        .nextInt(
                                players.size()
                        )
        );
    }

    private List<Player> onlineParticipants() {

        List<Player> result =
                new ArrayList<>();

        for (UUID id :
                participants) {

            Player player =
                    Bukkit.getPlayer(
                            id
                    );

            if (player != null
                    &&
                    player.isOnline()
                    &&
                    !player.isDead()) {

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

    private void tag(
            Entity entity
    ) {

        entity.addScoreboardTag(
                TAG
        );

        entity.setPersistent(
                false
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

    private void removeEntities() {

        for (Part part :
                new ArrayList<>(
                        parts
                )) {

            if (part.display.isValid()) {

                part.display.remove();
            }
        }

        parts.clear();

        if (bodyHitbox != null
                &&
                bodyHitbox.isValid()) {

            bodyHitbox.remove();
        }

        bodyHitbox =
                null;

        if (rightLegHitbox != null
                &&
                rightLegHitbox.isValid()) {

            rightLegHitbox.remove();
        }

        rightLegHitbox =
                null;

        if (leftLegHitbox != null
                &&
                leftLegHitbox.isValid()) {

            leftLegHitbox.remove();
        }

        leftLegHitbox =
                null;

        if (headHitbox != null
                &&
                headHitbox.isValid()) {

            headHitbox.remove();
        }

        headHitbox =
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

        shutdown();
    }

    public void shutdown() {

        removeEntities();

        state =
                State.DEAD;

        stateTicks =
                0;

        participants.clear();

        arenaCenter =
                null;

        root =
                null;

        phaseTwoHeadLocation =
                null;

        magnetTechnician =
                null;
    }
}
