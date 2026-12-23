package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class DrifterManager implements Listener {

    public enum DrifterKind {
        STAGE_THREE,
        STAGE_FOUR,
        DEBUG_STAGE_THREE,
        DEBUG_STAGE_FOUR
    }

    public enum DrifterState {
        IDLE,
        HUNTING,
        SLAM_ASCEND,
        SLAM_DIVE,
        STUNNED,
        MAGNET_PULL,
        PINNED,
        STAGE4_FLYING,
        STAGE4_MAGNET_TUG,
        STAGE4_BEAM,
        STAGE4_COOLDOWN,
        DYING,
        DEAD
    }

    private enum HuntMode {
        STALK,
        RETREAT,
        RAM
    }

    private static final float[] SEGMENT_SCALES = {
            10.0f, 8.0f, 7.0f, 5.0f, 4.0f, 3.0f, 1.0f
    };

    private static final double[] SEGMENT_SPACING = {
            9.0, 7.25, 6.0, 4.875, 3.875, 3.1875
    };

    private static final double SEGMENT_MAX_HEALTH = 139.0;
    private static final double TOTAL_MAX_HEALTH =
            SEGMENT_MAX_HEALTH * SEGMENT_SCALES.length;

    private static final double STAGE4_MAX_HEALTH = 1100.0;

    private static final int SLAM_INTERVAL_TICKS = 20 * 30;
    private static final int SLAM_ASCEND_TICKS = 30;
    private static final int STUN_DURATION_TICKS = 20 * 12;
    private static final int PIN_DURATION_TICKS = 20 * 25;

    private static final double STALK_MIN_DISTANCE = 13.0;
    private static final double STALK_MAX_DISTANCE = 24.0;
    private static final double TOO_CLOSE_DISTANCE = 9.0;
    private static final double RETREAT_HORIZONTAL_DISTANCE = 24.0;
    private static final double RETREAT_VERTICAL_DISTANCE = 18.0;

    private static final double STALK_SPEED = 1.05;
    private static final double RETREAT_SPEED = 1.40;
    private static final double RAM_SPEED = 1.95;
    private static final double SLAM_SPEED = 2.25;

    private static final int RAM_DURATION_TICKS = 20 * 2;
    private static final int RETREAT_MIN_TICKS = 20 * 3;
    private static final int RETREAT_MAX_TICKS = 20 * 5;
    private static final int STALK_MIN_TICKS = 20 * 3;
    private static final int STALK_MAX_TICKS = 20 * 6;
    private static final double RAM_CHANCE = 0.34;

    private static final double BOW_DAMAGE = 9.0;
    private static final double CROSSBOW_DAMAGE = 12.0;
    private static final double RAM_PLAYER_DAMAGE = 7.0;
    private static final double SLAM_PLAYER_DAMAGE = 10.0;

    private static final double MAGNET_SPEED = 1.55;
    private static final double MAGNET_RANGE = 20.0;
    private static final double MAGNET_LOCK_DISTANCE = 1.75;

    private static final int STAGE4_BEAM_INTERVAL_TICKS = 20 * 8;
    private static final int STAGE4_BEAM_DURATION_TICKS = 20 * 3;
    private static final int STAGE4_COOLDOWN_TICKS = 20 * 7;
    private static final double STAGE4_ORBIT_SPEED = 0.035;
    private static final double STAGE4_RANGED_DAMAGE = 13.0;
    private static final double STAGE4_CROSSBOW_DAMAGE = 17.0;
    private static final double STAGE4_MACE_DAMAGE = 28.0;

    /*
     * Stage-4 Magnet: one 50/50 attempt per flying phase.
     */
    private static final double STAGE4_MAGNET_SUCCESS_CHANCE = 0.50;
    private static final int STAGE4_MAGNET_TUG_TICKS = 20 * 6;
    private static final double STAGE4_MAGNET_MAX_RANGE = 24.0;
    private static final double STAGE4_MAGNET_PULL_SPEED = 0.85;
    private static final double STAGE4_ESCAPE_SPEED = 0.62;
    private static final double STAGE4_TECHNICIAN_DRAG = 0.085;

    private static final double STAGE4_AXE_WOOD_DAMAGE = 7.0;
    private static final double STAGE4_AXE_GOLD_DAMAGE = 8.0;
    private static final double STAGE4_AXE_STONE_DAMAGE = 10.0;
    private static final double STAGE4_AXE_IRON_DAMAGE = 12.0;
    private static final double STAGE4_AXE_DIAMOND_DAMAGE = 15.0;
    private static final double STAGE4_AXE_NETHERITE_DAMAGE = 18.0;

    private static final double MAX_HEIGHT = 40.0;
    private static final double ORBIT_RADIUS = 24.0;
    private static final double BASE_HEIGHT = 14.0;
    private static final double IDLE_WAVE_HEIGHT = 4.0;
    private static final double ORBIT_SPEED =
            (Math.PI * 2.0) / (18.0 * 20.0);

    private static final double PATH_SAMPLE_DISTANCE = 0.50;
    private static final double MAX_PATH_DISTANCE = 90.0;

    private static final String DRIFTER_TAG = "shifter_drifter";
    private static final String DEBUG_TAG = "shifter_drifter_debug";
    private static final String TETHERED_TAG = "shifter_drifter_stage3";
    private static final String STAGE4_TAG = "shifter_drifter_stage4";
    private static final String HITBOX_TAG = "shifter_drifter_hitbox";

    private static final Color MAGNET_GLOW_COLOR = Color.ORANGE;
    private static final Particle.DustOptions RED_BEAM_DUST =
            new Particle.DustOptions(Color.RED, 1.35f);

    private final Shifter plugin;
    private final ShifterStoryManager storyManager;
    private final NamespacedKey magnetKey;
    private final NamespacedKey bowProjectileKey;

    private final Map<UUID, SegmentTarget> hitboxRegistry = new HashMap<>();

    private DrifterInstance tetheredStageThree;
    private DrifterInstance stageFour;
    private final List<DrifterInstance> debugDrifters = new ArrayList<>();

    private record SegmentTarget(
            DrifterInstance drifter,
            int segmentIndex
    ) {
    }

    private record HeadDecorationDefinition(
            double x,
            double y,
            double z,
            float yaw
    ) {
    }

    private static final List<HeadDecorationDefinition> HEAD_DECORATIONS =
            List.of(
                    new HeadDecorationDefinition(0.0, 3.4375, 0.0, 0.0f),
                    new HeadDecorationDefinition(1.6875, -0.0625, 0.0, 0.0f),
                    new HeadDecorationDefinition(-0.0625, -0.0625, 1.5, 90.0f)
            );

    private static class DrifterInstance {
        private final UUID id = UUID.randomUUID();
        private final Location anchor;
        private final DrifterKind kind;
        private final List<BlockDisplay> displays = new ArrayList<>();
        private final List<Interaction> hitboxes = new ArrayList<>();
        private final List<BlockDisplay> headDecorations = new ArrayList<>();
        private final List<Location> segmentPositions = new ArrayList<>();
        private final List<Location> flightPath = new ArrayList<>();
        private final double[] segmentHealth = new double[SEGMENT_SCALES.length];
        private final boolean[] destroyed = new boolean[SEGMENT_SCALES.length];

        private BossBar bossBar;
        private DrifterState state = DrifterState.IDLE;
        private HuntMode huntMode = HuntMode.STALK;
        private double phase;
        private double stageFourHealth = STAGE4_MAX_HEALTH;
        private int ticks;
        private int huntModeUntilTick;
        private int nextSlamTick;
        private int stateUntilTick;
        private int nextBeamTick;
        private UUID targetPlayer;
        private UUID technicianPlayer;
        private Location waypoint;
        private int waypointUntilTick;
        private Location slamTarget;
        private Location beamTarget;
        private int nextMagnetSegment = SEGMENT_SCALES.length - 1;
        private int exposedSegment = -1;
        private boolean stageFourMagnetAttemptedThisFlight = false;
        private Vector stageFourEscapeDirection;
        private int dyingStartTick;
        private int removalTicks;

        private DrifterInstance(Location anchor, DrifterKind kind) {
            this.anchor = anchor.clone();
            this.kind = kind;
            this.phase = Math.random() * Math.PI * 2.0;
            for (int i = 0; i < segmentHealth.length; i++) {
                segmentHealth[i] = SEGMENT_MAX_HEALTH;
            }
        }

        private boolean isDebug() {
            return kind == DrifterKind.DEBUG_STAGE_THREE
                    || kind == DrifterKind.DEBUG_STAGE_FOUR;
        }

        private boolean isStageFour() {
            return kind == DrifterKind.STAGE_FOUR
                    || kind == DrifterKind.DEBUG_STAGE_FOUR;
        }
    }

    public DrifterManager(Shifter plugin) {
        this.plugin = plugin;
        this.storyManager = plugin.getStoryManager();
        this.magnetKey = new NamespacedKey(plugin, "technician_magnet");
        this.bowProjectileKey = new NamespacedKey(plugin, "drifter_bow_projectile");
    }

    public ItemStack createMagnet() {
        ItemStack item = new ItemStack(Material.HEAVY_CORE);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName("§b§lThe Magnet");
        meta.setLore(List.of(
                "§7Locks onto a stunned Drifter.",
                "§7The field advances from tail to head.",
                "§bTechnician Only"
        ));
        meta.getPersistentDataContainer().set(
                magnetKey,
                PersistentDataType.BYTE,
                (byte) 1
        );
        item.setItemMeta(meta);
        return item;
    }

    public void giveMagnet(Player player) {
        if (player == null) return;

        ItemStack magnet =
                createMagnet();

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            magnet,
                            player,
                            "technician_magnet"
                    );
        }

        var leftovers = player.getInventory().addItem(magnet);
        for (ItemStack item : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        }
    }

    public boolean isMagnet(ItemStack item) {
        if (item == null || item.getType() != Material.HEAVY_CORE) return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;
        Byte value = meta.getPersistentDataContainer().get(
                magnetKey,
                PersistentDataType.BYTE
        );
        return value != null && value == (byte) 1;
    }

    public void setStageThreeAnchor(Location location) {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (location == null || location.getWorld() == null) return;
        removeTetheredStageThree();
        tetheredStageThree = spawnDrifter(location, DrifterKind.STAGE_THREE);
    }

    public void loadStageThreeFromCompassTarget() {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        removeTetheredStageThree();
        Location location = loadCompassTarget(3);
        if (location == null) return;
        tetheredStageThree = spawnDrifter(location, DrifterKind.STAGE_THREE);
    }

    public void beginStageThreeFight() {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (tetheredStageThree == null) {
            Location location = loadCompassTarget(3);
            if (location == null) return;
            tetheredStageThree = spawnDrifter(location, DrifterKind.STAGE_THREE);
        }
        startStageThreeFight(tetheredStageThree);
    }

    public UUID spawnDebugDrifter(Location location) {
        if (location == null || location.getWorld() == null) return null;
        DrifterInstance instance = spawnDrifter(location, DrifterKind.DEBUG_STAGE_THREE);
        debugDrifters.add(instance);
        return instance.id;
    }

    public UUID spawnDebugStageFourDrifter(Location location) {
        if (location == null || location.getWorld() == null) return null;
        DrifterInstance instance = spawnDrifter(location, DrifterKind.DEBUG_STAGE_FOUR);
        debugDrifters.add(instance);
        startStageFourFight(instance);
        return instance.id;
    }

    public void spawnStageFourDrifter(Location location) {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (location == null || location.getWorld() == null) return;
        if (stageFour != null) removeInstance(stageFour);
        stageFour = spawnDrifter(location, DrifterKind.STAGE_FOUR);
        startStageFourFight(stageFour);
    }

    public boolean startNearestDebugFight(Location location) {
        DrifterInstance instance = findNearestDebug(location);
        if (instance == null) return false;
        if (instance.isStageFour()) startStageFourFight(instance);
        else startStageThreeFight(instance);
        return true;
    }

    public boolean debugStunNearest(Location location) {
        DrifterInstance instance = findNearestDrifter(location);
        if (instance == null || instance.isStageFour()) return false;
        stun(instance);
        return true;
    }

    public boolean debugPinNearest(Player player) {
        DrifterInstance instance = findNearestDrifter(player.getLocation());
        if (instance == null || instance.isStageFour()) return false;
        instance.technicianPlayer = player.getUniqueId();
        beginMagnetPull(instance, player);
        return true;
    }

    public boolean debugKillNearest(Location location) {
        DrifterInstance instance = findNearestDrifter(location);
        if (instance == null) return false;

        if (instance.isStageFour()) {
            instance.stageFourHealth = 0.0;
        } else {
            for (int i = 0; i < SEGMENT_SCALES.length; i++) {
                instance.segmentHealth[i] = 0.0;
                instance.destroyed[i] = true;
            }
        }

        beginDeath(instance);
        return true;
    }

    private DrifterInstance spawnDrifter(Location anchor, DrifterKind kind) {
        DrifterInstance instance = new DrifterInstance(anchor, kind);
        World world = anchor.getWorld();
        Location head = calculateIdleHeadPosition(anchor, instance.phase);
        Vector backwards = new Vector(-1, 0, 0);
        Location previous = head.clone();

        for (int i = 0; i < SEGMENT_SCALES.length; i++) {
            Location position;
            if (i == 0) {
                position = head.clone();
            } else {
                position = previous.clone().add(
                        backwards.clone().multiply(SEGMENT_SPACING[i - 1])
                );
            }
            instance.segmentPositions.add(position.clone());
            previous = position.clone();

            BlockDisplay display = world.spawn(position, BlockDisplay.class);
            configureTags(display, instance);
            display.setGravity(false);
            display.setInvulnerable(true);
            display.setTeleportDuration(1);
            display.setInterpolationDuration(2);
            display.setBlock(Material.NETHERITE_BLOCK.createBlockData());
            setCenteredScale(display, SEGMENT_SCALES[i]);
            instance.displays.add(display);

            Interaction hitbox = world.spawn(getHitboxLocation(position, i), Interaction.class);
            configureTags(hitbox, instance);
            hitbox.addScoreboardTag(HITBOX_TAG);
            float hitboxSize = Math.max(2.5f, SEGMENT_SCALES[i] + 1.5f);
            hitbox.setInteractionWidth(hitboxSize);
            hitbox.setInteractionHeight(hitboxSize);
            hitbox.setResponsive(true);
            hitbox.setSilent(true);
            instance.hitboxes.add(hitbox);
            hitboxRegistry.put(hitbox.getUniqueId(), new SegmentTarget(instance, i));
        }

        for (HeadDecorationDefinition ignored : HEAD_DECORATIONS) {
            BlockDisplay heart = world.spawn(head, BlockDisplay.class);
            configureTags(heart, instance);
            heart.setGravity(false);
            heart.setInvulnerable(true);
            heart.setTeleportDuration(1);
            heart.setInterpolationDuration(2);
            heart.setBlock(createAwakeCreakingHeart());
            setCenteredScale(heart, 8.0f);
            instance.headDecorations.add(heart);
        }

        seedInitialFlightPath(instance);
        positionBodyAlongFlightPath(instance);
        positionModel(instance);
        return instance;
    }

    private void seedInitialFlightPath(DrifterInstance instance) {
        instance.flightPath.clear();

        Location head = instance.segmentPositions.get(0).clone();
        Vector backward = instance.segmentPositions.get(1).toVector()
                .subtract(head.toVector());

        if (backward.lengthSquared() < 0.001) {
            backward = new Vector(-1, 0, 0);
        } else {
            backward.normalize();
        }

        for (double distance = 0.0;
             distance <= MAX_PATH_DISTANCE;
             distance += PATH_SAMPLE_DISTANCE) {

            instance.flightPath.add(
                    head.clone().add(
                            backward.clone().multiply(distance)
                    )
            );
        }
    }

    private void configureTags(Entity entity, DrifterInstance instance) {
        entity.addScoreboardTag(DRIFTER_TAG);

        /*
         * Drifter displays/hitboxes are runtime boss entities.
         * Never serialize them into the world save.
         */
        entity.setPersistent(false);

        if (instance.isDebug()) {
            entity.addScoreboardTag(DEBUG_TAG);
        }

        if (instance.kind == DrifterKind.STAGE_THREE) {
            entity.addScoreboardTag(TETHERED_TAG);
        }

        if (instance.kind == DrifterKind.STAGE_FOUR) {
            entity.addScoreboardTag(STAGE4_TAG);
        }
    }

    private void startStageThreeFight(DrifterInstance instance) {
        if (instance == null) return;

        instance.state = DrifterState.HUNTING;
        instance.huntMode = HuntMode.RETREAT;
        instance.huntModeUntilTick = instance.ticks
                + randomBetween(RETREAT_MIN_TICKS, RETREAT_MAX_TICKS);
        instance.nextSlamTick = instance.ticks + SLAM_INTERVAL_TICKS;
        instance.waypoint = null;
        instance.targetPlayer = null;
        instance.slamTarget = null;

        createBossBar(instance);

        Player target = findClosestTarget(instance, getHeadPosition(instance));
        if (target != null) {
            chooseRetreatWaypoint(instance, target);
        }

        for (Player player : getCombatTargets(instance)) {
            player.sendTitle(
                    ChatColor.DARK_PURPLE.toString()
                            + ChatColor.BOLD
                            + "THE DRIFTER",
                    ChatColor.GRAY + "It is hunting.",
                    10, 50, 20
            );
            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_PHANTOM_SWOOP,
                    2.5f,
                    0.7f
            );
        }
    }

    private void startStageFourFight(DrifterInstance instance) {
        instance.state = DrifterState.STAGE4_FLYING;
        instance.stageFourMagnetAttemptedThisFlight = false;
        instance.stageFourHealth = STAGE4_MAX_HEALTH;
        instance.nextBeamTick = instance.ticks + 20 * 4;
        createBossBar(instance);

        for (Player player : getCombatTargets(instance)) {
            player.sendTitle("§4§lTHE DRIFTER", "§cThe second form awakens.", 10, 50, 20);
            player.playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 2.2f, 0.7f);
        }
    }

    public void tick() {
        if (tetheredStageThree != null && !tickInstance(tetheredStageThree)) {
            tetheredStageThree = null;
        }
        if (stageFour != null && !tickInstance(stageFour)) {
            stageFour = null;
        }
        Iterator<DrifterInstance> iterator = debugDrifters.iterator();
        while (iterator.hasNext()) {
            if (!tickInstance(iterator.next())) iterator.remove();
        }
    }

    private boolean tickInstance(DrifterInstance instance) {
        if (instance.state == DrifterState.DEAD) {
            // Stay reachable by shutdown and arc cleanup during the final five ticks.
            if (--instance.removalTicks > 0) return true;
            removeInstance(instance);
            return false;
        }
        instance.ticks++;
        checkRangedProjectiles(instance);

        switch (instance.state) {
            case IDLE -> tickIdle(instance);
            case HUNTING -> tickHunting(instance);
            case SLAM_ASCEND -> tickSlamAscend(instance);
            case SLAM_DIVE -> tickSlamDive(instance);
            case STUNNED -> tickStunned(instance);
            case MAGNET_PULL -> tickMagnetPull(instance);
            case PINNED -> tickPinned(instance);
            case STAGE4_FLYING -> tickStageFourFlying(instance);
            case STAGE4_MAGNET_TUG -> tickStageFourMagnetTug(instance);
            case STAGE4_BEAM -> tickStageFourBeam(instance);
            case STAGE4_COOLDOWN -> tickStageFourCooldown(instance);
            case DYING -> tickDying(instance);
            case DEAD -> { return false; }
        }

        if (instance.state == DrifterState.MAGNET_PULL
                || instance.state == DrifterState.PINNED) {
            positionMagnetizedChain(instance);
        } else if (instance.state != DrifterState.DYING) {
            positionBodyAlongFlightPath(instance);
        }

        positionModel(instance);
        updateBossBar(instance);
        return true;
    }

    private List<Player> getCombatTargets(DrifterInstance instance) {
        List<Player> result = new ArrayList<>();

        if (instance.isDebug()) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getWorld() == instance.anchor.getWorld() && !player.isDead()) {
                    result.add(player);
                }
            }
            return result;
        }

        for (Player player : storyManager.getOnlineParticipants()) {
            if (player.getWorld() == instance.anchor.getWorld() && !player.isDead()) {
                result.add(player);
            }
        }
        return result;
    }

    private Player findClosestTarget(DrifterInstance instance, Location origin) {
        Player closest = null;
        double closestDistance = Double.MAX_VALUE;
        for (Player player : getCombatTargets(instance)) {
            double distance = player.getLocation().distanceSquared(origin);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = player;
            }
        }
        return closest;
    }

    private void tickIdle(DrifterInstance instance) {
        instance.phase += ORBIT_SPEED;
        setHeadPositionAndRecord(
                instance,
                calculateIdleHeadPosition(instance.anchor, instance.phase)
        );
    }

    private void tickHunting(DrifterInstance instance) {
        Player target = findClosestTarget(instance, getHeadPosition(instance));
        if (target == null) {
            tickIdle(instance);
            return;
        }

        instance.targetPlayer = target.getUniqueId();

        double distanceToPlayer = getHeadPosition(instance)
                .distance(target.getLocation());

        // Ordinary flight should not sit directly on a player.
        if (instance.huntMode != HuntMode.RAM
                && distanceToPlayer < TOO_CLOSE_DISTANCE) {
            enterRetreatMode(instance, target);
        }

        if (instance.ticks >= instance.huntModeUntilTick) {
            chooseNextHuntMode(instance, target);
        }

        switch (instance.huntMode) {
            case STALK -> tickStalkMode(instance, target);
            case RETREAT -> tickRetreatMode(instance, target);
            case RAM -> tickRamMode(instance, target);
        }

        if (instance.ticks >= instance.nextSlamTick) {
            beginSlam(instance);
        }
    }

    private void chooseNextHuntMode(DrifterInstance instance, Player target) {
        if (Math.random() < RAM_CHANCE) {
            enterRamMode(instance, target);
            return;
        }

        if (instance.huntMode == HuntMode.RETREAT) {
            enterStalkMode(instance, target);
        } else {
            enterRetreatMode(instance, target);
        }
    }

    private void enterStalkMode(DrifterInstance instance, Player target) {
        instance.huntMode = HuntMode.STALK;
        instance.huntModeUntilTick = instance.ticks
                + randomBetween(STALK_MIN_TICKS, STALK_MAX_TICKS);
        chooseStalkWaypoint(instance, target);
    }

    private void tickStalkMode(DrifterInstance instance, Player target) {
        if (instance.waypoint == null
                || getHeadPosition(instance).distanceSquared(instance.waypoint) < 9.0
                || instance.ticks % 24 == 0) {
            chooseStalkWaypoint(instance, target);
        }

        moveHeadToward(instance, instance.waypoint, STALK_SPEED);
    }

    private void chooseStalkWaypoint(DrifterInstance instance, Player target) {
        double angle = Math.random() * Math.PI * 2.0;
        double distance = STALK_MIN_DISTANCE
                + Math.random() * (STALK_MAX_DISTANCE - STALK_MIN_DISTANCE);
        double yOffset = 6.0 + Math.random() * 9.0;

        Location waypoint = target.getLocation().clone().add(
                Math.cos(angle) * distance,
                yOffset,
                Math.sin(angle) * distance
        );

        clampToFlightCeiling(instance, waypoint);
        instance.waypoint = waypoint;
    }

    private void enterRetreatMode(DrifterInstance instance, Player target) {
        instance.huntMode = HuntMode.RETREAT;
        instance.huntModeUntilTick = instance.ticks
                + randomBetween(RETREAT_MIN_TICKS, RETREAT_MAX_TICKS);
        chooseRetreatWaypoint(instance, target);
    }

    private void tickRetreatMode(DrifterInstance instance, Player target) {
        if (instance.waypoint == null
                || getHeadPosition(instance).distanceSquared(instance.waypoint) < 16.0) {
            chooseRetreatWaypoint(instance, target);
        }

        moveHeadToward(instance, instance.waypoint, RETREAT_SPEED);

        if (instance.ticks % 3 == 0) {
            Location head = getHeadPosition(instance);
            head.getWorld().spawnParticle(
                    Particle.SMOKE,
                    head,
                    4,
                    2.0, 2.0, 2.0,
                    0.01
            );
        }
    }

    private void chooseRetreatWaypoint(DrifterInstance instance, Player target) {
        Location head = getHeadPosition(instance);
        Vector away = head.toVector().subtract(target.getLocation().toVector());
        away.setY(0);

        if (away.lengthSquared() < 0.001) {
            away = new Vector(1, 0, 0);
        }

        away.normalize().multiply(RETREAT_HORIZONTAL_DISTANCE);

        Vector side = new Vector(-away.getZ(), 0, away.getX());
        if (side.lengthSquared() > 0.001) {
            side.normalize().multiply((Math.random() - 0.5) * 14.0);
        }

        Location waypoint = target.getLocation().clone().add(away).add(side);
        waypoint.setY(Math.min(
                instance.anchor.getY() + MAX_HEIGHT,
                target.getLocation().getY()
                        + RETREAT_VERTICAL_DISTANCE
                        + Math.random() * 8.0
        ));

        instance.waypoint = waypoint;
    }

    private void enterRamMode(DrifterInstance instance, Player target) {
        instance.huntMode = HuntMode.RAM;
        instance.huntModeUntilTick = instance.ticks + RAM_DURATION_TICKS;
        instance.targetPlayer = target.getUniqueId();
        instance.waypoint = null;

        target.playSound(
                target.getLocation(),
                Sound.ENTITY_PHANTOM_SWOOP,
                1.8f,
                1.15f
        );
    }

    private void tickRamMode(DrifterInstance instance, Player target) {
        Location ramPoint = target.getLocation().clone().add(0, 1.0, 0);
        moveHeadToward(instance, ramPoint, RAM_SPEED);

        Location head = getHeadPosition(instance);

        if (head.distanceSquared(target.getLocation()) <= 30.25) {
            plugin.getStoryLifeManager().markShifterDamage(target);
            target.damage(RAM_PLAYER_DAMAGE);

            Vector knockback = target.getLocation().toVector().subtract(head.toVector());
            if (knockback.lengthSquared() < 0.001) {
                knockback = new Vector(1, 0, 0);
            }

            knockback.normalize().multiply(1.55);
            knockback.setY(0.65);
            target.setVelocity(knockback);

            // Ram is a burst: hit once, then leave.
            enterRetreatMode(instance, target);
            return;
        }

        if (instance.ticks >= instance.huntModeUntilTick) {
            enterRetreatMode(instance, target);
        }
    }

    private void beginSlam(DrifterInstance instance) {
        Player target = findClosestTarget(instance, getHeadPosition(instance));
        if (target == null) {
            instance.nextSlamTick = instance.ticks + SLAM_INTERVAL_TICKS;
            return;
        }
        instance.targetPlayer = target.getUniqueId();
        instance.state = DrifterState.SLAM_ASCEND;
        instance.stateUntilTick = instance.ticks + SLAM_ASCEND_TICKS;
        target.sendTitle("§4§lTHE DRIFTER TARGETS YOU", "§cGET BEHIND A HARD WALL!", 5, 35, 10);
        target.playSound(target.getLocation(), Sound.ENTITY_PHANTOM_SWOOP, 3.0f, 0.5f);
    }

    private void tickSlamAscend(DrifterInstance instance) {
        Player target = Bukkit.getPlayer(instance.targetPlayer);
        if (target == null || !target.isOnline()) {
            returnToHunt(instance);
            return;
        }

        Location above = target.getLocation().clone();
        above.setY(Math.min(instance.anchor.getY() + MAX_HEIGHT, target.getLocation().getY() + 28.0));
        moveHeadToward(instance, above, 1.65);

        if (instance.ticks < instance.stateUntilTick) return;

        instance.slamTarget = target.getLocation().clone().add(0, 1.0, 0);
        instance.state = DrifterState.SLAM_DIVE;
        target.playSound(target.getLocation(), Sound.ENTITY_WARDEN_SONIC_CHARGE, 2.5f, 1.0f);
    }

    private void tickSlamDive(DrifterInstance instance) {
        if (instance.slamTarget == null) {
            returnToHunt(instance);
            return;
        }

        Location head = getHeadPosition(instance);
        Vector direction = instance.slamTarget.toVector().subtract(head.toVector());

        if (direction.length() < 3.5) {
            Player target = Bukkit.getPlayer(instance.targetPlayer);
            if (target != null && target.isOnline()) {
                plugin.getStoryLifeManager().markShifterDamage(target);
                target.damage(SLAM_PLAYER_DAMAGE);
                Vector launch = target.getLocation().toVector().subtract(head.toVector());
                if (launch.lengthSquared() < 0.001) launch = new Vector(1, 0, 0);
                launch.normalize().multiply(1.6);
                launch.setY(0.75);
                target.setVelocity(launch);
            }
            returnToHunt(instance);
            return;
        }

        Location next = head.clone().add(direction.normalize().multiply(SLAM_SPEED));
        if (inspectTerrainForSlam(head, next)) {
            stun(instance);
            return;
        }
        setHeadPositionAndRecord(instance, next);
    }

    private void setHeadPositionAndRecord(DrifterInstance instance, Location location) {
        if (instance.destroyed[0] && !instance.isStageFour()) return;
        instance.segmentPositions.set(0, location.clone());
        recordHeadPath(instance, location);
    }

    private void recordHeadPath(DrifterInstance instance, Location head) {
        if (instance.flightPath.isEmpty()) {
            instance.flightPath.add(head.clone());
            return;
        }

        Location newest =
                instance.flightPath.get(0);

        if (newest.getWorld() != head.getWorld()) {
            seedInitialFlightPath(instance);
            instance.flightPath.set(0, head.clone());
            return;
        }

        double distance =
                newest.distance(head);

        if (distance < 0.0001) {
            return;
        }

        /*
         * IMPORTANT:
         *
         * Record EVERY real head position.
         *
         * The previous implementation replaced point 0 whenever the
         * head moved less than PATH_SAMPLE_DISTANCE (0.50 blocks).
         * Idle movement is normally slightly below that per tick, so
         * the head moved while the rest of the stored path stayed
         * frozen. That is what made the body rotate stiffly and then
         * collapse into a pile.
         *
         * samplePathAtDistance() already measures physical distance
         * between arbitrary path points, so the samples do not need
         * to be exactly 0.50 blocks apart.
         */
        instance.flightPath.add(
                0,
                head.clone()
        );

        trimFlightPath(instance);
    }

    private void trimFlightPath(DrifterInstance instance) {
        double travelled = 0.0;

        for (int i = 1; i < instance.flightPath.size(); i++) {
            Location newer = instance.flightPath.get(i - 1);
            Location older = instance.flightPath.get(i);
            travelled += newer.distance(older);

            if (travelled <= MAX_PATH_DISTANCE) continue;

            while (instance.flightPath.size() > i + 1) {
                instance.flightPath.remove(instance.flightPath.size() - 1);
            }
            return;
        }
    }

    private void positionBodyAlongFlightPath(DrifterInstance instance) {
        if (instance.flightPath.isEmpty()) {
            seedInitialFlightPath(instance);
        }

        instance.flightPath.set(0, getHeadPosition(instance));

        int previousAlive = 0;
        double distanceBehindHead = 0.0;

        for (int i = 1; i < SEGMENT_SCALES.length; i++) {
            if (instance.destroyed[i] && !instance.isStageFour()) continue;

            distanceBehindHead += calculateAliveSpacing(previousAlive, i);
            instance.segmentPositions.set(
                    i,
                    samplePathAtDistance(instance, distanceBehindHead)
            );
            previousAlive = i;
        }
    }

    private Location samplePathAtDistance(DrifterInstance instance, double wantedDistance) {
        if (instance.flightPath.isEmpty()) return getHeadPosition(instance);

        double travelled = 0.0;

        for (int i = 1; i < instance.flightPath.size(); i++) {
            Location newer = instance.flightPath.get(i - 1);
            Location older = instance.flightPath.get(i);
            double section = newer.distance(older);
            if (section <= 0.0001) continue;

            if (travelled + section >= wantedDistance) {
                double ratio = (wantedDistance - travelled) / section;
                Vector point = newer.toVector().add(
                        older.toVector().subtract(newer.toVector()).multiply(ratio)
                );
                return point.toLocation(newer.getWorld());
            }

            travelled += section;
        }

        Location last = instance.flightPath.get(instance.flightPath.size() - 1).clone();
        if (instance.flightPath.size() < 2) return last;

        Location before = instance.flightPath.get(instance.flightPath.size() - 2);
        Vector backwards = last.toVector().subtract(before.toVector());
        if (backwards.lengthSquared() < 0.0001) {
            backwards = new Vector(-1, 0, 0);
        } else {
            backwards.normalize();
        }

        return last.add(backwards.multiply(wantedDistance - travelled));
    }

    private void positionMagnetizedChain(DrifterInstance instance) {
        int exposed = instance.exposedSegment;
        if (exposed < 0) {
            positionBodyAlongFlightPath(instance);
            return;
        }

        Location magnetized = instance.segmentPositions.get(exposed).clone();
        Location oldHead = getHeadPosition(instance);
        Vector away = oldHead.toVector().subtract(magnetized.toVector());

        if (away.lengthSquared() < 0.001) {
            away = getCurrentForward(instance);
        } else {
            away.normalize();
        }

        Location previous = magnetized;
        int previousIndex = exposed;

        for (int i = exposed - 1; i >= 0; i--) {
            if (instance.destroyed[i]) continue;

            double spacing = calculateAliveSpacing(i, previousIndex);
            Location position = previous.clone().add(away.clone().multiply(spacing));
            instance.segmentPositions.set(i, position);
            previous = position;
            previousIndex = i;
        }
    }

    private void rebuildFlightPathFromCurrentShape(DrifterInstance instance) {
        instance.flightPath.clear();
        Location head = getHeadPosition(instance);
        instance.flightPath.add(head.clone());

        int previousAlive = 0;
        for (int i = 1; i < SEGMENT_SCALES.length; i++) {
            if (instance.destroyed[i] && !instance.isStageFour()) continue;
            appendPathSection(
                    instance,
                    instance.segmentPositions.get(previousAlive),
                    instance.segmentPositions.get(i)
            );
            previousAlive = i;
        }

        trimFlightPath(instance);
    }

    private void appendPathSection(DrifterInstance instance, Location from, Location to) {
        double distance = from.distance(to);
        if (distance < 0.001) return;

        Vector direction = to.toVector().subtract(from.toVector()).normalize();
        for (double travelled = PATH_SAMPLE_DISTANCE;
             travelled <= distance;
             travelled += PATH_SAMPLE_DISTANCE) {
            instance.flightPath.add(from.clone().add(direction.clone().multiply(travelled)));
        }
    }

    private double calculateAliveSpacing(int first, int second) {
        int low = Math.min(first, second);
        int high = Math.max(first, second);
        double spacing = 0.0;
        for (int i = low; i < high; i++) spacing += SEGMENT_SPACING[i];
        return spacing;
    }

    private void stun(DrifterInstance instance) {
        instance.state = DrifterState.STUNNED;
        instance.stateUntilTick = instance.ticks + STUN_DURATION_TICKS;
        instance.waypoint = null;
        instance.slamTarget = null;
        Location head = getHeadPosition(instance);
        head.getWorld().playSound(head, Sound.BLOCK_ANVIL_LAND, 4.0f, 0.5f);
        head.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, head, 100, 4, 4, 4, 0.15);
        for (Player player : getCombatTargets(instance)) {
            player.sendMessage("§e§lTHE DRIFTER IS STUNNED!");
            player.sendMessage("§bTechnician: use The Magnet!");
        }
    }

    private void tickStunned(DrifterInstance instance) {
        Location head = getHeadPosition(instance);
        if (instance.ticks % 4 == 0) {
            head.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, head, 12, 3, 3, 3, 0.06);
        }
        if (instance.ticks >= instance.stateUntilTick) returnToHunt(instance);
    }

    @EventHandler
    public void onMagnetUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR
                && action != Action.RIGHT_CLICK_BLOCK) return;

        if (!isMagnet(event.getItem())) return;

        event.setCancelled(true);

        Player player = event.getPlayer();

        if (!storyManager.isTechnician(player)) {
            player.sendMessage("§cOnly the Technician can use The Magnet.");
            return;
        }

        /*
         * Second miniboss Phase 2:
         * the Technician drags the flying Bedrock Titan head
         * down into the axe/Mace melee window.
         */
        if (plugin.getNetherTitanBossManager() != null
                && plugin.getNetherTitanBossManager().tryUseMagnet(player)) {
            return;
        }

        /*
         * The same Technician Magnet is used against the
         * Great Crawler. Let that encounter consume the
         * Magnet action before Drifter logic runs.
         */
        if (plugin.getCrawlerManager() != null
                && plugin.getCrawlerManager().tryUseMagnet(player)) {
            return;
        }

        /*
         * Stage 4:
         * no stun required. While protected/flying, the Technician
         * gets ONE 50% attempt during that flying phase.
         */
        DrifterInstance stageFourTarget =
                findNearestStageFourFlying(player.getLocation());

        if (stageFourTarget != null) {
            tryStageFourMagnet(stageFourTarget, player);
            return;
        }

        /*
         * Stage 3 keeps its normal stunned-Drifter Magnet mechanic.
         */
        DrifterInstance instance =
                findNearestStunned(player.getLocation());

        if (instance == null) {
            player.sendMessage("§cNo eligible Drifter is available for The Magnet.");
            return;
        }

        beginMagnetPull(instance, player);
    }

    private void beginMagnetPull(DrifterInstance instance, Player technician) {
        int segment = findNextMagnetSegment(instance);
        if (segment < 0) return;

        clearMagnetGlow(instance);
        instance.exposedSegment = segment;
        instance.technicianPlayer = technician.getUniqueId();
        instance.state = DrifterState.MAGNET_PULL;
        setMagnetGlow(instance, segment, true);

        technician.sendMessage("§6§lTHE MAGNET LOCKS ON!");
        technician.sendMessage("§7Target: §6" + getSegmentName(segment));
        technician.playSound(technician.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 2.5f, 1.5f);
    }

    private void tickMagnetPull(DrifterInstance instance) {
        Player technician = Bukkit.getPlayer(instance.technicianPlayer);
        if (technician == null || !technician.isOnline()) {
            returnToHunt(instance);
            return;
        }

        int segment = instance.exposedSegment;
        if (segment < 0) {
            returnToHunt(instance);
            return;
        }

        Location current = instance.segmentPositions.get(segment);
        Location target = getMagnetLockPoint(technician);
        Vector direction = target.toVector().subtract(current.toVector());
        double distance = direction.length();

        if (distance <= MAGNET_LOCK_DISTANCE) {
            instance.segmentPositions.set(segment, target.clone());
            instance.state = DrifterState.PINNED;
            instance.stateUntilTick = instance.ticks + PIN_DURATION_TICKS;
            for (Player player : getCombatTargets(instance)) {
                player.sendMessage("§6§lMAGNET LOCKED: §f" + getSegmentName(segment));
                player.sendMessage("§7Hit the §6glowing orange segment §7with swords.");
            }
            return;
        }

        direction.normalize().multiply(Math.min(MAGNET_SPEED, distance));
        instance.segmentPositions.set(segment, current.clone().add(direction));
    }

    private void tickPinned(DrifterInstance instance) {
        Player technician = Bukkit.getPlayer(instance.technicianPlayer);
        if (technician == null || !technician.isOnline()) {
            returnToHunt(instance);
            return;
        }

        int segment = instance.exposedSegment;
        if (segment < 0) {
            returnToHunt(instance);
            return;
        }

        instance.segmentPositions.set(segment, getMagnetLockPoint(technician));

        if (instance.ticks >= instance.stateUntilTick) {
            for (Player player : getCombatTargets(instance)) {
                player.sendMessage("§cThe Drifter tears free of The Magnet!");
            }
            returnToHunt(instance);
        }
    }

    private Location getMagnetLockPoint(Player technician) {
        Vector forward = technician.getLocation().getDirection();
        forward.setY(0);
        if (forward.lengthSquared() < 0.001) forward = new Vector(0, 0, 1);
        forward.normalize().multiply(5.0);
        return technician.getLocation().clone().add(forward).add(0, 1.75, 0);
    }

    private void setMagnetGlow(DrifterInstance instance, int segment, boolean enabled) {
        if (segment < 0 || segment >= instance.displays.size()) return;
        BlockDisplay display = instance.displays.get(segment);
        if (display == null || !display.isValid()) return;
        display.setGlowing(enabled);
        display.setGlowColorOverride(enabled ? MAGNET_GLOW_COLOR : null);
    }

    private void clearMagnetGlow(DrifterInstance instance) {
        for (BlockDisplay display : instance.displays) {
            if (display == null || !display.isValid()) continue;
            display.setGlowing(false);
            display.setGlowColorOverride(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onSegmentDamage(EntityDamageByEntityEvent event) {
        SegmentTarget target = hitboxRegistry.get(event.getEntity().getUniqueId());
        if (target == null) return;
        event.setCancelled(true);
        if (!(event.getDamager() instanceof Player player)) return;

        DrifterInstance instance = target.drifter();
        int segment = target.segmentIndex();

        if (instance.isStageFour()) {
            handleStageFourMelee(instance, player);
            return;
        }

        if (instance.state != DrifterState.PINNED) {
            player.sendMessage("§cOnly the magnetized segment can be sword-damaged.");
            return;
        }
        if (segment != instance.exposedSegment) {
            player.sendMessage("§cThe Magnet is not exposing that segment.");
            return;
        }

        double damage = getSwordDamage(player.getInventory().getItemInMainHand().getType());
        if (damage <= 0.0) {
            player.sendMessage("§cUse a sword on the glowing orange segment.");
            return;
        }
        damageExposedSegment(instance, segment, damage, player);
    }

    private void damageExposedSegment(DrifterInstance instance, int segment, double damage, Player attacker) {
        if (instance.destroyed[segment]) return;
        instance.segmentHealth[segment] = Math.max(0.0, instance.segmentHealth[segment] - damage);

        Location location = instance.segmentPositions.get(segment);
        location.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, location, 10, 1.5, 1.5, 1.5, 0.05);
        location.getWorld().playSound(location, Sound.ENTITY_PHANTOM_HURT, 1.8f, 0.8f);
        attacker.sendMessage("§6" + getSegmentName(segment) + ": §f"
                + (int) Math.ceil(instance.segmentHealth[segment]) + "/" + (int) SEGMENT_MAX_HEALTH);

        if (instance.segmentHealth[segment] > 0.0) return;

        destroySegment(instance, segment);
        if (segment == 0) {
            beginDeath(instance);
            return;
        }

        instance.nextMagnetSegment = segment - 1;
        instance.exposedSegment = -1;
        clearMagnetGlow(instance);
        rebuildFlightPathFromCurrentShape(instance);
        for (Player player : getCombatTargets(instance)) {
            player.sendMessage("§d§l" + getSegmentName(segment) + " DESTROYED!");
            player.sendMessage("§7Force another crash to expose the next segment.");
        }
        returnToHunt(instance);
    }

    @EventHandler
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player)) return;
        ItemStack weapon = event.getBow();
        if (weapon == null) return;

        byte marker;
        if (weapon.getType() == Material.BOW) {
            marker = 1;
        } else if (weapon.getType() == Material.CROSSBOW) {
            marker = 2;
        } else {
            return;
        }

        event.getProjectile().getPersistentDataContainer().set(
                bowProjectileKey,
                PersistentDataType.BYTE,
                marker
        );
    }

    private void checkRangedProjectiles(DrifterInstance instance) {
        if (instance.state == DrifterState.IDLE
                || instance.state == DrifterState.PINNED
                || instance.state == DrifterState.MAGNET_PULL
                || instance.state == DrifterState.DYING
                || instance.state == DrifterState.DEAD) return;

        World world = instance.anchor.getWorld();
        for (AbstractArrow arrow : new ArrayList<>(world.getEntitiesByClass(AbstractArrow.class))) {
            if (!(arrow.getShooter() instanceof Player)) continue;
            int hitSegment = findArrowHitSegment(instance, arrow.getLocation());
            if (hitSegment < 0) continue;

            if (instance.isStageFour()) {
                if (instance.state != DrifterState.STAGE4_COOLDOWN) {
                    arrow.remove();
                    continue;
                }

                Byte marker = arrow.getPersistentDataContainer().get(
                        bowProjectileKey,
                        PersistentDataType.BYTE
                );
                if (marker == null) continue;

                double damage = marker == (byte) 2
                        ? STAGE4_CROSSBOW_DAMAGE
                        : STAGE4_RANGED_DAMAGE;
                damageStageFour(instance, damage);
                arrow.remove();
                continue;
            }

            Byte marker = arrow.getPersistentDataContainer().get(
                    bowProjectileKey,
                    PersistentDataType.BYTE
            );
            if (marker == null) continue;

            if (instance.state == DrifterState.HUNTING
                    || instance.state == DrifterState.SLAM_ASCEND
                    || instance.state == DrifterState.SLAM_DIVE
                    || instance.state == DrifterState.STUNNED) {
                double damage = marker == (byte) 2
                        ? CROSSBOW_DAMAGE
                        : BOW_DAMAGE;
                instance.segmentHealth[hitSegment] = Math.max(
                        1.0,
                        instance.segmentHealth[hitSegment] - damage
                );
                Location hit = instance.segmentPositions.get(hitSegment);
                hit.getWorld().spawnParticle(Particle.CRIT, hit, 8, 1, 1, 1, 0.03);
                hit.getWorld().playSound(hit, Sound.ENTITY_PHANTOM_HURT, 1.2f, 1.2f);
                arrow.remove();
            }
        }
    }

    private int findArrowHitSegment(DrifterInstance instance, Location arrowLocation) {
        int hitSegment = -1;
        double closest = Double.MAX_VALUE;
        for (int i = 0; i < SEGMENT_SCALES.length; i++) {
            if (instance.destroyed[i] && !instance.isStageFour()) continue;
            Location segment = instance.segmentPositions.get(i);
            double radius = Math.max(1.6, SEGMENT_SCALES[i] * 0.62);
            double distance = segment.distanceSquared(arrowLocation);
            if (distance <= radius * radius && distance < closest) {
                closest = distance;
                hitSegment = i;
            }
        }
        return hitSegment;
    }


    /*
     * ========================================
     * STAGE-4 MAGNET TUG
     * ========================================
     */

    private DrifterInstance findNearestStageFourFlying(Location location) {
        if (location == null || location.getWorld() == null) return null;

        DrifterInstance nearest = null;
        double nearestDistance =
                Double.MAX_VALUE;

        /*
         * No range gate. If an eligible Stage-4 Drifter is active in the
         * Technician's world, The Magnet can attempt to catch it.
         */
        for (DrifterInstance instance : getAllInstances()) {
            if (!instance.isStageFour()
                    || instance.state != DrifterState.STAGE4_FLYING) {
                continue;
            }

            Location head = getHeadPosition(instance);
            if (head.getWorld() != location.getWorld()) continue;

            double distance = head.distanceSquared(location);
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = instance;
            }
        }

        return nearest;
    }

    private void tryStageFourMagnet(
            DrifterInstance instance,
            Player technician
    ) {
        if (instance.stageFourMagnetAttemptedThisFlight) {
            technician.sendMessage(
                    "§7The Magnet already tried to catch the Drifter during this flying phase."
            );
            return;
        }

        instance.stageFourMagnetAttemptedThisFlight = true;

        if (ThreadLocalRandom.current().nextDouble()
                >= STAGE4_MAGNET_SUCCESS_CHANCE) {

            Location head = getHeadPosition(instance);

            head.getWorld().spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    head,
                    40,
                    3,
                    3,
                    3,
                    0.12
            );

            technician.playSound(
                    technician.getLocation(),
                    Sound.BLOCK_BEACON_DEACTIVATE,
                    1.8f,
                    0.65f
            );

            technician.sendMessage(
                    "§cThe Drifter tears away before The Magnet can lock on!"
            );
            return;
        }

        beginStageFourMagnetTug(instance, technician);
    }

    private void beginStageFourMagnetTug(
            DrifterInstance instance,
            Player technician
    ) {
        instance.state = DrifterState.STAGE4_MAGNET_TUG;
        instance.technicianPlayer = technician.getUniqueId();
        instance.stateUntilTick =
                instance.ticks + STAGE4_MAGNET_TUG_TICKS;

        Location head = getHeadPosition(instance);

        Vector escape =
                head.toVector()
                        .subtract(
                                technician.getLocation().toVector()
                        );

        escape.setY(0.15);

        if (escape.lengthSquared() < 0.001) {
            escape = getCurrentForward(instance);
        }

        escape.normalize();

        Vector side =
                new Vector(
                        -escape.getZ(),
                        0,
                        escape.getX()
                );

        side.multiply(
                ThreadLocalRandom.current().nextBoolean()
                        ? 0.35
                        : -0.35
        );

        instance.stageFourEscapeDirection =
                escape.add(side).normalize();

        setWholeDrifterGlow(instance, true);

        technician.sendMessage("§6§lTHE MAGNET CATCHES!");
        technician.sendMessage(
                "§7Back up and hold your ground — the Drifter is pulling against you!"
        );

        for (Player player : getCombatTargets(instance)) {
            player.sendMessage(
                    "§6The Stage-4 Drifter is Magnetized! §fUse an axe or mace!"
            );
        }

        technician.playSound(
                technician.getLocation(),
                Sound.BLOCK_BEACON_ACTIVATE,
                2.4f,
                1.35f
        );
    }

    private void tickStageFourMagnetTug(
            DrifterInstance instance
    ) {
        Player technician =
                Bukkit.getPlayer(instance.technicianPlayer);

        if (technician == null
                || !technician.isOnline()
                || technician.getWorld() != instance.anchor.getWorld()) {
            stageFourBreakFree(instance);
            return;
        }

        Location head = getHeadPosition(instance);
        Location technicianPoint =
                technician.getLocation().clone().add(0, 1.4, 0);

        Vector towardTechnician =
                technicianPoint.toVector()
                        .subtract(head.toVector());

        double distance = towardTechnician.length();

        Vector movement = new Vector();

        if (distance > 0.001) {
            movement.add(
                    towardTechnician.clone()
                            .normalize()
                            .multiply(STAGE4_MAGNET_PULL_SPEED)
            );
        }

        Vector escape =
                instance.stageFourEscapeDirection == null
                        ? getCurrentForward(instance)
                        : instance.stageFourEscapeDirection.clone();

        escape.multiply(STAGE4_ESCAPE_SPEED);

        escape.setY(
                escape.getY()
                        + Math.sin(instance.ticks * 0.42) * 0.22
        );

        movement.add(escape);

        if (movement.lengthSquared() > 0.001) {
            Location next = head.clone().add(movement);
            clampToFlightCeiling(instance, next);
            setHeadPositionAndRecord(instance, next);
        }

        /*
         * The Drifter's escape pull nudges the Technician.
         * Walking backward counteracts this.
         */
        if (instance.ticks % 2 == 0) {
            Vector drag = escape.clone();
            drag.setY(0.02);

            if (drag.lengthSquared() > 0.001) {
                drag.normalize()
                        .multiply(STAGE4_TECHNICIAN_DRAG);

                technician.setVelocity(
                        technician.getVelocity().add(drag)
                );
            }
        }

        head.getWorld().spawnParticle(
                Particle.ELECTRIC_SPARK,
                head,
                8,
                2.5,
                2.5,
                2.5,
                0.05
        );

        if (instance.ticks >= instance.stateUntilTick) {
            stageFourBreakFree(instance);
        }
    }

    private void stageFourBreakFree(
            DrifterInstance instance
    ) {
        setWholeDrifterGlow(instance, false);

        Location center = getHeadPosition(instance);

        center.getWorld().spawnParticle(
                Particle.EXPLOSION_EMITTER,
                center,
                4,
                2.5,
                2.5,
                2.5,
                0
        );

        center.getWorld().playSound(
                center,
                Sound.ENTITY_GENERIC_EXPLODE,
                3.0f,
                0.75f
        );

        double radius = 14.0;

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld() != center.getWorld()) continue;

            if (player.getLocation().distanceSquared(center)
                    > radius * radius) {
                continue;
            }

            Vector push =
                    player.getLocation().toVector()
                            .subtract(center.toVector());

            if (push.lengthSquared() < 0.001) {
                push = new Vector(1, 0, 0);
            }

            push.normalize().multiply(1.45);
            push.setY(0.55);
            player.setVelocity(push);
        }

        instance.technicianPlayer = null;
        instance.stageFourEscapeDirection = null;
        instance.state = DrifterState.STAGE4_FLYING;

        /*
         * This is still the SAME flying phase, so the 50/50
         * Magnet roll does not reset until the beam/cooldown
         * cycle returns it to flight.
         */
        instance.nextBeamTick =
                Math.max(
                        instance.nextBeamTick,
                        instance.ticks + 20 * 2
                );

        for (Player player : getCombatTargets(instance)) {
            player.sendMessage("§c§lTHE DRIFTER BREAKS FREE!");
        }
    }

    private void setWholeDrifterGlow(
            DrifterInstance instance,
            boolean enabled
    ) {
        for (BlockDisplay display : instance.displays) {
            if (display == null || !display.isValid()) continue;

            display.setGlowing(enabled);
            display.setGlowColorOverride(
                    enabled
                            ? MAGNET_GLOW_COLOR
                            : null
            );
        }
    }

    private void tickStageFourFlying(DrifterInstance instance) {
        instance.phase += STAGE4_ORBIT_SPEED;
        Location next = instance.anchor.clone().add(
                Math.cos(instance.phase) * 26.0,
                16.0 + Math.sin(instance.phase * 2.0) * 6.0,
                Math.sin(instance.phase) * 26.0
        );
        setHeadPositionAndRecord(instance, next);
        if (instance.ticks >= instance.nextBeamTick) beginStageFourBeam(instance);
    }

    private void beginStageFourBeam(DrifterInstance instance) {
        Player target = findClosestTarget(instance, getHeadPosition(instance));
        if (target == null) {
            instance.nextBeamTick = instance.ticks + 20 * 3;
            return;
        }
        instance.targetPlayer = target.getUniqueId();
        instance.beamTarget = target.getLocation().clone().add(0, 1.0, 0);
        instance.state = DrifterState.STAGE4_BEAM;
        instance.stateUntilTick = instance.ticks + STAGE4_BEAM_DURATION_TICKS;
        target.sendTitle("§4§lTHE DRIFTER LOCKS ON", "§cMOVE!", 5, 30, 5);
        target.playSound(target.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE, 2.0f, 1.2f);
    }

    private void tickStageFourBeam(DrifterInstance instance) {
        Player target = Bukkit.getPlayer(instance.targetPlayer);
        if (target != null && target.isOnline()) {
            instance.beamTarget = target.getLocation().clone().add(0, 1.0, 0);
        }
        if (instance.beamTarget == null) {
            enterStageFourCooldown(instance);
            return;
        }
        renderRedBeam(getHeadPosition(instance), instance.beamTarget, instance.ticks);
        if (instance.ticks < instance.stateUntilTick) return;
        explodeStageFourBeam(instance, instance.beamTarget);
        enterStageFourCooldown(instance);
    }

    private void renderRedBeam(Location start, Location end, int tick) {
        Vector delta = end.toVector().subtract(start.toVector());
        double length = delta.length();
        if (length < 0.01) return;
        Vector direction = delta.clone().normalize();
        Vector side = direction.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.001) side = new Vector(1, 0, 0);
        side.normalize();
        Vector up = side.clone().crossProduct(direction).normalize();
        int steps = Math.max(8, (int) (length * 2.0));

        for (int i = 0; i <= steps; i++) {
            double distance = length * i / steps;
            Vector point = start.toVector().add(direction.clone().multiply(distance));
            double phase = tick * 0.45 + i * 0.65;
            Vector spiral = side.clone().multiply(Math.cos(phase) * 0.45)
                    .add(up.clone().multiply(Math.sin(phase) * 0.45));
            Location core = point.toLocation(start.getWorld());
            Location ring = point.clone().add(spiral).toLocation(start.getWorld());
            start.getWorld().spawnParticle(Particle.DUST, core, 1, 0, 0, 0, 0, RED_BEAM_DUST);
            start.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, ring, 1, 0, 0, 0, 0);
        }
    }

    private void explodeStageFourBeam(DrifterInstance instance, Location impact) {
        World world = impact.getWorld();
        world.spawnParticle(Particle.EXPLOSION_EMITTER, impact, 3, 1.5, 1.5, 1.5, 0);
        world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, 4.0f, 0.7f);

        for (int x = -4; x <= 4; x++) {
            for (int y = -4; y <= 4; y++) {
                for (int z = -4; z <= 4; z++) {
                    if (Math.random() > 0.24) continue;
                    Block block = world.getBlockAt(impact.getBlockX() + x, impact.getBlockY() + y, impact.getBlockZ() + z);
                    if (block.getType().isAir() || isProtectedBlock(block.getType())) continue;
                    block.setType(Material.AIR, false);
                }
            }
        }

        for (Player player : getCombatTargets(instance)) {
            if (player.getLocation().distanceSquared(impact) > 64.0) continue;
            plugin.getStoryLifeManager().markShifterDamage(player);
            player.damage(10.0);
            Vector launch = player.getLocation().toVector().subtract(impact.toVector());
            if (launch.lengthSquared() < 0.001) launch = new Vector(1, 0, 0);
            launch.normalize().multiply(1.65);
            launch.setY(1.15);
            player.setVelocity(launch);
        }
    }

    private void enterStageFourCooldown(DrifterInstance instance) {
        instance.state = DrifterState.STAGE4_COOLDOWN;
        instance.stateUntilTick = instance.ticks + STAGE4_COOLDOWN_TICKS;
        instance.beamTarget = null;
        for (Player player : getCombatTargets(instance)) {
            player.sendMessage("§a§lTHE DRIFTER IS COOLING DOWN!");
            player.sendMessage("§7Bow, crossbow, or mace can hurt it now.");
        }
    }

    private void tickStageFourCooldown(DrifterInstance instance) {
        instance.phase += 0.10;
        Location next = instance.anchor.clone().add(
                Math.cos(instance.phase) * 12.0,
                14.0 + Math.sin(instance.phase * 3.0) * 2.5,
                Math.sin(instance.phase) * 12.0
        );
        setHeadPositionAndRecord(instance, next);
        getHeadPosition(instance).getWorld().spawnParticle(Particle.SMOKE, getHeadPosition(instance), 8, 3, 3, 3, 0.03);
        if (instance.ticks >= instance.stateUntilTick) {
            instance.state = DrifterState.STAGE4_FLYING;
            instance.stageFourMagnetAttemptedThisFlight = false;
            instance.nextBeamTick = instance.ticks + STAGE4_BEAM_INTERVAL_TICKS;
        }
    }

    private void handleStageFourMelee(
            DrifterInstance instance,
            Player player
    ) {
        Material weapon =
                player.getInventory()
                        .getItemInMainHand()
                        .getType();

        /*
         * While caught by The Magnet:
         * AXE or MACE.
         */
        if (instance.state == DrifterState.STAGE4_MAGNET_TUG) {
            double damage =
                    getStageFourMagnetMeleeDamage(weapon);

            if (damage <= 0.0) {
                player.sendMessage(
                        "§cUse an axe or mace while the Drifter is caught by The Magnet."
                );
                return;
            }

            damageStageFourDuringMagnet(instance, damage);
            return;
        }

        /*
         * Existing beam cooldown:
         * Mace remains the melee option.
         */
        if (instance.state != DrifterState.STAGE4_COOLDOWN) {
            player.sendMessage(
                    "§cThe Drifter is protected right now."
            );
            return;
        }

        if (weapon != Material.MACE) {
            player.sendMessage(
                    "§cUse a mace for melee damage during beam cooldown."
            );
            return;
        }

        damageStageFour(instance, STAGE4_MACE_DAMAGE);
    }

    private double getStageFourMagnetMeleeDamage(
            Material material
    ) {
        return switch (material) {
            case WOODEN_AXE -> STAGE4_AXE_WOOD_DAMAGE;
            case GOLDEN_AXE -> STAGE4_AXE_GOLD_DAMAGE;
            case STONE_AXE -> STAGE4_AXE_STONE_DAMAGE;
            case IRON_AXE -> STAGE4_AXE_IRON_DAMAGE;
            case DIAMOND_AXE -> STAGE4_AXE_DIAMOND_DAMAGE;
            case NETHERITE_AXE -> STAGE4_AXE_NETHERITE_DAMAGE;
            case MACE -> STAGE4_MACE_DAMAGE;
            default -> 0.0;
        };
    }

    private void damageStageFourDuringMagnet(
            DrifterInstance instance,
            double damage
    ) {
        if (instance.state != DrifterState.STAGE4_MAGNET_TUG) return;

        instance.stageFourHealth =
                Math.max(
                        0.0,
                        instance.stageFourHealth - damage
                );

        Location head = getHeadPosition(instance);

        head.getWorld().spawnParticle(
                Particle.DAMAGE_INDICATOR,
                head,
                12,
                3,
                3,
                3,
                0.08
        );

        head.getWorld().playSound(
                head,
                Sound.ENTITY_WARDEN_HURT,
                1.5f,
                1.25f
        );

        if (instance.stageFourHealth <= 0.0) {
            beginDeath(instance);
        }
    }

    private void damageStageFour(DrifterInstance instance, double damage) {
        if (instance.state != DrifterState.STAGE4_COOLDOWN) return;
        instance.stageFourHealth = Math.max(0.0, instance.stageFourHealth - damage);
        Location head = getHeadPosition(instance);
        head.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, head, 14, 3, 3, 3, 0.08);
        head.getWorld().playSound(head, Sound.ENTITY_WARDEN_HURT, 1.6f, 1.1f);
        if (instance.stageFourHealth <= 0.0) beginDeath(instance);
    }

    private void beginDeath(DrifterInstance instance) {
        if (instance.state == DrifterState.DYING || instance.state == DrifterState.DEAD) return;
        clearMagnetGlow(instance);
        setWholeDrifterGlow(instance, false);
        instance.state = DrifterState.DYING;
        instance.dyingStartTick = instance.ticks;
        removeBossBar(instance);
        for (Player player : getCombatTargets(instance)) {
            player.sendTitle("§6§lTHE DRIFTER IS FALLING APART", "", 5, 35, 10);
        }
    }

    private void tickDying(DrifterInstance instance) {
        int elapsed = instance.ticks - instance.dyingStartTick;
        for (int i = 0; i < instance.segmentPositions.size(); i++) {
            if (instance.destroyed[i] && !instance.isStageFour()) continue;
            instance.segmentPositions.set(i, instance.segmentPositions.get(i).clone().add(0, 0.22, 0));
        }
        Location head = getHeadPosition(instance);
        head.getWorld().spawnParticle(Particle.LAVA, head, 6, 3, 3, 3, 0.03);
        if (elapsed >= 60) finishDeath(instance);
    }

    private void finishDeath(DrifterInstance instance) {
        if (instance.state == DrifterState.DEAD) return;
        Location head = getHeadPosition(instance);
        World world = head.getWorld();
        world.spawnParticle(Particle.EXPLOSION_EMITTER, head, 12, 5, 5, 5, 0);
        world.playSound(head, Sound.ENTITY_PHANTOM_DEATH, 5.0f, 0.65f);
        world.playSound(head, Sound.ENTITY_WARDEN_DEATH, 5.0f, 0.75f);
        spawnMagmaBurst(instance, head);
        instance.state = DrifterState.DEAD;

        if (plugin.getStoryArcManager().isArcOne() && !instance.isDebug()
                && instance.kind == DrifterKind.STAGE_THREE) {
            plugin.getCompassManager().issueStoryCompass(4);
        }

        if (plugin.getStoryArcManager().isArcOne() && !instance.isDebug()
                && instance.kind == DrifterKind.STAGE_FOUR
                && plugin.getStageFourManager() != null) {
            plugin.getStageFourManager().onStageFourDrifterDefeated();
        }

        instance.removalTicks = 5;
    }

    private void spawnMagmaBurst(DrifterInstance instance, Location center) {
        List<Player> targets = getCombatTargets(instance);
        for (int i = 0; i < 18; i++) {
            FallingBlock magma = center.getWorld().spawnFallingBlock(
                    center.clone().add(0, 1.0, 0),
                    Material.MAGMA_BLOCK.createBlockData()
            );
            magma.setDropItem(false);
            magma.setHurtEntities(true);

            Vector velocity;
            if (!targets.isEmpty()) {
                Player target = targets.get(ThreadLocalRandom.current().nextInt(targets.size()));
                velocity = target.getLocation().clone().add(0, 1, 0).toVector().subtract(center.toVector());
                if (velocity.lengthSquared() < 0.001) velocity = new Vector(1, 0.4, 0);
                velocity.normalize().multiply(1.0 + Math.random() * 0.45);
                velocity.setY(0.65 + Math.random() * 0.55);
            } else {
                velocity = new Vector(Math.random() - 0.5, 0.7 + Math.random() * 0.5, Math.random() - 0.5)
                        .normalize().multiply(1.1);
            }
            magma.setVelocity(velocity);
            plugin.getArcTasks().expire(magma, 70L);
        }
    }

    private void createBossBar(DrifterInstance instance) {
        removeBossBar(instance);
        instance.bossBar = Bukkit.createBossBar("THE DRIFTER", BarColor.PURPLE, BarStyle.SEGMENTED_10);
        instance.bossBar.setVisible(true);
        updateBossBar(instance);
    }

    private void updateBossBar(DrifterInstance instance) {
        if (instance.bossBar == null) return;
        double health = instance.isStageFour() ? instance.stageFourHealth : getTotalSegmentHealth(instance);
        double max = instance.isStageFour() ? STAGE4_MAX_HEALTH : TOTAL_MAX_HEALTH;
        instance.bossBar.setProgress(Math.max(0.0, Math.min(1.0, health / max)));

        String state;
        if (instance.state == DrifterState.PINNED && instance.exposedSegment >= 0) {
            state = "MAGNETIZED: " + getSegmentName(instance.exposedSegment);
        } else if (instance.state == DrifterState.HUNTING) {
            state = switch (instance.huntMode) {
                case STALK -> "HUNTING";
                case RETREAT -> "AIRBORNE";
                case RAM -> "RAMMING";
            };
        } else {
            state = instance.state.name().replace('_', ' ');
        }

        instance.bossBar.setTitle("THE DRIFTER — " + state + " — "
                + (int) Math.ceil(health) + "/" + (int) max);

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld() == instance.anchor.getWorld()) instance.bossBar.addPlayer(player);
            else instance.bossBar.removePlayer(player);
        }
    }

    private double getTotalSegmentHealth(DrifterInstance instance) {
        double health = 0.0;
        for (double value : instance.segmentHealth) health += value;
        return health;
    }

    private void positionModel(DrifterInstance instance) {
        for (int i = 0; i < SEGMENT_SCALES.length; i++) {
            if (instance.destroyed[i] && !instance.isStageFour()) continue;
            Location location = instance.segmentPositions.get(i);
            BlockDisplay display = instance.displays.get(i);
            if (display != null && display.isValid()) {
                display.teleport(location);
                display.setRotation(calculateSegmentYaw(instance, i), calculateSegmentPitch(instance, i));
            }
            Interaction hitbox = instance.hitboxes.get(i);
            if (hitbox != null && hitbox.isValid()) hitbox.teleport(getHitboxLocation(location, i));
        }

        if (!instance.destroyed[0] || instance.isStageFour()) {
            Location head = instance.segmentPositions.get(0);
            float yaw = calculateSegmentYaw(instance, 0);
            for (int i = 0; i < instance.headDecorations.size(); i++) {
                BlockDisplay heart = instance.headDecorations.get(i);
                if (!heart.isValid()) continue;
                HeadDecorationDefinition definition = HEAD_DECORATIONS.get(i);
                Vector offset = rotateHorizontalOffset(definition.x(), definition.y(), definition.z(), yaw);
                heart.teleport(head.clone().add(offset));
                heart.setRotation(yaw + definition.yaw(), 0);
            }
        }
    }

    private Location getHitboxLocation(Location center, int index) {
        double height = Math.max(2.5, SEGMENT_SCALES[index] + 1.5);
        return center.clone().add(0, -height / 2.0, 0);
    }

    private float calculateSegmentYaw(DrifterInstance instance, int index) {
        int other = findOrientationNeighbor(instance, index);
        if (other < 0) return 0.0f;
        Location from = instance.segmentPositions.get(index);
        Location to = instance.segmentPositions.get(other);
        return (float) Math.toDegrees(Math.atan2(-(from.getX() - to.getX()), from.getZ() - to.getZ()));
    }

    private float calculateSegmentPitch(DrifterInstance instance, int index) {
        int other = findOrientationNeighbor(instance, index);
        if (other < 0) return 0.0f;
        Location from = instance.segmentPositions.get(index);
        Location to = instance.segmentPositions.get(other);
        double dx = from.getX() - to.getX();
        double dy = from.getY() - to.getY();
        double dz = from.getZ() - to.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        return (float) -Math.toDegrees(Math.atan2(dy, horizontal));
    }

    private int findOrientationNeighbor(DrifterInstance instance, int index) {
        for (int i = index + 1; i < SEGMENT_SCALES.length; i++) {
            if (!instance.destroyed[i] || instance.isStageFour()) return i;
        }
        for (int i = index - 1; i >= 0; i--) {
            if (!instance.destroyed[i] || instance.isStageFour()) return i;
        }
        return -1;
    }

    private Vector rotateHorizontalOffset(double x, double y, double z, float yaw) {
        double radians = Math.toRadians(-yaw);
        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        return new Vector(x * cos - z * sin, y, x * sin + z * cos);
    }

    private void moveHeadToward(DrifterInstance instance, Location target, double speed) {
        Location head = getHeadPosition(instance);
        Vector desired = target.toVector().subtract(head.toVector());
        if (desired.lengthSquared() < 0.001) return;

        desired.normalize();
        Vector current = getCurrentForward(instance);
        Vector direction = current.multiply(0.52).add(desired.multiply(0.48));
        if (direction.lengthSquared() < 0.001) direction = desired;

        direction.normalize().multiply(speed);
        Location next = head.clone().add(direction);
        clampToFlightCeiling(instance, next);
        setHeadPositionAndRecord(instance, next);
    }

    private void clampToFlightCeiling(DrifterInstance instance, Location location) {
        location.setY(Math.min(
                instance.anchor.getY() + MAX_HEIGHT,
                location.getY()
        ));
    }

    private Vector getCurrentForward(DrifterInstance instance) {
        if (instance.flightPath.size() >= 2) {
            Vector direction = instance.flightPath.get(0).toVector()
                    .subtract(instance.flightPath.get(1).toVector());
            if (direction.lengthSquared() > 0.001) return direction.normalize();
        }

        int next = findNextAliveAfter(instance, 0);
        if (next >= 0) {
            Vector direction = instance.segmentPositions.get(0).toVector()
                    .subtract(instance.segmentPositions.get(next).toVector());
            if (direction.lengthSquared() > 0.001) return direction.normalize();
        }

        return new Vector(1, 0, 0);
    }

    private Location getHeadPosition(DrifterInstance instance) {
        return instance.segmentPositions.get(0).clone();
    }

    private Location calculateIdleHeadPosition(Location anchor, double phase) {
        return anchor.clone().add(
                Math.cos(phase) * ORBIT_RADIUS,
                BASE_HEIGHT + Math.sin(phase * 2.0) * IDLE_WAVE_HEIGHT,
                Math.sin(phase) * ORBIT_RADIUS
        );
    }

    private void returnToHunt(DrifterInstance instance) {
        clearMagnetGlow(instance);
        instance.state = DrifterState.HUNTING;
        instance.targetPlayer = null;
        instance.technicianPlayer = null;
        instance.exposedSegment = -1;
        instance.waypoint = null;
        instance.slamTarget = null;
        instance.nextSlamTick = instance.ticks + SLAM_INTERVAL_TICKS;

        rebuildFlightPathFromCurrentShape(instance);

        Player target = findClosestTarget(instance, getHeadPosition(instance));
        if (target != null) {
            enterRetreatMode(instance, target);
        } else {
            instance.huntMode = HuntMode.STALK;
            instance.huntModeUntilTick = instance.ticks + STALK_MIN_TICKS;
        }
    }

    private int findNextMagnetSegment(DrifterInstance instance) {
        for (int i = instance.nextMagnetSegment; i >= 0; i--) {
            if (!instance.destroyed[i]) return i;
        }
        return -1;
    }

    private int findNextAliveAfter(DrifterInstance instance, int index) {
        for (int i = index + 1; i < SEGMENT_SCALES.length; i++) {
            if (!instance.destroyed[i] || instance.isStageFour()) return i;
        }
        return -1;
    }

    private String getSegmentName(int index) {
        return switch (index) {
            case 6 -> "TAIL I";
            case 5 -> "TAIL II";
            case 4 -> "BODY I";
            case 3 -> "BODY II";
            case 2 -> "BODY III";
            case 1 -> "NECK";
            case 0 -> "HEAD";
            default -> "SEGMENT";
        };
    }

    private void destroySegment(DrifterInstance instance, int index) {
        if (index < 0 || index >= SEGMENT_SCALES.length || instance.destroyed[index]) return;
        instance.destroyed[index] = true;
        instance.segmentHealth[index] = 0.0;
        BlockDisplay display = instance.displays.get(index);
        if (display != null && display.isValid()) display.remove();
        Interaction hitbox = instance.hitboxes.get(index);
        if (hitbox != null) {
            hitboxRegistry.remove(hitbox.getUniqueId());
            if (hitbox.isValid()) hitbox.remove();
        }
    }

    private double getSwordDamage(Material material) {
        return switch (material) {
            case WOODEN_SWORD -> 5.0;
            case GOLDEN_SWORD -> 5.0;
            case STONE_SWORD -> 7.0;
            case IRON_SWORD -> 9.0;
            case DIAMOND_SWORD -> 11.0;
            case NETHERITE_SWORD -> 13.0;
            default -> 0.0;
        };
    }

    private boolean inspectTerrainForSlam(Location from, Location next) {
        Vector direction = next.toVector().subtract(from.toVector());
        if (direction.lengthSquared() < 0.001) return false;
        direction.normalize();
        Block firstHard = null;
        World world = next.getWorld();

        for (int x = -3; x <= 3; x++) {
            for (int y = -3; y <= 3; y++) {
                for (int z = -3; z <= 3; z++) {
                    Block block = world.getBlockAt(next.getBlockX() + x, next.getBlockY() + y, next.getBlockZ() + z);
                    Material material = block.getType();
                    if (material.isAir() || isProtectedBlock(material)) continue;
                    if (isSoft(material)) {
                        block.setType(Material.AIR, false);
                        continue;
                    }
                    if (firstHard == null) firstHard = block;
                }
            }
        }

        if (firstHard == null) return false;
        if (isDefensiveWall(firstHard, direction)) return true;
        destroyTowerArea(firstHard);
        return false;
    }

    private boolean isSoft(Material material) {
        if (Tag.LEAVES.isTagged(material) || Tag.LOGS.isTagged(material) || Tag.WOOL.isTagged(material)) return true;
        String name = material.name();
        return name.contains("GRASS") || name.contains("DIRT") || name.contains("SAND")
                || name.contains("GRAVEL") || name.contains("PLANK") || name.contains("WOOD")
                || name.contains("GLASS") || name.contains("CARPET") || name.contains("VINE")
                || name.contains("FLOWER") || name.contains("HAY") || material == Material.SNOW
                || material == Material.SNOW_BLOCK;
    }

    private boolean isProtectedBlock(Material material) {
        return switch (material) {
            case BEDROCK, BARRIER, END_PORTAL, END_PORTAL_FRAME, END_GATEWAY,
                 COMMAND_BLOCK, CHAIN_COMMAND_BLOCK, REPEATING_COMMAND_BLOCK,
                 STRUCTURE_BLOCK, JIGSAW -> true;
            default -> false;
        };
    }

    private boolean isDefensiveWall(Block center, Vector direction) {
        int hard = 0;
        boolean xDominant = Math.abs(direction.getX()) > Math.abs(direction.getZ());
        for (int horizontal = -2; horizontal <= 2; horizontal++) {
            for (int vertical = -2; vertical <= 2; vertical++) {
                Block block;
                if (xDominant) {
                    block = center.getWorld().getBlockAt(center.getX(), center.getY() + vertical, center.getZ() + horizontal);
                } else {
                    block = center.getWorld().getBlockAt(center.getX() + horizontal, center.getY() + vertical, center.getZ());
                }
                if (!block.getType().isAir() && !isSoft(block.getType())) hard++;
            }
        }
        return hard >= 9;
    }

    private void destroyTowerArea(Block center) {
        for (int x = -2; x <= 2; x++) {
            for (int y = -5; y <= 5; y++) {
                for (int z = -2; z <= 2; z++) {
                    Block block = center.getWorld().getBlockAt(center.getX() + x, center.getY() + y, center.getZ() + z);
                    if (block.getType().isAir() || isProtectedBlock(block.getType())) continue;
                    block.setType(Material.AIR, false);
                }
            }
        }
    }

    private void setCenteredScale(BlockDisplay display, float scale) {
        float half = scale / 2.0f;
        display.setTransformation(new Transformation(
                new Vector3f(-half, -half, -half),
                new AxisAngle4f(),
                new Vector3f(scale, scale, scale),
                new AxisAngle4f()
        ));
    }

    private BlockData createAwakeCreakingHeart() {
        try {
            return Bukkit.createBlockData("minecraft:creaking_heart[axis=x,creaking_heart_state=awake]");
        } catch (IllegalArgumentException exception) {
            return Material.CREAKING_HEART.createBlockData();
        }
    }

    private DrifterInstance findNearestStunned(Location location) {
        DrifterInstance nearest = null;
        double distance = Double.MAX_VALUE;
        for (DrifterInstance instance : getAllInstances()) {
            if (instance.state != DrifterState.STUNNED) continue;
            int segment = findNextMagnetSegment(instance);
            if (segment < 0) continue;
            Location position = instance.segmentPositions.get(segment);
            if (position.getWorld() != location.getWorld()) continue;
            double current = position.distanceSquared(location);
            if (current <= distance) {
                distance = current;
                nearest = instance;
            }
        }
        return nearest;
    }

    private DrifterInstance findNearestDrifter(Location location) {
        if (location == null || location.getWorld() == null) return null;

        DrifterInstance nearest = null;
        double nearestDistance = Double.MAX_VALUE;

        for (DrifterInstance instance : getAllInstances()) {
            if (instance.state == DrifterState.DEAD) continue;

            Location head = getHeadPosition(instance);
            if (head.getWorld() != location.getWorld()) continue;

            double distance =
                    head.distanceSquared(location);

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = instance;
            }
        }

        return nearest;
    }

    private DrifterInstance findNearestDebug(Location location) {
        DrifterInstance nearest = null;
        double distance = Double.MAX_VALUE;
        for (DrifterInstance instance : debugDrifters) {
            if (instance.state == DrifterState.DEAD) continue;
            if (instance.anchor.getWorld() != location.getWorld()) continue;
            double current = getHeadPosition(instance).distanceSquared(location);
            if (current < distance) {
                distance = current;
                nearest = instance;
            }
        }
        return nearest;
    }

    private List<DrifterInstance> getAllInstances() {
        List<DrifterInstance> result = new ArrayList<>(debugDrifters);
        if (tetheredStageThree != null) result.add(tetheredStageThree);
        if (stageFour != null) result.add(stageFour);
        return result;
    }

    public boolean removeNearestDebugDrifter(Location location) {
        DrifterInstance instance = findNearestDebug(location);
        if (instance == null) return false;
        removeInstance(instance);
        debugDrifters.remove(instance);
        return true;
    }

    public int removeAllDebugDrifters() {
        int count = debugDrifters.size();
        for (DrifterInstance instance : new ArrayList<>(debugDrifters)) removeInstance(instance);
        debugDrifters.clear();
        return count;
    }

    public void removeTetheredStageThree() {
        if (tetheredStageThree == null) return;
        removeInstance(tetheredStageThree);
        tetheredStageThree = null;
    }

    public void removeStageFour() {
        if (stageFour == null) return;
        removeInstance(stageFour);
        stageFour = null;
    }

    private void removeInstance(DrifterInstance instance) {
        clearMagnetGlow(instance);
        for (Interaction hitbox : instance.hitboxes) {
            if (hitbox == null) continue;
            hitboxRegistry.remove(hitbox.getUniqueId());
            if (hitbox.isValid()) hitbox.remove();
        }
        for (BlockDisplay display : instance.displays) if (display != null && display.isValid()) display.remove();
        for (BlockDisplay heart : instance.headDecorations) if (heart != null && heart.isValid()) heart.remove();
        removeBossBar(instance);
    }

    private void removeBossBar(DrifterInstance instance) {
        if (instance.bossBar == null) return;
        instance.bossBar.removeAll();
        instance.bossBar.setVisible(false);
        instance.bossBar = null;
    }

    private void removeTaggedEntities() {
        hitboxRegistry.clear();
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity.getScoreboardTags().contains(DRIFTER_TAG)) entity.remove();
            }
        }
        tetheredStageThree = null;
        stageFour = null;
        debugDrifters.clear();
    }

    public int purgeStaleEntities() {
        int removed = 0;

        hitboxRegistry.clear();
        tetheredStageThree = null;
        stageFour = null;
        debugDrifters.clear();

        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity.getScoreboardTags().contains(DRIFTER_TAG)) {
                    entity.remove();
                    removed++;
                }
            }
        }

        Location stageThree = loadCompassTarget(3);

        if (stageThree == null
                || stageThree.getWorld() == null) {
            return removed;
        }

        World world = stageThree.getWorld();

        int centerChunkX = stageThree.getBlockX() >> 4;
        int centerChunkZ = stageThree.getBlockZ() >> 4;
        int chunkRadius = 8;

        for (int chunkX = centerChunkX - chunkRadius;
             chunkX <= centerChunkX + chunkRadius;
             chunkX++) {

            for (int chunkZ = centerChunkZ - chunkRadius;
                 chunkZ <= centerChunkZ + chunkRadius;
                 chunkZ++) {

                var chunk =
                        world.getChunkAt(
                                chunkX,
                                chunkZ
                        );

                if (!chunk.isLoaded()) {
                    chunk.load();
                }

                for (Entity entity : chunk.getEntities()) {
                    if (entity.getScoreboardTags().contains(DRIFTER_TAG)) {
                        entity.remove();
                        removed++;
                        continue;
                    }

                    if (!(entity instanceof BlockDisplay display)) {
                        continue;
                    }

                    Material material =
                            display.getBlock().getMaterial();

                    if (material != Material.NETHERITE_BLOCK
                            && material != Material.CREAKING_HEART) {
                        continue;
                    }

                    double cleanupRadius = 160.0;

                    if (display.getLocation()
                            .distanceSquared(stageThree)
                            <= cleanupRadius * cleanupRadius) {
                        display.remove();
                        removed++;
                    }
                }
            }
        }

        plugin.getLogger().info(
                "Drifter cleanup scanned loaded + forced Stage-3 chunks."
        );

        return removed;
    }

    public void shutdown() {
        for (DrifterInstance instance : new ArrayList<>(getAllInstances())) removeInstance(instance);
        removeTaggedEntities();
    }

    private Location loadCompassTarget(int stage) {
        String base = "story.compass.targets." + stage;
        String worldName = plugin.getConfig().getString(base + ".world");
        if (worldName == null) return null;
        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;
        if (!plugin.getConfig().contains(base + ".x")) return null;
        return new Location(
                world,
                plugin.getConfig().getDouble(base + ".x"),
                plugin.getConfig().getDouble(base + ".y"),
                plugin.getConfig().getDouble(base + ".z")
        );
    }

    private int randomBetween(int minimum, int maximum) {
        if (maximum <= minimum) return minimum;
        return ThreadLocalRandom.current().nextInt(minimum, maximum + 1);
    }

}
