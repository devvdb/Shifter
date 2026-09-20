package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * OPTIONAL relics.
 *
 * None of these are story-critical. They can appear in repeatable encounter
 * loot without ever being required to advance the story.
 *
 * Existing:
 *  - Heartforged Axe
 *  - Gale Fang
 *  - Voidwing
 *
 * Added:
 *  - Gravetide Lantern
 *  - Ashen Step
 *  - Warden's Bell
 *  - Frostbound Totem
 *  - Echo Shard
 */
public final class RelicWeaponManager
        implements Listener {

    private static final String HEARTFORGE = "heartforge";
    private static final String GALE = "gale";
    private static final String VOIDWING = "voidwing";

    private static final String GRAVETIDE = "gravetide";
    private static final String ASHEN_STEP = "ashenstep";
    private static final String WARDENS_BELL = "wardensbell";
    private static final String FROSTBOUND = "frostbound";
    private static final String ECHO_SHARD = "echoshard";

    private static final long HEARTFORGE_COOLDOWN_MS = 45_000L;
    private static final long GALE_COOLDOWN_MS = 14_000L;
    private static final long VOIDWING_COOLDOWN_MS = 40_000L;

    private static final long GRAVETIDE_COOLDOWN_MS = 35_000L;
    private static final long ASHEN_STEP_COOLDOWN_MS = 14_000L;
    private static final long WARDENS_BELL_COOLDOWN_MS = 30_000L;
    private static final long FROSTBOUND_COOLDOWN_MS = 45_000L;
    private static final long ECHO_SHARD_COOLDOWN_MS = 30_000L;

    private static final long VOIDWING_DURATION_TICKS = 20L * 5L;

    private static final int GRAVETIDE_DURATION_TICKS = 20 * 8;
    private static final double GRAVETIDE_RADIUS = 10.0;

    private static final double ASHEN_STEP_DISTANCE = 12.0;

    private static final double WARDENS_BELL_RADIUS = 12.0;

    private static final long FROSTBOUND_DURATION_MS = 10_000L;

    private static final long ECHO_MARK_DURATION_MS = 15_000L;

    private final Shifter plugin;
    private final NamespacedKey weaponKey;

    private final Map<UUID, Map<String, Long>> cooldowns =
            new HashMap<>();

    private final Map<UUID, FlightState> flightStates =
            new HashMap<>();

    private final Map<UUID, BukkitTask> flightTasks =
            new HashMap<>();

    private final Map<UUID, Long> frostboundUntil =
            new HashMap<>();

    private final Map<UUID, EchoMark> echoMarks =
            new HashMap<>();

    public RelicWeaponManager(
            Shifter plugin
    ) {

        this.plugin = plugin;

        this.weaponKey =
                new NamespacedKey(
                        plugin,
                        "optional_relic_weapon"
                );
    }

    /*
     * Backward-compatible name retained because older code may still call it.
     */
    public void giveWeapon(
            Player player,
            String requested
    ) {

        giveRelic(
                player,
                requested
        );
    }

    public void giveRelic(
            Player player,
            String requested
    ) {

        if (player == null) {
            return;
        }

        String type =
                normalizeType(
                        requested
                );

        if (type == null) {

            player.sendMessage(
                    "§cUnknown relic. Use heartforge, gale, voidwing, gravetide, ashenstep, wardensbell, frostbound, or echoshard."
            );

            return;
        }

        ItemStack relic =
                createRelic(
                        type
                );

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            relic,
                            player,
                            "optional_relic_" + type
                    );
        }

        var leftovers =
                player.getInventory()
                        .addItem(
                                relic
                        );

        for (ItemStack extra :
                leftovers.values()) {

            player.getWorld()
                    .dropItemNaturally(
                            player.getLocation(),
                            extra
                    );
        }

        player.sendMessage(
                "§5§lRELIC ACQUIRED §7— "
                        +
                        displayNameForType(
                                type
                        )
        );
    }

    private ItemStack createRelic(
            String type
    ) {

        ItemStack item;
        String name;
        List<String> lore =
                new ArrayList<>();

        switch (type) {

            case HEARTFORGE -> {

                item =
                        new ItemStack(
                                Material.NETHERITE_AXE
                        );

                name =
                        "§c§lHeartforged Axe";

                lore.add("§7A brutal weapon forged to keep");
                lore.add("§7the whole group standing.");
                lore.add("");
                lore.add("§cRight-click: §fVital Surge");
                lore.add("§7Temporary extra hearts and regeneration");
                lore.add("§7for nearby allies.");
            }

            case GALE -> {

                item =
                        new ItemStack(
                                Material.NETHERITE_SWORD
                        );

                name =
                        "§b§lGale Fang";

                lore.add("§7A blade that cuts hard enough");
                lore.add("§7to throw its bearer through the air.");
                lore.add("");
                lore.add("§bRight-click: §fGale Leap");
                lore.add("§7Launch forward and upward, then");
                lore.add("§7fall safely for a few seconds.");
            }

            case VOIDWING -> {

                item =
                        new ItemStack(
                                Material.MACE
                        );

                name =
                        "§5§lVoidwing";

                lore.add("§7A heavy weapon that briefly");
                lore.add("§7ignores the pull of the ground.");
                lore.add("");
                lore.add("§5Right-click: §fVoid Flight");
                lore.add("§7Gain true free flight for 5 seconds.");
            }

            case GRAVETIDE -> {

                item =
                        new ItemStack(
                                Material.SOUL_LANTERN
                        );

                name =
                        "§3§lGravetide Lantern";

                lore.add("§7Its light seems heavier than darkness.");
                lore.add("");
                lore.add("§3Right-click: §fGravetide Field");
                lore.add("§7For 8 seconds, nearby hostile creatures");
                lore.add("§7are slowed and dragged toward you.");
            }

            case ASHEN_STEP -> {

                item =
                        new ItemStack(
                                Material.FEATHER
                        );

                name =
                        "§8§lAshen Step";

                lore.add("§7A trace of ash curls toward open space.");
                lore.add("");
                lore.add("§8Right-click: §fBlink");
                lore.add("§7Blink up to 12 blocks in the");
                lore.add("§7direction you are looking.");
            }

            case WARDENS_BELL -> {

                item =
                        new ItemStack(
                                Material.BELL
                        );

                name =
                        "§9§lWarden's Bell";

                lore.add("§7Something inside answers only once.");
                lore.add("");
                lore.add("§9Right-click: §fSonic Reprieve");
                lore.add("§7Repel nearby hostile creatures and");
                lore.add("§7briefly harden yourself against damage.");
            }

            case FROSTBOUND -> {

                item =
                        new ItemStack(
                                Material.TOTEM_OF_UNDYING
                        );

                name =
                        "§b§lFrostbound Totem";

                lore.add("§7Cold gathers beneath its surface.");
                lore.add("");
                lore.add("§bRight-click: §fFrostguard");
                lore.add("§7Gain strong resistance for 10 seconds.");
                lore.add("§7Attackers that strike you are slowed.");
                lore.add("§8This relic does not revive its bearer.");
            }

            case ECHO_SHARD -> {

                item =
                        new ItemStack(
                                Material.AMETHYST_SHARD
                        );

                name =
                        "§d§lEcho Shard";

                lore.add("§7It remembers where it was awakened.");
                lore.add("");
                lore.add("§dRight-click: §fSet Echo");
                lore.add("§7Right-click again within 15 seconds");
                lore.add("§7to return to the marked location.");
            }

            default ->
                    throw new IllegalStateException(
                            "Unexpected relic type: "
                                    +
                                    type
                    );
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return item;
        }

        meta.setDisplayName(
                name
        );

        meta.setLore(
                lore
        );

        meta.setUnbreakable(
                true
        );

        meta.getPersistentDataContainer()
                .set(
                        weaponKey,
                        PersistentDataType.STRING,
                        type
                );

        item.setItemMeta(
                meta
        );

        return item;
    }

    @EventHandler
    public void onUse(
            PlayerInteractEvent event
    ) {

        if (event.getHand()
                !=
                EquipmentSlot.HAND) {

            return;
        }

        Action action =
                event.getAction();

        if (action != Action.RIGHT_CLICK_AIR
                &&
                action != Action.RIGHT_CLICK_BLOCK) {

            return;
        }

        Player player =
                event.getPlayer();

        ItemStack item =
                player.getInventory()
                        .getItemInMainHand();

        String type =
                getRelicType(
                        item
                );

        if (type == null) {
            return;
        }

        event.setCancelled(
                true
        );

        /*
         * Echo Shard's second click is allowed while the first mark is active,
         * so it has custom cooldown handling.
         */
        if (type.equals(
                ECHO_SHARD
        )) {

            useEchoShard(
                    player
            );

            return;
        }

        long remaining =
                remainingCooldown(
                        player,
                        type
                );

        if (remaining > 0L) {

            sendCooldown(
                    player,
                    remaining
            );

            return;
        }

        switch (type) {

            case HEARTFORGE ->
                    useHeartforge(
                            player
                    );

            case GALE ->
                    useGale(
                            player
                    );

            case VOIDWING ->
                    useVoidwing(
                            player
                    );

            case GRAVETIDE ->
                    useGravetide(
                            player
                    );

            case ASHEN_STEP ->
                    useAshenStep(
                            player
                    );

            case WARDENS_BELL ->
                    useWardensBell(
                            player
                    );

            case FROSTBOUND ->
                    useFrostbound(
                            player
                    );

            default -> {
                return;
            }
        }

        startCooldown(
                player.getUniqueId(),
                type
        );
    }

    private void useHeartforge(
            Player wielder
    ) {

        List<Player> recipients =
                plugin.getStoryManager()
                        .getOnlineParticipants();

        if (recipients.isEmpty()) {

            recipients =
                    new ArrayList<>(
                            Bukkit.getOnlinePlayers()
                    );
        }

        for (Player player :
                recipients) {

            if (player.getWorld()
                    !=
                    wielder.getWorld()) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(
                            wielder.getLocation()
                    )
                    >
                    40.0 * 40.0) {

                continue;
            }

            player.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.ABSORPTION,
                            20 * 15,
                            1,
                            false,
                            true,
                            true
                    )
            );

            player.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.REGENERATION,
                            20 * 8,
                            0,
                            false,
                            true,
                            true
                    )
            );

            player.getWorld()
                    .spawnParticle(
                            Particle.HEART,
                            player.getLocation()
                                    .clone()
                                    .add(
                                            0,
                                            1.2,
                                            0
                                    ),
                            8,
                            0.45,
                            0.6,
                            0.45,
                            0.02
                    );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_BEACON_POWER_SELECT,
                    0.8f,
                    1.25f
            );
        }

        wielder.sendMessage(
                "§c§lVITAL SURGE §7— nearby allies receive temporary extra health."
        );
    }

    private void useGale(
            Player player
    ) {

        Vector direction =
                player.getEyeLocation()
                        .getDirection()
                        .clone();

        direction.setY(
                0
        );

        if (direction.lengthSquared()
                <
                0.001) {

            direction =
                    new Vector(
                            0,
                            0,
                            1
                    );
        }

        direction.normalize()
                .multiply(
                        1.15
                );

        direction.setY(
                0.78
        );

        player.setVelocity(
                direction
        );

        player.setFallDistance(
                0
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        20 * 6,
                        0,
                        false,
                        true,
                        true
                )
        );

        player.getWorld()
                .spawnParticle(
                        Particle.CLOUD,
                        player.getLocation()
                                .clone()
                                .add(
                                        0,
                                        0.2,
                                        0
                                ),
                        24,
                        0.5,
                        0.15,
                        0.5,
                        0.08
                );

        player.playSound(
                player.getLocation(),
                Sound.ENTITY_BREEZE_JUMP,
                1.0f,
                1.0f
        );
    }

    private void useVoidwing(
            Player player
    ) {

        endVoidwingFlight(
                player,
                false
        );

        FlightState state =
                new FlightState(
                        player.getAllowFlight(),
                        player.isFlying(),
                        player.getFlySpeed()
                );

        flightStates.put(
                player.getUniqueId(),
                state
        );

        player.setAllowFlight(
                true
        );

        player.setFlySpeed(
                0.075f
        );

        player.setFlying(
                true
        );

        player.setFallDistance(
                0
        );

        player.getWorld()
                .spawnParticle(
                        Particle.PORTAL,
                        player.getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        45,
                        0.7,
                        0.9,
                        0.7,
                        0.1
                );

        player.playSound(
                player.getLocation(),
                Sound.ENTITY_ENDER_DRAGON_FLAP,
                0.9f,
                1.35f
        );

        BukkitTask task =
                Bukkit.getScheduler()
                        .runTaskLater(
                                plugin,
                                () -> endVoidwingFlight(
                                        player,
                                        true
                                ),
                                VOIDWING_DURATION_TICKS
                        );

        flightTasks.put(
                player.getUniqueId(),
                task
        );
    }

    private void useGravetide(
            Player player
    ) {

        player.sendMessage(
                "§3§lGRAVETIDE §7— the air grows heavy."
        );

        player.getWorld()
                .playSound(
                        player.getLocation(),
                        Sound.BLOCK_SOUL_SAND_HIT,
                        1.5f,
                        0.55f
                );

        new BukkitRunnable() {

            int ticks;

            @Override
            public void run() {

                if (!player.isOnline()
                        ||
                        player.isDead()) {

                    cancel();
                    return;
                }

                ticks += 2;

                Location center =
                        player.getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                );

                player.getWorld()
                        .spawnParticle(
                                Particle.SOUL,
                                center,
                                8,
                                1.2,
                                0.5,
                                1.2,
                                0.01
                        );

                for (org.bukkit.entity.Entity entity :
                        player.getWorld()
                                .getNearbyEntities(
                                        center,
                                        GRAVETIDE_RADIUS,
                                        5.0,
                                        GRAVETIDE_RADIUS
                                )) {

                    if (!(entity instanceof Monster monster)
                            ||
                            monster.isDead()) {

                        continue;
                    }

                    monster.addPotionEffect(
                            new PotionEffect(
                                    PotionEffectType.SLOWNESS,
                                    12,
                                    3,
                                    false,
                                    false,
                                    true
                            )
                    );

                    Vector pull =
                            center.toVector()
                                    .subtract(
                                            monster.getLocation()
                                                    .toVector()
                                    );

                    pull.setY(
                            0
                    );

                    if (pull.lengthSquared()
                            >
                            0.001) {

                        pull.normalize()
                                .multiply(
                                        0.14
                                );

                        Vector velocity =
                                monster.getVelocity()
                                        .clone()
                                        .multiply(
                                                0.55
                                        )
                                        .add(
                                                pull
                                        );

                        velocity.setY(
                                Math.max(
                                        velocity.getY(),
                                        0.02
                                )
                        );

                        monster.setVelocity(
                                velocity
                        );
                    }
                }

                if (ticks
                        >=
                        GRAVETIDE_DURATION_TICKS) {

                    cancel();
                }
            }
        }.runTaskTimer(
                plugin,
                0L,
                2L
        );
    }

    private void useAshenStep(
            Player player
    ) {

        Location target =
                findAshenStepTarget(
                        player
                );

        if (target == null) {

            player.sendMessage(
                    "§8The ash cannot find a safe opening."
            );

            return;
        }

        Location from =
                player.getLocation()
                        .clone();

        player.teleport(
                target
        );

        player.setFallDistance(
                0
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        20 * 3,
                        0,
                        false,
                        false,
                        true
                )
        );

        from.getWorld()
                .spawnParticle(
                        Particle.ASH,
                        from.clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        28,
                        0.4,
                        0.7,
                        0.4,
                        0.05
                );

        target.getWorld()
                .spawnParticle(
                        Particle.ASH,
                        target.clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        28,
                        0.4,
                        0.7,
                        0.4,
                        0.05
                );

        player.playSound(
                target,
                Sound.ENTITY_ENDERMAN_TELEPORT,
                0.9f,
                1.35f
        );
    }

    private Location findAshenStepTarget(
            Player player
    ) {

        Location eye =
                player.getEyeLocation();

        Vector direction =
                eye.getDirection()
                        .normalize();

        double maximum =
                ASHEN_STEP_DISTANCE;

        RayTraceResult blockHit =
                player.getWorld()
                        .rayTraceBlocks(
                                eye,
                                direction,
                                ASHEN_STEP_DISTANCE,
                                FluidCollisionMode.NEVER,
                                true
                        );

        if (blockHit != null
                &&
                blockHit.getHitPosition()
                        !=
                        null) {

            maximum =
                    Math.max(
                            0.0,
                            blockHit.getHitPosition()
                                    .distance(
                                            eye.toVector()
                                    )
                                    -
                                    1.2
                    );
        }

        Location start =
                player.getLocation()
                        .clone();

        for (double distance = maximum;
             distance >= 1.5;
             distance -= 0.5) {

            Location candidate =
                    start.clone()
                            .add(
                                    direction.clone()
                                            .multiply(
                                                    distance
                                            )
                            );

            candidate.setYaw(
                    start.getYaw()
            );

            candidate.setPitch(
                    start.getPitch()
            );

            if (isSafeBodySpace(
                    candidate
            )) {

                return candidate;
            }
        }

        return null;
    }

    private boolean isSafeBodySpace(
            Location location
    ) {

        Block feet =
                location.getBlock();

        Block head =
                location.clone()
                        .add(
                                0,
                                1,
                                0
                        )
                        .getBlock();

        return feet.isPassable()
                &&
                head.isPassable();
    }

    private void useWardensBell(
            Player player
    ) {

        Location center =
                player.getLocation()
                        .clone()
                        .add(
                                0,
                                1,
                                0
                        );

        player.getWorld()
                .playSound(
                        center,
                        Sound.BLOCK_BELL_USE,
                        2.2f,
                        0.55f
                );

        player.getWorld()
                .spawnParticle(
                        Particle.SONIC_BOOM,
                        center,
                        1,
                        0,
                        0,
                        0,
                        0
                );

        for (org.bukkit.entity.Entity entity :
                player.getWorld()
                        .getNearbyEntities(
                                center,
                                WARDENS_BELL_RADIUS,
                                6.0,
                                WARDENS_BELL_RADIUS
                        )) {

            if (!(entity instanceof Monster monster)
                    ||
                    monster.isDead()) {

                continue;
            }

            Vector away =
                    monster.getLocation()
                            .toVector()
                            .subtract(
                                    center.toVector()
                            );

            away.setY(
                    0
            );

            if (away.lengthSquared()
                    <
                    0.001) {

                away =
                        new Vector(
                                1,
                                0,
                                0
                        );
            }

            away.normalize()
                    .multiply(
                            1.35
                    );

            away.setY(
                    0.42
            );

            monster.setVelocity(
                    away
            );

            monster.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.SLOWNESS,
                            20 * 2,
                            2,
                            false,
                            false,
                            true
                    )
            );

            monster.setTarget(
                    null
            );
        }

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.RESISTANCE,
                        20 * 4,
                        1,
                        false,
                        true,
                        true
                )
        );
    }

    private void useFrostbound(
            Player player
    ) {

        long until =
                System.currentTimeMillis()
                        +
                        FROSTBOUND_DURATION_MS;

        frostboundUntil.put(
                player.getUniqueId(),
                until
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.RESISTANCE,
                        20 * 10,
                        1,
                        false,
                        true,
                        true
                )
        );

        player.getWorld()
                .spawnParticle(
                        Particle.SNOWFLAKE,
                        player.getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        45,
                        0.8,
                        1.1,
                        0.8,
                        0.04
                );

        player.playSound(
                player.getLocation(),
                Sound.BLOCK_GLASS_BREAK,
                1.0f,
                0.65f
        );

        player.sendMessage(
                "§b§lFROSTGUARD §7— the cold hardens around you."
        );
    }

    @EventHandler
    public void onFrostboundHit(
            EntityDamageByEntityEvent event
    ) {

        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        Long until =
                frostboundUntil.get(
                        player.getUniqueId()
                );

        if (until == null) {
            return;
        }

        if (System.currentTimeMillis()
                >
                until) {

            frostboundUntil.remove(
                    player.getUniqueId()
            );

            return;
        }

        if (!(event.getDamager() instanceof LivingEntity attacker)) {
            return;
        }

        attacker.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOWNESS,
                        20 * 3,
                        2,
                        false,
                        true,
                        true
                )
        );

        attacker.getWorld()
                .spawnParticle(
                        Particle.SNOWFLAKE,
                        attacker.getLocation()
                                .clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        12,
                        0.4,
                        0.6,
                        0.4,
                        0.03
                );
    }

    private void useEchoShard(
            Player player
    ) {

        UUID id =
                player.getUniqueId();

        EchoMark existing =
                echoMarks.get(
                        id
                );

        long now =
                System.currentTimeMillis();

        if (existing != null
                &&
                now
                        <=
                        existing.expiresAt()) {

            if (existing.task() != null) {

                existing.task()
                        .cancel();
            }

            echoMarks.remove(
                    id
            );

            Location returnLocation =
                    existing.location()
                            .clone();

            player.teleport(
                    returnLocation
            );

            player.setFallDistance(
                    0
            );

            player.getWorld()
                    .spawnParticle(
                            Particle.REVERSE_PORTAL,
                            player.getLocation()
                                    .clone()
                                    .add(
                                            0,
                                            1,
                                            0
                                    ),
                            35,
                            0.6,
                            0.8,
                            0.6,
                            0.05
                    );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_AMETHYST_BLOCK_RESONATE,
                    1.4f,
                    0.8f
            );

            player.sendMessage(
                    "§dThe echo pulls you back."
            );

            startCooldown(
                    id,
                    ECHO_SHARD
            );

            return;
        }

        if (existing != null) {

            if (existing.task() != null) {

                existing.task()
                        .cancel();
            }

            echoMarks.remove(
                    id
            );
        }

        long remaining =
                remainingCooldown(
                        player,
                        ECHO_SHARD
                );

        if (remaining > 0L) {

            sendCooldown(
                    player,
                    remaining
            );

            return;
        }

        Location mark =
                player.getLocation()
                        .clone();

        BukkitTask task =
                Bukkit.getScheduler()
                        .runTaskLater(
                                plugin,
                                () -> expireEchoMark(
                                        id
                                ),
                                20L * 15L
                        );

        echoMarks.put(
                id,
                new EchoMark(
                        mark,
                        now
                                +
                                ECHO_MARK_DURATION_MS,
                        task
                )
        );

        player.getWorld()
                .spawnParticle(
                        Particle.END_ROD,
                        mark.clone()
                                .add(
                                        0,
                                        1,
                                        0
                                ),
                        20,
                        0.3,
                        0.6,
                        0.3,
                        0.02
                );

        player.playSound(
                mark,
                Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                1.2f,
                1.25f
        );

        player.sendMessage(
                "§dEcho set. §7Activate the shard again within 15 seconds to return."
        );
    }

    private void expireEchoMark(
            UUID playerId
    ) {

        EchoMark removed =
                echoMarks.remove(
                        playerId
                );

        if (removed == null) {
            return;
        }

        startCooldown(
                playerId,
                ECHO_SHARD
        );

        Player player =
                Bukkit.getPlayer(
                        playerId
                );

        if (player != null
                &&
                player.isOnline()) {

            player.sendMessage(
                    "§7The Echo Shard's mark fades."
            );
        }
    }

    private void endVoidwingFlight(
            Player player,
            boolean applySlowFall
    ) {

        if (player == null) {
            return;
        }

        UUID id =
                player.getUniqueId();

        BukkitTask oldTask =
                flightTasks.remove(
                        id
                );

        if (oldTask != null) {
            oldTask.cancel();
        }

        FlightState old =
                flightStates.remove(
                        id
                );

        if (old == null) {
            return;
        }

        if (player.getGameMode()
                ==
                org.bukkit.GameMode.CREATIVE
                ||
                player.getGameMode()
                        ==
                        org.bukkit.GameMode.SPECTATOR) {

            player.setAllowFlight(
                    true
            );

        } else {

            player.setFlying(
                    old.flying()
            );

            player.setAllowFlight(
                    old.allowFlight()
            );
        }

        player.setFlySpeed(
                old.flySpeed()
        );

        player.setFallDistance(
                0
        );

        if (applySlowFall
                &&
                player.isOnline()) {

            player.addPotionEffect(
                    new PotionEffect(
                            PotionEffectType.SLOW_FALLING,
                            20 * 4,
                            0,
                            false,
                            true,
                            true
                    )
            );

            player.sendMessage(
                    "§5Void Flight fades."
            );
        }
    }

    @EventHandler
    public void onQuit(
            PlayerQuitEvent event
    ) {

        Player player =
                event.getPlayer();

        endVoidwingFlight(
                player,
                false
        );

        frostboundUntil.remove(
                player.getUniqueId()
        );

        EchoMark echo =
                echoMarks.remove(
                        player.getUniqueId()
                );

        if (echo != null
                &&
                echo.task()
                        !=
                        null) {

            echo.task()
                    .cancel();
        }
    }

    @EventHandler
    public void onDeath(
            PlayerDeathEvent event
    ) {

        Player player =
                event.getEntity();

        endVoidwingFlight(
                player,
                false
        );

        frostboundUntil.remove(
                player.getUniqueId()
        );

        EchoMark echo =
                echoMarks.remove(
                        player.getUniqueId()
                );

        if (echo != null
                &&
                echo.task()
                        !=
                        null) {

            echo.task()
                    .cancel();
        }
    }

    public void shutdown() {

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            endVoidwingFlight(
                    player,
                    false
            );
        }

        for (EchoMark echo :
                echoMarks.values()) {

            if (echo.task() != null) {
                echo.task().cancel();
            }
        }

        echoMarks.clear();
        frostboundUntil.clear();
        cooldowns.clear();
    }

    private String getRelicType(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        ==
                        Material.AIR) {

            return null;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return null;
        }

        return normalizeType(
                meta.getPersistentDataContainer()
                        .get(
                                weaponKey,
                                PersistentDataType.STRING
                        )
        );
    }

    private String normalizeType(
            String input
    ) {

        if (input == null) {
            return null;
        }

        String normalized =
                ChatColor.stripColor(
                        input
                );

        if (normalized == null) {
            return null;
        }

        normalized =
                normalized.toLowerCase()
                        .replace("_", "")
                        .replace("-", "")
                        .replace("'", "")
                        .replace(" ", "");

        return switch (normalized) {

            case "heartforge",
                 "heartforged",
                 "heartforgedaxe" ->
                    HEARTFORGE;

            case "gale",
                 "galefang" ->
                    GALE;

            case "voidwing",
                 "voidwingmace" ->
                    VOIDWING;

            case "gravetide",
                 "gravetidelantern" ->
                    GRAVETIDE;

            case "ashen",
                 "ashenstep" ->
                    ASHEN_STEP;

            case "warden",
                 "wardensbell",
                 "wardenbell" ->
                    WARDENS_BELL;

            case "frost",
                 "frostbound",
                 "frostboundtotem" ->
                    FROSTBOUND;

            case "echo",
                 "echoshard" ->
                    ECHO_SHARD;

            default ->
                    null;
        };
    }

    private String displayNameForType(
            String type
    ) {

        return switch (type) {

            case HEARTFORGE ->
                    "§cHeartforged Axe";

            case GALE ->
                    "§bGale Fang";

            case VOIDWING ->
                    "§5Voidwing";

            case GRAVETIDE ->
                    "§3Gravetide Lantern";

            case ASHEN_STEP ->
                    "§8Ashen Step";

            case WARDENS_BELL ->
                    "§9Warden's Bell";

            case FROSTBOUND ->
                    "§bFrostbound Totem";

            case ECHO_SHARD ->
                    "§dEcho Shard";

            default ->
                    "§fUnknown Relic";
        };
    }

    private long remainingCooldown(
            Player player,
            String type
    ) {

        Map<String, Long> playerCooldowns =
                cooldowns.get(
                        player.getUniqueId()
                );

        if (playerCooldowns == null) {
            return 0L;
        }

        long readyAt =
                playerCooldowns.getOrDefault(
                        type,
                        0L
                );

        return Math.max(
                0L,
                readyAt
                        -
                        System.currentTimeMillis()
        );
    }

    private void sendCooldown(
            Player player,
            long remaining
    ) {

        player.sendMessage(
                "§7Relic ready in §f"
                        +
                        (
                                (
                                        remaining
                                                +
                                                999L
                                )
                                        /
                                        1000L
                        )
                        +
                        "s§7."
        );
    }

    private void startCooldown(
            UUID playerId,
            String type
    ) {

        long cooldown =
                switch (type) {

                    case HEARTFORGE ->
                            HEARTFORGE_COOLDOWN_MS;

                    case GALE ->
                            GALE_COOLDOWN_MS;

                    case VOIDWING ->
                            VOIDWING_COOLDOWN_MS;

                    case GRAVETIDE ->
                            GRAVETIDE_COOLDOWN_MS;

                    case ASHEN_STEP ->
                            ASHEN_STEP_COOLDOWN_MS;

                    case WARDENS_BELL ->
                            WARDENS_BELL_COOLDOWN_MS;

                    case FROSTBOUND ->
                            FROSTBOUND_COOLDOWN_MS;

                    case ECHO_SHARD ->
                            ECHO_SHARD_COOLDOWN_MS;

                    default ->
                            0L;
                };

        cooldowns.computeIfAbsent(
                        playerId,
                        ignored ->
                                new HashMap<>()
                )
                .put(
                        type,
                        System.currentTimeMillis()
                                +
                                cooldown
                );
    }

    private record FlightState(
            boolean allowFlight,
            boolean flying,
            float flySpeed
    ) {
    }

    private record EchoMark(
            Location location,
            long expiresAt,
            BukkitTask task
    ) {
    }
}
