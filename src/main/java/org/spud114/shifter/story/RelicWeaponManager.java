package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Three OPTIONAL combat relics.
 *
 * They are real weapons first. Their abilities are useful, but no encounter
 * requires them. Existing boss-specific required mechanics remain unchanged.
 *
 * 1) Heartforged Axe
 *    Right-click: team Absorption + Regeneration.
 *
 * 2) Gale Fang
 *    Right-click: forward/upward leap + Slow Falling.
 *
 * 3) Voidwing Mace
 *    Right-click: temporary free flight.
 */
public final class RelicWeaponManager
        implements Listener {

    private static final String HEARTFORGE =
            "heartforge";

    private static final String GALE =
            "gale";

    private static final String VOIDWING =
            "voidwing";

    private static final long HEARTFORGE_COOLDOWN_MS =
            45_000L;

    private static final long GALE_COOLDOWN_MS =
            14_000L;

    private static final long VOIDWING_COOLDOWN_MS =
            40_000L;

    private static final long VOIDWING_DURATION_TICKS =
            20L * 5L;

    private final Shifter plugin;

    private final NamespacedKey weaponKey;

    private final Map<UUID, Map<String, Long>> cooldowns =
            new HashMap<>();

    private final Map<UUID, FlightState> flightStates =
            new HashMap<>();

    private final Map<UUID, BukkitTask> flightTasks =
            new HashMap<>();

    public RelicWeaponManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.weaponKey =
                new NamespacedKey(
                        plugin,
                        "optional_relic_weapon"
                );
    }

    public void giveWeapon(
            Player player,
            String requested
    ) {

        String type =
                normalizeType(
                        requested
                );

        if (type == null) {

            player.sendMessage(
                    "§cUnknown relic weapon. Use heartforge, gale, or voidwing."
            );

            return;
        }

        player.getInventory()
                .addItem(
                        createWeapon(
                                type
                        )
                );
    }

    private ItemStack createWeapon(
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

                lore.add(
                        "§7A brutal weapon forged to keep"
                );

                lore.add(
                        "§7the whole group standing."
                );

                lore.add(
                        ""
                );

                lore.add(
                        "§cRight-click: §fVital Surge"
                );

                lore.add(
                        "§7Temporary extra hearts and regeneration"
                );

                lore.add(
                        "§7for all current story participants."
                );
            }

            case GALE -> {

                item =
                        new ItemStack(
                                Material.NETHERITE_SWORD
                        );

                name =
                        "§b§lGale Fang";

                lore.add(
                        "§7A blade that cuts hard enough"
                );

                lore.add(
                        "§7to throw its bearer through the air."
                );

                lore.add(
                        ""
                );

                lore.add(
                        "§bRight-click: §fGale Leap"
                );

                lore.add(
                        "§7Launch forward and upward, then"
                );

                lore.add(
                        "§7fall safely for a few seconds."
                );
            }

            case VOIDWING -> {

                item =
                        new ItemStack(
                                Material.MACE
                        );

                name =
                        "§5§lVoidwing";

                lore.add(
                        "§7A heavy weapon that briefly"
                );

                lore.add(
                        "§7ignores the pull of the ground."
                );

                lore.add(
                        ""
                );

                lore.add(
                        "§5Right-click: §fVoid Flight"
                );

                lore.add(
                        "§7Gain true free flight for 5 seconds."
                );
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

        if (action
                !=
                Action.RIGHT_CLICK_AIR
                &&
                action
                        !=
                        Action.RIGHT_CLICK_BLOCK) {

            return;
        }

        Player player =
                event.getPlayer();

        ItemStack item =
                player.getInventory()
                        .getItemInMainHand();

        String type =
                getWeaponType(
                        item
                );

        if (type == null) {

            return;
        }

        /*
         * These custom right-clicks are the weapon abilities.
         */
        event.setCancelled(
                true
        );

        long remaining =
                remainingCooldown(
                        player,
                        type
                );

        if (remaining
                >
                0L) {

            player.sendMessage(
                    "§7Ability ready in §f"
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

            default -> {
                return;
            }
        }

        startCooldown(
                player,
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
                "§c§lVITAL SURGE §7— everyone receives temporary extra health."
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

        /*
         * Creative/Spectator should never have flight forcibly removed.
         */
        if (player.getGameMode()
                ==
                GameMode.CREATIVE
                ||
                player.getGameMode()
                        ==
                        GameMode.SPECTATOR) {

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

        endVoidwingFlight(
                event.getPlayer(),
                false
        );
    }

    @EventHandler
    public void onDeath(
            PlayerDeathEvent event
    ) {

        endVoidwingFlight(
                event.getEntity(),
                false
        );
    }

    public void shutdown() {

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            endVoidwingFlight(
                    player,
                    false
            );
        }

        cooldowns.clear();
    }

    private String getWeaponType(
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
                        .replace(
                                "_",
                                ""
                        )
                        .replace(
                                "-",
                                ""
                        )
                        .replace(
                                " ",
                                ""
                        );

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

            default ->
                    null;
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

    private void startCooldown(
            Player player,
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

                    default ->
                            0L;
                };

        cooldowns.computeIfAbsent(
                        player.getUniqueId(),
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
}
