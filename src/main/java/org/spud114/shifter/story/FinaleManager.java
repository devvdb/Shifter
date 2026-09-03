package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.profile.PlayerProfile;
import org.bukkit.profile.PlayerTextures;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class FinaleManager implements Listener {

    private static final double HEROBRINE_MAX_HEALTH =
            1000.0;

    private static final int HEROBRINE_SPAWN_TICK =
            70;

    private static final double LOCKED_FALL_SPEED =
            -0.08;

    private static final double BOSS_VIEW_DISTANCE =
            180.0;

    /*
     * ========================================
     * INCAPACITATION
     * ========================================
     */

    private static final int HEROBRINE_INCAPACITATED_TICKS =
            20 * 12;

    /*
     * ========================================
     * ACTIVE HUNT
     * ========================================
     */

    private static final int HEROBRINE_ACTIVE_HUNT_TICKS =
            20 * 60 * 2;

    private static final double RANGED_ACTIVE_DAMAGE =
            9.0;

    private static final int HUNT_ATTACK_INTERVAL_TICKS =
            20 * 7;

    private static final int HUNT_AIR_ATTACK_DELAY_TICKS =
            10;

    private static final double TELEPORT_ATTACK_DAMAGE =
            5.0;

    private static final double SONIC_ATTACK_DAMAGE =
            5.0;

    private static final double HUNT_TARGET_RADIUS =
            50.0;

    /*
     * ========================================
     * SHIFTER PROTECTION SPHERE
     * ========================================
     */

    private static final double SHIFTER_SPHERE_RADIUS =
            6.0;

    private static final int SPHERE_LIGHTNING_COOLDOWN_TICKS =
            20 * 6;

    /*
     * ========================================
     * TRACKING RINGS
     * ========================================
     */

    private static final double TRACKING_RING_RADIUS =
            3.25;

    private static final int TRACKING_RING_POINTS =
            36;

    /*
     * ========================================
     * HEROBRINE SKIN
     * ========================================
     */

    private static final UUID HEROBRINE_PROFILE_UUID =
            UUID.fromString(
                    "5dd3d1ec-a272-57b7-a545-2edc3d6fcfef"
            );

    private static final String HEROBRINE_SKIN_URL =
            "http://textures.minecraft.net/texture/"
                    +
                    "5ece6c184aa5443cb7235d9a3e6633f9f3f769712d92bcaa1f5c91adbb05a595";

    private final Shifter plugin;

    private final NamespacedKey herobrineKey;

    private final Map<UUID, FinaleState> finales =
            new HashMap<>();

    private final Map<UUID, UUID> bossToOwner =
            new HashMap<>();

    private static class FinaleState {

        private final UUID playerId;

        private final float originalWalkSpeed;

        private int ticks;

        private Mannequin herobrine;

        private double herobrineHealth =
                HEROBRINE_MAX_HEALTH;

        private BossBar bossBar;

        private BossBar incapacitationBar;

        private int incapacitatedUntilTick =
                -1;

        private int activeHuntUntilTick =
                -1;

        private int nextHuntAttackTick =
                -1;

        private int pendingAirAttackTick =
                -1;

        private final Map<UUID, Integer>
                sphereLightningCooldownUntil =
                new HashMap<>();

        private FinaleState(
                UUID playerId,
                float originalWalkSpeed
        ) {

            this.playerId =
                    playerId;

            this.originalWalkSpeed =
                    originalWalkSpeed;
        }
    }

    public FinaleManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.herobrineKey =
                new NamespacedKey(
                        plugin,
                        "herobrine_finale_boss"
                );
    }

    /*
     * ========================================
     * START FINALE
     * ========================================
     */

    public void startFinale(
            Player player,
            float originalWalkSpeed
    ) {

        if (player == null) {
            return;
        }

        cleanup(
                player.getUniqueId(),
                false
        );

        FinaleState state =
                new FinaleState(
                        player.getUniqueId(),
                        originalWalkSpeed
                );

        finales.put(
                player.getUniqueId(),
                state
        );

        player.setWalkSpeed(
                0.0f
        );

        player.setGravity(
                true
        );

        if (player.getGameMode()
                !=
                GameMode.CREATIVE
                &&
                player.getGameMode()
                        !=
                        GameMode.SPECTATOR) {

            player.setFlying(
                    false
            );
        }

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        20 * 60 * 10,
                        0,
                        false,
                        false,
                        true
                )
        );

        player.setVelocity(
                new Vector(
                        0.0,
                        LOCKED_FALL_SPEED,
                        0.0
                )
        );

        player.setFallDistance(
                0
        );
    }

    public boolean isLocked(
            Player player
    ) {

        return player != null
                &&
                finales.containsKey(
                        player.getUniqueId()
                );
    }

    /*
     * ========================================
     * MAIN TICK
     * ========================================
     */

    public void tick() {

        UUID[] ids =
                finales.keySet()
                        .toArray(
                                new UUID[0]
                        );

        for (UUID id :
                ids) {

            FinaleState state =
                    finales.get(
                            id
                    );

            if (state == null) {
                continue;
            }

            Player player =
                    Bukkit.getPlayer(
                            state.playerId
                    );

            if (player == null
                    ||
                    !player.isOnline()) {

                cleanup(
                        id,
                        false
                );

                continue;
            }

            state.ticks++;

            lockPlayer(
                    player
            );

            if (state.ticks % 2 == 0) {

                renderTrackingRings(
                        player,
                        state.ticks
                );
            }

            updateIncapacitationState(
                    state
            );

            enforceShifterSphere(
                    player,
                    state
            );

            tickActiveHunt(
                    player,
                    state
            );

            runTextSequence(
                    player,
                    state
            );

            if (state.ticks
                    ==
                    HEROBRINE_SPAWN_TICK) {

                spawnHerobrine(
                        player,
                        state
                );
            }

            updateBossBarViewers(
                    state
            );
        }
    }

    /*
     * ========================================
     * LOCK FORMER SHIFTER
     * ========================================
     */

    private void lockPlayer(
            Player player
    ) {

        player.setWalkSpeed(
                0.0f
        );

        Vector velocity =
                player.getVelocity();

        velocity.setX(
                0.0
        );

        velocity.setZ(
                0.0
        );

        if (!player.isOnGround()) {

            velocity.setY(
                    LOCKED_FALL_SPEED
            );
        }

        player.setVelocity(
                velocity
        );

        player.setFallDistance(
                0
        );
    }

    /*
     * ========================================
     * STORY TEXT
     * ========================================
     */

    private void runTextSequence(
            Player player,
            FinaleState state
    ) {

        if (state.ticks == 10) {

            player.sendTitle(
                    ChatColor.DARK_RED
                            +
                            ""
                            +
                            ChatColor.MAGIC
                            +
                            "XXXXXXXXXXXX",
                    "",
                    0,
                    18,
                    2
            );

            player.playSound(
                    player.getLocation(),
                    Sound.AMBIENT_CAVE,
                    2.0f,
                    0.5f
            );
        }

        if (state.ticks == 32) {

            player.sendTitle(
                    ChatColor.RED
                            +
                            ""
                            +
                            ChatColor.MAGIC
                            +
                            "HEROBRINE",
                    ChatColor.DARK_GRAY
                            +
                            ""
                            +
                            ChatColor.MAGIC
                            +
                            "XXXXXXXX",
                    0,
                    18,
                    2
            );
        }

        if (state.ticks == 54) {

            player.sendTitle(
                    ChatColor.DARK_RED
                            +
                            ""
                            +
                            ChatColor.BOLD
                            +
                            "HEROBRINE",
                    ChatColor.GRAY
                            +
                            "The final fight begins.",
                    2,
                    35,
                    5
            );

            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WITHER_SPAWN,
                    4.0f,
                    0.6f
            );
        }
    }

    /*
     * ========================================
     * SPAWN HEROBRINE
     * ========================================
     */

    private void spawnHerobrine(
            Player lockedPlayer,
            FinaleState state
    ) {

        Location playerLocation =
                lockedPlayer.getLocation();

        World world =
                playerLocation.getWorld();

        Vector forward =
                playerLocation.getDirection();

        forward.setY(
                0
        );

        if (forward.lengthSquared()
                <
                0.0001) {

            forward =
                    new Vector(
                            0,
                            0,
                            1
                    );

        } else {

            forward.normalize();
        }

        Location spawn =
                playerLocation.clone()
                        .add(
                                forward.multiply(
                                        12.0
                                )
                        );

        int groundY =
                world.getHighestBlockAt(
                        spawn.getBlockX(),
                        spawn.getBlockZ()
                ).getY()
                        +
                        1;

        spawn.setY(
                groundY
        );

        Entity entity =
                world.spawnEntity(
                        spawn,
                        EntityType.MANNEQUIN
                );

        if (!(entity
                instanceof Mannequin mannequin)) {

            entity.remove();

            plugin.getLogger()
                    .warning(
                            "Could not create Herobrine mannequin."
                    );

            completeFinale(
                    state
            );

            return;
        }

        mannequin.setDescription(
                "Herobrine"
        );

        mannequin.setHideDescription(
                false
        );

        mannequin.setCustomName(
                ChatColor.DARK_RED
                        +
                        ""
                        +
                        ChatColor.BOLD
                        +
                        "Herobrine"
        );

        mannequin.setCustomNameVisible(
                true
        );

        mannequin.setGlowing(
                true
        );

        mannequin.setImmovable(
                true
        );

        applyHerobrineSkin(
                mannequin
        );

        mannequin.getPersistentDataContainer()
                .set(
                        herobrineKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        if (mannequin.getEquipment()
                !=
                null) {

            mannequin.getEquipment()
                    .setItemInMainHand(
                            new ItemStack(
                                    Material.NETHERITE_SWORD
                            )
                    );
        }

        state.herobrine =
                mannequin;

        bossToOwner.put(
                mannequin.getUniqueId(),
                state.playerId
        );

        BossBar bar =
                Bukkit.createBossBar(
                        "HEROBRINE — PROTECTED",
                        BarColor.RED,
                        BarStyle.SOLID
                );

        bar.setProgress(
                1.0
        );

        bar.setVisible(
                true
        );

        state.bossBar =
                bar;

        world.strikeLightningEffect(
                spawn
        );

        world.spawnParticle(
                Particle.SOUL_FIRE_FLAME,
                spawn.clone()
                        .add(
                                0,
                                1,
                                0
                        ),
                80,
                1.5,
                2.5,
                1.5,
                0.05
        );
    }

    /*
     * ========================================
     * MELEE DAMAGE
     * ========================================
     */

    @EventHandler(
            ignoreCancelled = true
    )
    public void onHerobrineDamage(
            EntityDamageByEntityEvent event
    ) {

        UUID ownerId =
                bossToOwner.get(
                        event.getEntity()
                                .getUniqueId()
                );

        if (ownerId == null) {
            return;
        }

        FinaleState state =
                finales.get(
                        ownerId
                );

        if (state == null
                ||
                state.herobrine == null
                ||
                !state.herobrine
                        .getUniqueId()
                        .equals(
                                event.getEntity()
                                        .getUniqueId()
                        )) {

            return;
        }

        /*
         * Never allow the mannequin to enter its
         * normal Minecraft death lifecycle.
         */
        event.setCancelled(
                true
        );

        if (!(event.getDamager()
                instanceof Player attacker)) {

            return;
        }

        ShifterStoryManager storyManager =
                plugin.getStoryManager();

        if (storyManager.isStoryMaster(
                attacker
        )) {

            return;
        }

        /*
         * ========================================
         * IMPORTANT FIX
         * ========================================
         *
         * The previous code explicitly prevented the
         * SNIPER from using melee weapons.
         *
         * That is why your screenshot spammed:
         *
         * "Use the Sniper Disruptor..."
         *
         * Now ANY non-Story-Master player can use an
         * axe or mace during incapacitation.
         */
        if (!isIncapacitated(
                state
        )) {

            if (isActiveHunt(
                    state
            )) {

                attacker.sendMessage(
                        ChatColor.RED
                                +
                                "Axes and maces only work while Herobrine is incapacitated. "
                                +
                                "Use a bow or crossbow during the active hunt."
                );

            } else {

                attacker.sendMessage(
                        ChatColor.RED
                                +
                                "Herobrine is protected. "
                                +
                                "The Sniper must incapacitate him first."
                );
            }

            return;
        }

        ItemStack weapon =
                attacker.getInventory()
                        .getItemInMainHand();

        double damage =
                getMeleeDamage(
                        weapon.getType()
                );

        if (damage <= 0.0) {

            attacker.sendMessage(
                    ChatColor.RED
                            +
                            "Only axes and maces can hurt an incapacitated Herobrine."
            );

            return;
        }

        damageHerobrine(
                state,
                damage
        );

        Location location =
                state.herobrine
                        .getLocation();

        location.getWorld()
                .spawnParticle(
                        Particle.DAMAGE_INDICATOR,
                        location.clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        8,
                        0.5,
                        0.8,
                        0.5,
                        0.05
                );

        location.getWorld()
                .playSound(
                        location,
                        Sound.ENTITY_PLAYER_ATTACK_CRIT,
                        2.0f,
                        0.8f
                );
    }

    /*
     * ========================================
     * ACTIVE-HUNT PROJECTILE DAMAGE
     * ========================================
     */

    @EventHandler(
            ignoreCancelled = true
    )
    public void onHerobrineProjectileHit(
            ProjectileHitEvent event
    ) {

        if (event.getHitEntity()
                ==
                null) {

            return;
        }

        UUID ownerId =
                bossToOwner.get(
                        event.getHitEntity()
                                .getUniqueId()
                );

        if (ownerId == null) {
            return;
        }

        FinaleState state =
                finales.get(
                        ownerId
                );

        if (state == null
                ||
                !isActiveHunt(
                        state
                )) {

            return;
        }

        if (!(event.getEntity()
                instanceof AbstractArrow arrow)) {

            return;
        }

        if (!(arrow.getShooter()
                instanceof Player shooter)) {

            return;
        }

        /*
         * Regular bow/crossbow hit during the
         * 2-minute hunt = exactly 9 HP.
         */
        damageHerobrine(
                state,
                RANGED_ACTIVE_DAMAGE
        );

        Location hit =
                state.herobrine
                        .getLocation()
                        .clone()
                        .add(
                                0,
                                1,
                                0
                        );

        hit.getWorld()
                .spawnParticle(
                        Particle.CRIT,
                        hit,
                        12,
                        0.5,
                        0.8,
                        0.5,
                        0.05
                );

        shooter.sendMessage(
                ChatColor.GRAY
                        +
                        "Herobrine -9 HP"
        );

        arrow.remove();
    }

    private void damageHerobrine(
            FinaleState state,
            double damage
    ) {

        state.herobrineHealth =
                Math.max(
                        0.0,
                        state.herobrineHealth
                                -
                                damage
                );

        updateHealthProgress(
                state
        );

        if (state.herobrineHealth
                <=
                0.0) {

            completeFinale(
                    state
            );
        }
    }

    private double getMeleeDamage(
            Material material
    ) {

        return switch (material) {

            case WOODEN_AXE ->
                    3.0;

            case GOLDEN_AXE ->
                    3.5;

            case STONE_AXE ->
                    4.0;

            case IRON_AXE ->
                    5.0;

            case DIAMOND_AXE ->
                    6.0;

            case NETHERITE_AXE ->
                    7.0;

            case MACE ->
                    9.0;

            default ->
                    0.0;
        };
    }

    /*
     * ========================================
     * SNIPER LASER
     * ========================================
     */

    public boolean isHerobrine(
            Entity entity
    ) {

        return entity != null
                &&
                bossToOwner.containsKey(
                        entity.getUniqueId()
                );
    }

    public boolean incapacitateHerobrine(
            Player sniper,
            Entity entity
    ) {

        if (sniper == null
                ||
                entity == null
                ||
                !plugin.getStoryManager()
                        .isSniper(
                                sniper
                        )) {

            return false;
        }

        UUID ownerId =
                bossToOwner.get(
                        entity.getUniqueId()
                );

        if (ownerId == null) {
            return false;
        }

        FinaleState state =
                finales.get(
                        ownerId
                );

        if (state == null
                ||
                state.herobrine == null
                ||
                state.herobrine.isDead()) {

            return false;
        }

        if (isIncapacitated(
                state
        )) {

            sniper.sendMessage(
                    ChatColor.YELLOW
                            +
                            "Herobrine is already incapacitated."
            );

            return false;
        }

        if (isActiveHunt(
                state
        )) {

            sniper.sendMessage(
                    ChatColor.RED
                            +
                            "Herobrine is already in his active hunt."
            );

            return false;
        }

        state.incapacitatedUntilTick =
                state.ticks
                        +
                        HEROBRINE_INCAPACITATED_TICKS;

        state.activeHuntUntilTick =
                -1;

        state.nextHuntAttackTick =
                -1;

        state.pendingAirAttackTick =
                -1;

        createIncapacitationBar(
                state
        );

        Location hit =
                state.herobrine
                        .getLocation()
                        .clone()
                        .add(
                                0,
                                1,
                                0
                        );

        hit.getWorld()
                .spawnParticle(
                        Particle.ELECTRIC_SPARK,
                        hit,
                        90,
                        1.0,
                        1.5,
                        1.0,
                        0.20
                );

        hit.getWorld()
                .spawnParticle(
                        Particle.END_ROD,
                        hit,
                        35,
                        0.7,
                        1.1,
                        0.7,
                        0.05
                );

        hit.getWorld()
                .playSound(
                        hit,
                        Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE,
                        5.0f,
                        1.6f
                );

        Bukkit.broadcastMessage(
                ChatColor.AQUA
                        +
                        sniper.getName()
                        +
                        ChatColor.WHITE
                        +
                        " incapacitated "
                        +
                        ChatColor.DARK_RED
                        +
                        "Herobrine"
                        +
                        ChatColor.WHITE
                        +
                        "! Strike now!"
        );

        return true;
    }

    /*
     * ========================================
     * STATE
     * ========================================
     */

    private boolean isIncapacitated(
            FinaleState state
    ) {

        return state != null
                &&
                state.incapacitatedUntilTick
                        >
                        0
                &&
                state.ticks
                        <
                        state.incapacitatedUntilTick;
    }

    private boolean isActiveHunt(
            FinaleState state
    ) {

        return state != null
                &&
                state.activeHuntUntilTick
                        >
                        0
                &&
                state.ticks
                        <
                        state.activeHuntUntilTick;
    }

    private void updateIncapacitationState(
            FinaleState state
    ) {

        if (state.herobrine == null
                ||
                state.bossBar == null) {

            return;
        }

        if (isIncapacitated(
                state
        )) {

            state.bossBar.setTitle(
                    "HEROBRINE — INCAPACITATED"
            );

            state.bossBar.setColor(
                    BarColor.YELLOW
            );

            updateIncapacitationBar(
                    state
            );

            if (state.ticks % 4 == 0) {

                Location center =
                        state.herobrine
                                .getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                );

                center.getWorld()
                        .spawnParticle(
                                Particle.ELECTRIC_SPARK,
                                center,
                                18,
                                0.8,
                                1.2,
                                0.8,
                                0.10
                        );
            }

            return;
        }

        /*
         * Incapacitation expires:
         * immediately begin the two-minute hunt.
         */
        if (state.incapacitatedUntilTick > 0
                &&
                state.activeHuntUntilTick < 0) {

            removeIncapacitationBar(
                    state
            );

            state.activeHuntUntilTick =
                    state.ticks
                            +
                            HEROBRINE_ACTIVE_HUNT_TICKS;

            state.nextHuntAttackTick =
                    state.ticks
                            +
                            20;

            Bukkit.broadcastMessage(
                    ChatColor.DARK_RED
                            +
                            "Herobrine recovers and begins hunting."
            );
        }

        /*
         * Two-minute hunt ended.
         */
        if (state.activeHuntUntilTick > 0
                &&
                state.ticks
                        >=
                        state.activeHuntUntilTick) {

            state.activeHuntUntilTick =
                    -1;

            state.incapacitatedUntilTick =
                    -1;

            state.nextHuntAttackTick =
                    -1;

            state.pendingAirAttackTick =
                    -1;

            Bukkit.broadcastMessage(
                    ChatColor.RED
                            +
                            "Herobrine's protection reforms. "
                            +
                            "The Sniper must strike again."
            );
        }

        state.bossBar.setTitle(
                isActiveHunt(
                        state
                )
                        ?
                        "HEROBRINE — HUNTING"
                        :
                        "HEROBRINE — PROTECTED"
        );

        state.bossBar.setColor(
                BarColor.RED
        );
    }

    /*
     * ========================================
     * INCAPACITATION BAR
     * ========================================
     */

    private void createIncapacitationBar(
            FinaleState state
    ) {

        removeIncapacitationBar(
                state
        );

        BossBar bar =
                Bukkit.createBossBar(
                        "INCAPACITATED — 12.0s",
                        BarColor.YELLOW,
                        BarStyle.SOLID
                );

        bar.setProgress(
                1.0
        );

        bar.setVisible(
                true
        );

        state.incapacitationBar =
                bar;
    }

    private void updateIncapacitationBar(
            FinaleState state
    ) {

        BossBar bar =
                state.incapacitationBar;

        if (bar == null) {

            createIncapacitationBar(
                    state
            );

            bar =
                    state.incapacitationBar;
        }

        int remainingTicks =
                Math.max(
                        0,
                        state.incapacitatedUntilTick
                                -
                                state.ticks
                );

        double seconds =
                remainingTicks
                        /
                        20.0;

        bar.setTitle(
                String.format(
                        "INCAPACITATED — %.1fs",
                        seconds
                )
        );

        bar.setProgress(
                Math.max(
                        0.0,
                        Math.min(
                                1.0,
                                remainingTicks
                                        /
                                        (double)
                                                HEROBRINE_INCAPACITATED_TICKS
                        )
                )
        );

        Location center =
                state.herobrine
                        .getLocation();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    ==
                    center.getWorld()
                    &&
                    player.getLocation()
                            .distanceSquared(
                                    center
                            )
                            <=
                            BOSS_VIEW_DISTANCE
                                    *
                                    BOSS_VIEW_DISTANCE) {

                bar.addPlayer(
                        player
                );

            } else {

                bar.removePlayer(
                        player
                );
            }
        }
    }

    private void removeIncapacitationBar(
            FinaleState state
    ) {

        if (state.incapacitationBar
                ==
                null) {

            return;
        }

        state.incapacitationBar
                .removeAll();

        state.incapacitationBar
                .setVisible(
                        false
                );

        state.incapacitationBar =
                null;
    }

    private void updateHealthProgress(
            FinaleState state
    ) {

        if (state.bossBar == null) {
            return;
        }

        state.bossBar.setProgress(
                Math.max(
                        0.0,
                        Math.min(
                                1.0,
                                state.herobrineHealth
                                        /
                                        HEROBRINE_MAX_HEALTH
                        )
                )
        );
    }

    /*
     * ========================================
     * SKIN
     * ========================================
     */

    private void applyHerobrineSkin(
            Mannequin mannequin
    ) {

        try {

            PlayerProfile profile =
                    Bukkit.createPlayerProfile(
                            HEROBRINE_PROFILE_UUID,
                            "Herobrine"
                    );

            PlayerTextures textures =
                    profile.getTextures();

            textures.setSkin(
                    URI.create(
                            HEROBRINE_SKIN_URL
                    ).toURL(),
                    PlayerTextures.SkinModel.CLASSIC
            );

            profile.setTextures(
                    textures
            );

            mannequin.setPlayerProfile(
                    profile
            );

        } catch (Exception exception) {

            plugin.getLogger()
                    .warning(
                            "Could not apply Herobrine skin: "
                                    +
                                    exception.getMessage()
                    );
        }
    }

    /*
     * ========================================
     * SHIFTER TRACKING RINGS
     * ========================================
     */

    private void renderTrackingRings(
            Player player,
            int tick
    ) {

        Location center =
                player.getLocation()
                        .clone()
                        .add(
                                0,
                                1.0,
                                0
                        );

        World world =
                center.getWorld();

        double phase =
                tick
                        *
                        0.22;

        for (int i = 0;
             i < TRACKING_RING_POINTS;
             i++) {

            double angle =
                    Math.PI
                            *
                            2.0
                            *
                            i
                            /
                            TRACKING_RING_POINTS
                            +
                            phase;

            double c =
                    Math.cos(
                            angle
                    );

            double s =
                    Math.sin(
                            angle
                    );

            /*
             * North/south-facing ring.
             */
            world.spawnParticle(
                    Particle.END_ROD,
                    center.getX()
                            +
                            TRACKING_RING_RADIUS
                                    *
                                    c,
                    center.getY()
                            +
                            TRACKING_RING_RADIUS
                                    *
                                    s,
                    center.getZ(),
                    1,
                    0,
                    0,
                    0,
                    0
            );

            /*
             * East/west-facing ring.
             */
            world.spawnParticle(
                    Particle.END_ROD,
                    center.getX(),
                    center.getY()
                            +
                            TRACKING_RING_RADIUS
                                    *
                                    s,
                    center.getZ()
                            +
                            TRACKING_RING_RADIUS
                                    *
                                    c,
                    1,
                    0,
                    0,
                    0,
                    0
            );
        }

        double tracer =
                phase
                        *
                        1.8;

        double tc =
                Math.cos(
                        tracer
                );

        double ts =
                Math.sin(
                        tracer
                );

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                center.getX()
                        +
                        TRACKING_RING_RADIUS
                                *
                                tc,
                center.getY()
                        +
                        TRACKING_RING_RADIUS
                                *
                                ts,
                center.getZ(),
                5,
                0.08,
                0.08,
                0.08,
                0.02
        );

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                center.getX(),
                center.getY()
                        +
                        TRACKING_RING_RADIUS
                                *
                                ts,
                center.getZ()
                        +
                        TRACKING_RING_RADIUS
                                *
                                tc,
                5,
                0.08,
                0.08,
                0.08,
                0.02
        );

        if (tick % 4 == 0) {

            renderBarrierSphere(
                    center
            );
        }
    }

    private void renderBarrierSphere(
            Location center
    ) {

        World world =
                center.getWorld();

        double[] latitudes = {
                -Math.PI / 6.0,
                0.0,
                Math.PI / 6.0
        };

        for (double latitude :
                latitudes) {

            double horizontalRadius =
                    SHIFTER_SPHERE_RADIUS
                            *
                            Math.cos(
                                    latitude
                            );

            double y =
                    center.getY()
                            +
                            SHIFTER_SPHERE_RADIUS
                                    *
                                    Math.sin(
                                            latitude
                                    );

            for (int i = 0;
                 i < 24;
                 i++) {

                double angle =
                        Math.PI
                                *
                                2.0
                                *
                                i
                                /
                                24.0;

                world.spawnParticle(
                        Particle.ELECTRIC_SPARK,
                        center.getX()
                                +
                                Math.cos(
                                        angle
                                )
                                        *
                                        horizontalRadius,
                        y,
                        center.getZ()
                                +
                                Math.sin(
                                        angle
                                )
                                        *
                                        horizontalRadius,
                        1,
                        0,
                        0,
                        0,
                        0
                );
            }
        }
    }

    /*
     * ========================================
     * NO-ENTRY SHIFTER SPHERE
     * ========================================
     */

    private void enforceShifterSphere(
            Player lockedPlayer,
            FinaleState state
    ) {

        Location center =
                lockedPlayer.getLocation()
                        .clone()
                        .add(
                                0,
                                1.0,
                                0
                        );

        World world =
                center.getWorld();

        double radiusSquared =
                SHIFTER_SPHERE_RADIUS
                        *
                        SHIFTER_SPHERE_RADIUS;

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getUniqueId()
                    .equals(
                            lockedPlayer.getUniqueId()
                    )) {

                continue;
            }

            if (player.getWorld()
                    !=
                    world) {

                continue;
            }

            Location location =
                    player.getLocation();

            if (location.distanceSquared(
                    center
            )
                    >
                    radiusSquared) {

                continue;
            }

            Vector outward =
                    location.toVector()
                            .subtract(
                                    center.toVector()
                            );

            outward.setY(
                    0
            );

            if (outward.lengthSquared()
                    <
                    0.0001) {

                outward =
                        new Vector(
                                1,
                                0,
                                0
                        );

            } else {

                outward.normalize();
            }

            Location boundary =
                    center.clone()
                            .add(
                                    outward.clone()
                                            .multiply(
                                                    SHIFTER_SPHERE_RADIUS
                                                            +
                                                            1.0
                                            )
                            );

            boundary.setY(
                    player.getLocation()
                            .getY()
            );

            boundary.setYaw(
                    player.getLocation()
                            .getYaw()
            );

            boundary.setPitch(
                    player.getLocation()
                            .getPitch()
            );

            player.teleport(
                    boundary
            );

            player.setVelocity(
                    outward.clone()
                            .multiply(
                                    1.2
                            )
                            .setY(
                                    0.35
                            )
            );

            int cooldownUntil =
                    state.sphereLightningCooldownUntil
                            .getOrDefault(
                                    player.getUniqueId(),
                                    -1
                            );

            if (state.ticks
                    <
                    cooldownUntil) {

                continue;
            }

            state.sphereLightningCooldownUntil
                    .put(
                            player.getUniqueId(),
                            state.ticks
                                    +
                                    SPHERE_LIGHTNING_COOLDOWN_TICKS
                    );

            strikeSphereBurst(
                    player
            );
        }
    }

    private void strikeSphereBurst(
            Player player
    ) {

        for (int i = 0;
             i < 3;
             i++) {

            long delay =
                    i
                            *
                            4L;

            Bukkit.getScheduler()
                    .runTaskLater(
                            plugin,
                            () -> {

                                if (player.isOnline()) {

                                    player.getWorld()
                                            .strikeLightningEffect(
                                                    player.getLocation()
                                            );
                                }
                            },
                            delay
                    );
        }
    }

    /*
     * ========================================
     * HEROBRINE ACTIVE HUNT
     * ========================================
     */

    private void tickActiveHunt(
            Player lockedPlayer,
            FinaleState state
    ) {

        if (!isActiveHunt(
                state
        )
                ||
                state.herobrine == null
                ||
                state.herobrine.isDead()) {

            return;
        }

        if (state.pendingAirAttackTick > 0
                &&
                state.ticks
                        >=
                        state.pendingAirAttackTick) {

            state.pendingAirAttackTick =
                    -1;

            performAirAttack(
                    state
            );
        }

        if (state.nextHuntAttackTick < 0
                ||
                state.ticks
                        <
                        state.nextHuntAttackTick) {

            return;
        }

        state.nextHuntAttackTick =
                state.ticks
                        +
                        HUNT_ATTACK_INTERVAL_TICKS;

        Player target =
                chooseHuntTarget(
                        lockedPlayer
                );

        if (target == null) {
            return;
        }

        teleportToTargetAndStrike(
                state,
                target
        );

        state.pendingAirAttackTick =
                state.ticks
                        +
                        HUNT_AIR_ATTACK_DELAY_TICKS;
    }

    private Player chooseHuntTarget(
            Player lockedPlayer
    ) {

        Location origin =
                lockedPlayer.getLocation();

        List<Player> candidates =
                new ArrayList<>();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    origin.getWorld()) {

                continue;
            }

            if (plugin.getStoryManager()
                    .isStoryMaster(
                            player
                    )) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            origin
                    )
                    >
                    HUNT_TARGET_RADIUS
                            *
                            HUNT_TARGET_RADIUS) {

                continue;
            }

            candidates.add(
                    player
            );
        }

        if (candidates.isEmpty()) {
            return null;
        }

        return candidates.get(
                ThreadLocalRandom
                        .current()
                        .nextInt(
                                candidates.size()
                        )
        );
    }

    private void teleportToTargetAndStrike(
            FinaleState state,
            Player target
    ) {

        Location targetLocation =
                target.getLocation()
                        .clone();

        double angle =
                ThreadLocalRandom
                        .current()
                        .nextDouble(
                                0.0,
                                Math.PI
                                        *
                                        2.0
                        );

        double distance =
                ThreadLocalRandom
                        .current()
                        .nextDouble(
                                2.0,
                                5.0
                        );

        Location destination =
                targetLocation.clone()
                        .add(
                                Math.cos(
                                        angle
                                )
                                        *
                                        distance,
                                0,
                                Math.sin(
                                        angle
                                )
                                        *
                                        distance
                        );

        state.herobrine.teleport(
                destination
        );

        destination.getWorld()
                .spawnParticle(
                        Particle.PORTAL,
                        destination.clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        70,
                        1.0,
                        1.5,
                        1.0,
                        0.4
                );

        destination.getWorld()
                .playSound(
                        destination,
                        Sound.ENTITY_ENDERMAN_TELEPORT,
                        3.0f,
                        0.7f
                );

        if (target.isOnline()
                &&
                !target.isDead()) {

            plugin.getStoryLifeManager()
                    .markHerobrineDamage(
                            target
                    );

            target.damage(
                    TELEPORT_ATTACK_DAMAGE
            );
        }
    }

    /*
     * ========================================
     * SONIC ATTACK
     * ========================================
     */

    private void performAirAttack(
            FinaleState state
    ) {

        Location air =
                state.herobrine
                        .getLocation()
                        .clone()
                        .add(
                                0,
                                8.0,
                                0
                        );

        state.herobrine.teleport(
                air
        );

        World world =
                air.getWorld();

        world.playSound(
                air,
                Sound.ENTITY_WARDEN_SONIC_BOOM,
                5.0f,
                0.8f
        );

        Location beamStart =
                air.clone()
                        .add(
                                0,
                                1.0,
                                0
                        );

        /*
         * ========================================
         * 4 FIXED BEAMS
         * ========================================
         *
         * These are now pointed downward.
         *
         * Herobrine is approximately 8 blocks above
         * where he was standing, so purely horizontal
         * beams usually passed above everybody.
         */
        Vector[] fixedDirections = {
                new Vector(
                        1.0,
                        -0.45,
                        0.0
                ),
                new Vector(
                        -1.0,
                        -0.45,
                        0.0
                ),
                new Vector(
                        0.0,
                        -0.45,
                        1.0
                ),
                new Vector(
                        0.0,
                        -0.45,
                        -1.0
                )
        };

        for (Vector direction :
                fixedDirections) {

            fireSonicBeam(
                    beamStart,
                    direction,
                    26.0
            );
        }

        /*
         * ========================================
         * 3 TARGETED BEAMS
         * ========================================
         *
         * Players must be within 20 blocks.
         *
         * 3+ players:
         *   1 beam each to 3 random players.
         *
         * 2 players:
         *   beams alternate between them.
         *
         * 1 player:
         *   all 3 target the same player.
         *
         * IMPORTANT:
         * Your written breakdown is:
         *
         *     4 fixed + 3 targeted = 7 beams.
         *
         * So this code implements 7.
         */
        List<Player> targets =
                getSonicTargets(
                        air,
                        20.0
                );

        for (int beam = 0;
             beam < 3
                     &&
                     !targets.isEmpty();
             beam++) {

            Player target =
                    targets.get(
                            beam
                                    %
                                    targets.size()
                    );

            Location targetPoint =
                    target.getLocation()
                            .clone()
                            .add(
                                    0,
                                    1.0,
                                    0
                            );

            Vector direction =
                    targetPoint.toVector()
                            .subtract(
                                    beamStart.toVector()
                            );

            double distance =
                    direction.length();

            if (distance
                    <
                    0.001) {

                continue;
            }

            fireSonicBeam(
                    beamStart,
                    direction,
                    Math.min(
                            26.0,
                            distance
                                    +
                                    1.5
                    )
            );
        }

        /*
         * ========================================
         * LIGHTNING RING
         * ========================================
         */

        for (int i = 0;
             i < 16;
             i++) {

            double angle =
                    Math.PI
                            *
                            2.0
                            *
                            i
                            /
                            16.0;

            double x =
                    air.getX()
                            +
                            Math.cos(
                                    angle
                            )
                                    *
                                    20.0;

            double z =
                    air.getZ()
                            +
                            Math.sin(
                                    angle
                            )
                                    *
                                    20.0;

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

            world.strikeLightningEffect(
                    new Location(
                            world,
                            x,
                            y,
                            z
                    )
            );
        }
    }

    private List<Player> getSonicTargets(
            Location center,
            double radius
    ) {

        List<Player> targets =
                new ArrayList<>();

        double radiusSquared =
                radius
                        *
                        radius;

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            if (plugin.getStoryManager()
                    .isStoryMaster(
                            player
                    )) {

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

            targets.add(
                    player
            );
        }

        Collections.shuffle(
                targets
        );

        if (targets.size()
                >
                3) {

            return new ArrayList<>(
                    targets.subList(
                            0,
                            3
                    )
            );
        }

        return targets;
    }

    private void fireSonicBeam(
            Location start,
            Vector direction,
            double maximumDistance
    ) {

        World world =
                start.getWorld();

        if (direction.lengthSquared()
                <
                0.0001) {

            return;
        }

        Vector normalized =
                direction.clone()
                        .normalize();

        /*
         * Stop the beam at terrain instead of
         * rendering it through mountains.
         */
        RayTraceResult blockHit =
                world.rayTraceBlocks(
                        start,
                        normalized,
                        maximumDistance,
                        FluidCollisionMode.NEVER,
                        true
                );

        double beamLength =
                maximumDistance;

        if (blockHit != null
                &&
                blockHit.getHitPosition()
                        !=
                        null) {

            beamLength =
                    Math.min(
                            beamLength,
                            blockHit.getHitPosition()
                                    .distance(
                                            start.toVector()
                                    )
                    );
        }

        /*
         * Visible Warden-style sonic line.
         */
        for (double d = 0.0;
             d <= beamLength;
             d += 1.25) {

            Location point =
                    start.clone()
                            .add(
                                    normalized.clone()
                                            .multiply(
                                                    d
                                            )
                            );

            world.spawnParticle(
                    Particle.SONIC_BOOM,
                    point,
                    1,
                    0,
                    0,
                    0,
                    0
            );
        }

        /*
         * Manual beam collision.
         */
        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    world
                    ||
                    plugin.getStoryManager()
                            .isStoryMaster(
                                    player
                            )) {

                continue;
            }

            Vector playerCenter =
                    player.getLocation()
                            .clone()
                            .add(
                                    0,
                                    1.0,
                                    0
                            )
                            .toVector();

            Vector relative =
                    playerCenter.clone()
                            .subtract(
                                    start.toVector()
                            );

            double projected =
                    relative.dot(
                            normalized
                    );

            if (projected < 0.0
                    ||
                    projected > beamLength) {

                continue;
            }

            Vector closest =
                    start.toVector()
                            .add(
                                    normalized.clone()
                                            .multiply(
                                                    projected
                                            )
                            );

            /*
             * Roughly 1.8-block radius around the beam.
             */
            if (playerCenter.distanceSquared(
                    closest
            )
                    <=
                    3.24) {

                plugin.getStoryLifeManager()
                        .markHerobrineDamage(
                                player
                        );

                player.damage(
                        SONIC_ATTACK_DAMAGE
                );
            }
        }
    }

    /*
     * ========================================
     * BOSS BAR VIEWERS
     * ========================================
     */

    private void updateBossBarViewers(
            FinaleState state
    ) {

        if (state.bossBar == null
                ||
                state.herobrine == null
                ||
                state.herobrine.isDead()) {

            return;
        }

        Location center =
                state.herobrine
                        .getLocation();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    !=
                    center.getWorld()) {

                state.bossBar.removePlayer(
                        player
                );

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            center
                    )
                    <=
                    BOSS_VIEW_DISTANCE
                            *
                            BOSS_VIEW_DISTANCE) {

                state.bossBar.addPlayer(
                        player
                );

            } else {

                state.bossBar.removePlayer(
                        player
                );
            }
        }
    }

    /*
     * ========================================
     * HEROBRINE DEATH
     * ========================================
     */

    private void completeFinale(
            FinaleState state
    ) {

        Player lockedPlayer =
                Bukkit.getPlayer(
                        state.playerId
                );

        if (state.herobrine != null
                &&
                !state.herobrine.isDead()) {

            Location death =
                    state.herobrine
                            .getLocation();

            death.getWorld()
                    .spawnParticle(
                            Particle.EXPLOSION_EMITTER,
                            death,
                            22,
                            5.0,
                            5.0,
                            5.0,
                            0
                    );

            death.getWorld()
                    .spawnParticle(
                            Particle.EXPLOSION,
                            death,
                            90,
                            8.0,
                            6.0,
                            8.0,
                            0.15
                    );

            death.getWorld()
                    .playSound(
                            death,
                            Sound.ENTITY_WITHER_DEATH,
                            10.0f,
                            0.8f
                    );

            spawnFinalBlockBurst(
                    death
            );

            knockbackEveryoneFromFinalExplosion(
                    death
            );

            /*
             * Never setHealth(0) on the Mannequin.
             */
            state.herobrine.remove();
        }

        removeIncapacitationBar(
                state
        );

        if (state.bossBar != null) {

            state.bossBar.removeAll();

            state.bossBar.setVisible(
                    false
            );
        }

        if (state.herobrine != null) {

            bossToOwner.remove(
                    state.herobrine
                            .getUniqueId()
            );
        }

        finales.remove(
                state.playerId
        );

        if (lockedPlayer == null
                ||
                !lockedPlayer.isOnline()) {

            return;
        }

        lockedPlayer.removePotionEffect(
                PotionEffectType.SLOW_FALLING
        );

        lockedPlayer.setGravity(
                true
        );

        lockedPlayer.setWalkSpeed(
                state.originalWalkSpeed
        );

        lockedPlayer.setFallDistance(
                0
        );

        lockedPlayer.sendTitle(
                ChatColor.WHITE
                        +
                        ""
                        +
                        ChatColor.BOLD
                        +
                        "HEROBRINE DEFEATED",
                ChatColor.GRAY
                        +
                        "You can move again.",
                5,
                50,
                10
        );
    }

    private void spawnFinalBlockBurst(
            Location center
    ) {

        World world =
                center.getWorld();

        int spawned =
                0;

        /*
         * These are visual copies.
         *
         * We sample the nearby terrain but DO NOT
         * actually remove those blocks.
         */
        for (int x = -4;
             x <= 4
                     &&
                     spawned < 45;
             x++) {

            for (int z = -4;
                 z <= 4
                         &&
                         spawned < 45;
                 z++) {

                int groundY =
                        world.getHighestBlockAt(
                                center.getBlockX()
                                        +
                                        x,
                                center.getBlockZ()
                                        +
                                        z
                        ).getY();

                Block source =
                        world.getBlockAt(
                                center.getBlockX()
                                        +
                                        x,
                                groundY,
                                center.getBlockZ()
                                        +
                                        z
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
                                                        -2.0,
                                                        2.0
                                                ),
                                        ThreadLocalRandom
                                                .current()
                                                .nextDouble(
                                                        -1.0,
                                                        3.0
                                                ),
                                        ThreadLocalRandom
                                                .current()
                                                .nextDouble(
                                                        -2.0,
                                                        2.0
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

                Vector outward =
                        spawn.toVector()
                                .subtract(
                                        center.toVector()
                                );

                if (outward.lengthSquared()
                        <
                        0.0001) {

                    outward =
                            new Vector(
                                    1,
                                    0,
                                    0
                            );
                }

                outward.normalize()
                        .multiply(
                                ThreadLocalRandom
                                        .current()
                                        .nextDouble(
                                                1.2,
                                                2.5
                                        )
                        );

                outward.setY(
                        ThreadLocalRandom
                                .current()
                                .nextDouble(
                                        0.8,
                                        1.8
                                )
                );

                debris.setVelocity(
                        outward
                );

                Bukkit.getScheduler()
                        .runTaskLater(
                                plugin,
                                () -> {

                                    if (debris.isValid()) {

                                        debris.remove();
                                    }
                                },
                                40L
                        );

                spawned++;
            }
        }
    }

    private void knockbackEveryoneFromFinalExplosion(
            Location center
    ) {

        for (Player target :
                Bukkit.getOnlinePlayers()) {

            if (target.getWorld()
                    !=
                    center.getWorld()) {

                continue;
            }

            if (target.getLocation()
                    .distanceSquared(
                            center
                    )
                    >
                    40.0
                            *
                            40.0) {

                continue;
            }

            Vector direction =
                    target.getLocation()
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
                            2.8
                    );

            direction.setY(
                    0.9
            );

            /*
             * Knockback only.
             * No damage.
             */
            target.setVelocity(
                    direction
            );

            target.setFallDistance(
                    0
            );
        }
    }

    /*
     * ========================================
     * DEBUG HEROBRINE DEATH
     * ========================================
     */

    public boolean debugKillHerobrine(
            Player requester
    ) {

        if (requester == null) {
            return false;
        }

        FinaleState state =
                finales.get(
                        requester.getUniqueId()
                );

        /*
         * If an OP is testing from another account,
         * allow the command when exactly one finale exists.
         */
        if (state == null
                &&
                finales.size()
                        ==
                        1) {

            state =
                    finales.values()
                            .iterator()
                            .next();
        }

        if (state == null
                ||
                state.herobrine == null
                ||
                state.herobrine.isDead()) {

            return false;
        }

        state.herobrineHealth =
                0.0;

        updateHealthProgress(
                state
        );

        completeFinale(
                state
        );

        return true;
    }

    /*
     * ========================================
     * QUIT / CLEANUP
     * ========================================
     */

    @EventHandler
    public void onPlayerQuit(
            PlayerQuitEvent event
    ) {

        handleQuit(
                event.getPlayer()
        );
    }

    public void handleQuit(
            Player player
    ) {

        if (player == null) {
            return;
        }

        cleanup(
                player.getUniqueId(),
                false
        );
    }

    private void cleanup(
            UUID playerId,
            boolean restorePlayer
    ) {

        FinaleState state =
                finales.remove(
                        playerId
                );

        if (state == null) {
            return;
        }

        if (state.herobrine != null) {

            bossToOwner.remove(
                    state.herobrine
                            .getUniqueId()
            );

            if (!state.herobrine.isDead()) {

                state.herobrine.remove();
            }
        }

        removeIncapacitationBar(
                state
        );

        if (state.bossBar != null) {

            state.bossBar.removeAll();
        }

        if (!restorePlayer) {
            return;
        }

        Player player =
                Bukkit.getPlayer(
                        playerId
                );

        if (player != null) {

            player.removePotionEffect(
                    PotionEffectType.SLOW_FALLING
            );

            player.setWalkSpeed(
                    state.originalWalkSpeed
            );

            player.setGravity(
                    true
            );
        }
    }

    public void shutdown() {

        UUID[] ids =
                finales.keySet()
                        .toArray(
                                new UUID[0]
                        );

        for (UUID id :
                ids) {

            cleanup(
                    id,
                    true
            );
        }

        bossToOwner.clear();
    }
}