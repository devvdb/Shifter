package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.entity.Item;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Boss-1 -> Boss-2 transition.
 *
 * CORRECT FLOW:
 *   1) Lava Crawler dies.
 *   2) One Survivor gets the Key and another gets the Tunnel Gate Compass.
 *   3) The compass points to the FIRST invisible gate/portal trigger.
 *   4) NO KEY is required for that portal. The first participant who walks
 *      through it phases the whole party to the configured staging destination.
 *   5) At the staging area is a SECOND configured invisible key-door wall.
 *   6) The Key bearer THROWS the Key into that key-wall volume.
 *   7) The Key is consumed and only blocks inside that selected key-wall volume
 *      are destroyed.
 *   8) The party walks through the opened tunnel normally.
 *   9) The existing Divider drop wall phases everyone down into The Divider arena.
 *
 * Divider death issues Story Compass 6 and the final Matrix message.
 */
public class NetherBossGatewayManager
        implements Listener {

    private static final String BASE =
            "story.nether-boss";

    private static final String GATE_WALL =
            BASE + ".gate-wall";

    /*
     * Physical key-door wall AFTER the portal/staging transition.
     */
    private static final String KEY_WALL =
            BASE + ".key-wall";

    private static final String STAGING_DESTINATION =
            BASE + ".staging-destination";

    private static final String BOSS_DROP_WALL =
            BASE + ".boss-drop-wall";

    private static final String BOSS_ARENA =
            BASE + ".boss-arena";

    private static final String ACTIVE =
            BASE + ".active";

    private static final String IN_NETHER =
            BASE + ".in-nether";

    private static final String COMPLETE =
            BASE + ".complete";

    private static final String GATE_OPEN =
            BASE + ".gate-open";

    private final Shifter plugin;

    private final NamespacedKey setterKey;

    private final NamespacedKey keyItemKey;

    private final NamespacedKey gateCompassKey;

    private final Map<UUID, Location> firstWallClicks =
            new HashMap<>();

    private final Set<UUID> participants =
            new HashSet<>();

    private boolean gateActive;

    private boolean gateOpened;

    /*
     * Legacy field retained so older config/build paths remain compatible.
     * The first gate no longer teleports anybody.
     */
    private boolean stagingTeleportTriggered;

    private boolean bossDropTriggered;

    public NetherBossGatewayManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.setterKey =
                new NamespacedKey(
                        plugin,
                        "nether_boss_setter"
                );

        this.keyItemKey =
                new NamespacedKey(
                        plugin,
                        "nether_boss_key"
                );

        this.gateCompassKey =
                new NamespacedKey(
                        plugin,
                        "nether_gate_compass"
                );

        this.gateActive =
                plugin.getConfig()
                        .getBoolean(
                                ACTIVE,
                                false
                        );

        this.gateOpened =
                plugin.getConfig()
                        .getBoolean(
                                GATE_OPEN,
                                false
                        );
    }

    /*
     * ========================================
     * SETUP STICKS
     * ========================================
     */

    public void giveGateWallSetter(
            Player player
    ) {

        giveSetter(
                player,
                "gate-wall",
                "§5§lNether Portal Wall Setter",
                List.of(
                        "§7Right-click corner 1.",
                        "§7Right-click corner 2.",
                        "§7Walking through this requires NO Key.",
                        "§7It phases the party to the staging area."
                )
        );
    }

    public void giveKeyWallSetter(
            Player player
    ) {

        giveSetter(
                player,
                "key-wall",
                "§6§lTunnel Key Door Setter",
                List.of(
                        "§7Right-click corner 1.",
                        "§7Right-click corner 2.",
                        "§7At the staging area, throw the Key",
                        "§7into this selected wall volume.",
                        "§7Only blocks inside it are destroyed."
                )
        );
    }

    public void giveDestinationSetter(
            Player player
    ) {

        giveSetter(
                player,
                "staging-destination",
                "§4§lNether Staging Destination Setter",
                List.of(
                        "§7Right-click where everyone appears",
                        "§7after walking through the portal wall.",
                        "§7Place the Key door somewhere ahead."
                )
        );
    }

    public void giveBossDropWallSetter(
            Player player
    ) {

        giveSetter(
                player,
                "boss-drop-wall",
                "§8§lSecond Miniboss Drop Wall Setter",
                List.of(
                        "§7Right-click corner 1.",
                        "§7Right-click corner 2.",
                        "§7First player through it phases",
                        "§7the entire party downward."
                )
        );
    }

    public void giveBossArenaSetter(
            Player player
    ) {

        giveSetter(
                player,
                "boss-arena",
                "§8§lSecond Miniboss Arena Setter",
                List.of(
                        "§7Right-click the floor near the",
                        "§7center of The Divider arena."
                )
        );
    }

    private void giveSetter(
            Player player,
            String type,
            String name,
            List<String> lore
    ) {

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
                name
        );

        meta.setLore(
                lore
        );

        meta.getPersistentDataContainer()
                .set(
                        setterKey,
                        PersistentDataType.STRING,
                        type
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
    public void onSetterUse(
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

        String type =
                meta.getPersistentDataContainer()
                        .get(
                                setterKey,
                                PersistentDataType.STRING
                        );

        if (type == null) {
            return;
        }

        event.setCancelled(
                true
        );

        Player player =
                event.getPlayer();

        if (!player.isOp()) {

            player.sendMessage(
                    "§cBoss setup sticks are OP-only."
            );

            return;
        }

        Location clicked =
                event.getClickedBlock()
                        .getLocation();

        if (type.equals(
                "staging-destination"
        )) {

            Location destination =
                    clicked.clone()
                            .add(
                                    0.5,
                                    1.0,
                                    0.5
                            );

            destination.setYaw(
                    player.getLocation()
                            .getYaw()
            );

            destination.setPitch(
                    player.getLocation()
                            .getPitch()
            );

            saveLocation(
                    STAGING_DESTINATION,
                    destination
            );

            player.sendMessage(
                    "§aNether staging destination saved."
            );

            return;
        }

        if (type.equals(
                "boss-arena"
        )) {

            Location arena =
                    clicked.clone()
                            .add(
                                    0.5,
                                    1.0,
                                    0.5
                            );

            arena.setYaw(
                    player.getLocation()
                            .getYaw()
            );

            arena.setPitch(
                    0
            );

            saveLocation(
                    BOSS_ARENA,
                    arena
            );

            player.sendMessage(
                    "§aSecond miniboss arena center saved."
            );

            return;
        }

        String path;

        if (type.equals(
                "gate-wall"
        )) {

            path =
                    GATE_WALL;

        } else if (type.equals(
                "key-wall"
        )) {

            path =
                    KEY_WALL;

        } else if (type.equals(
                "boss-drop-wall"
        )) {

            path =
                    BOSS_DROP_WALL;

        } else {

            return;
        }

        handleTwoClickWall(
                player,
                path,
                clicked
        );
    }

    private void handleTwoClickWall(
            Player player,
            String path,
            Location clicked
    ) {

        UUID id =
                player.getUniqueId();

        Location first =
                firstWallClicks.get(
                        id
                );

        if (first == null) {

            firstWallClicks.put(
                    id,
                    clicked.clone()
            );

            player.sendMessage(
                    "§eWall position 1 saved. Right-click position 2."
            );

            return;
        }

        if (first.getWorld()
                !=
                clicked.getWorld()) {

            firstWallClicks.remove(
                    id
            );

            player.sendMessage(
                    "§cBoth wall corners must be in the same world."
            );

            return;
        }

        saveLocation(
                path + ".pos1",
                first
        );

        saveLocation(
                path + ".pos2",
                clicked
        );

        firstWallClicks.remove(
                id
        );

        player.sendMessage(
                "§aInvisible wall saved."
        );
    }

    /*
     * ========================================
     * BOSS 1 COMPLETION
     * ========================================
     */

    public void beginGatewayStage(
            Collection<UUID> playerIds
    ) {
        if (!plugin.getStoryArcManager().isArcOne()) return;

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

        gateActive =
                true;

        gateOpened =
                false;

        stagingTeleportTriggered =
                false;

        bossDropTriggered =
                false;

        plugin.getConfig()
                .set(
                        ACTIVE,
                        true
                );

        plugin.getConfig()
                .set(
                        IN_NETHER,
                        false
                );

        plugin.getConfig()
                .set(
                        GATE_OPEN,
                        false
                );

        plugin.getConfig()
                .set(
                        COMPLETE,
                        false
                );

        plugin.saveConfig();

        distributeKeyAndCompass();
    }

    private void distributeKeyAndCompass() {

        List<Player> survivors =
                new ArrayList<>(
                        plugin.getStoryManager()
                                .getOnlineSurvivors()
                );

        if (survivors.isEmpty()) {

            plugin.getLogger()
                    .warning(
                            "No online Survivors available for Nether Key / Compass distribution."
                    );

            return;
        }

        Collections.shuffle(
                survivors
        );

        Player keyHolder =
                survivors.get(
                        0
                );

        Player compassHolder =
                survivors.size()
                        >
                        1
                        ?
                        survivors.get(
                                1
                        )
                        :
                        keyHolder;

        keyHolder.getInventory()
                .addItem(
                        createKey()
                );

        compassHolder.getInventory()
                .addItem(
                        createGateCompass()
                );

        keyHolder.sendTitle(
                "§6§lKEY",
                "§7Find what it opens.",
                8,
                45,
                12
        );

        compassHolder.sendTitle(
                "§5§lTUNNEL GATE COMPASS",
                "§7The needle points toward the portal passage.",
                8,
                45,
                12
        );

        for (Player player :
                onlineParticipants()) {

            player.sendMessage(
                    "§6A Key has chosen "
                            +
                            keyHolder.getName()
                            +
                            "."
            );

            player.sendMessage(
                    "§5A Gate Compass has chosen "
                            +
                            compassHolder.getName()
                            +
                            "."
            );
        }
    }

    private ItemStack createKey() {

        ItemStack item =
                new ItemStack(
                        Material.PAPER
                );

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return item;
        }

        meta.setDisplayName(
                "§6§lKey"
        );

        meta.setLore(
                List.of(
                        "§7A thin sheet marked with",
                        "§7a symbol that feels like a lock."
                )
        );

        meta.getPersistentDataContainer()
                .set(
                        keyItemKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        item.setItemMeta(
                meta
        );

        return item;
    }

    private ItemStack createGateCompass() {

        ItemStack item =
                new ItemStack(
                        Material.COMPASS
                );

        ItemMeta raw =
                item.getItemMeta();

        if (!(raw
                instanceof CompassMeta meta)) {

            return item;
        }

        meta.setDisplayName(
                "§5§lTunnel Gate Compass"
        );

        meta.getPersistentDataContainer()
                .set(
                        gateCompassKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        Location target =
                getGateWallCenter();

        if (target != null) {

            meta.setLodestone(
                    target
            );

            meta.setLodestoneTracked(
                    false
            );
        }

        meta.setLore(
                List.of(
                        "§7Points toward the portal passage.",
                        "§8Someone else carries the Key."
                )
        );

        item.setItemMeta(
                meta
        );

        return item;
    }

    /*
     * ========================================
     * FIRST WALL -> NETHER STAGING AREA
     * ========================================
     */

    @EventHandler
    public void onMove(
            PlayerMoveEvent event
    ) {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        if (!gateActive
                ||
                event.getTo()
                        ==
                        null) {

            return;
        }

        Player player =
                event.getPlayer();

        boolean inNether =
                plugin.getConfig()
                        .getBoolean(
                                IN_NETHER,
                                false
                        );

        /*
         * FIRST WALL = PORTAL / PHASE TRIGGER.
         *
         * IMPORTANT: NO KEY is required here.
         *
         * The first participant who enters the configured portal wall phases
         * the whole party to STAGING_DESTINATION, which should be positioned
         * near the physical Key door.
         */
        if (!inNether) {

            if (stagingTeleportTriggered
                    ||
                    !insideWall(
                            event.getTo(),
                            GATE_WALL
                    )) {

                return;
            }

            stagingTeleportTriggered =
                    true;

            participants.add(
                    player.getUniqueId()
            );

            phasePartyToStagingArea();

            return;
        }

        /*
         * Once the party is at the staging area they must physically open the
         * Key door before the Divider drop trigger is allowed to activate.
         *
         * The actual blocks in the Key door remain solid until gateOpened is
         * true, so the party cannot simply walk through the unopened doorway.
         */
        if (!gateOpened) {

            return;
        }

        if (bossDropTriggered
                ||
                !insideWall(
                        event.getTo(),
                        BOSS_DROP_WALL
                )) {

            return;
        }

        bossDropTriggered =
                true;

        participants.add(
                player.getUniqueId()
        );

        phasePartyDownAndStartBoss();
    }

    /*
     * ========================================
     * KEY THROW -> OPEN TUNNEL GATE
     * ========================================
     */

    @EventHandler
    public void onKeyDropped(
            PlayerDropItemEvent event
    ) {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        if (!gateActive
                ||
                gateOpened) {

            return;
        }

        Item dropped =
                event.getItemDrop();

        if (!isKeyItem(
                dropped.getItemStack()
        )) {

            return;
        }

        Player thrower =
                event.getPlayer();

        participants.add(
                thrower.getUniqueId()
        );

        /*
         * A dropped item travels after PlayerDropItemEvent fires, so watch it
         * for up to 10 seconds. If it enters the selected invisible Key-door
         * volume, consume it and open the physical Key doorway.
         *
         * If the player misses, the Key simply remains as a normal dropped item
         * and can be picked up and thrown again.
         */
        plugin.getArcTasks().track(new BukkitRunnable() {

            private int ticks;

            @Override
            public void run() {

                ticks++;

                if (!gateActive
                        ||
                        gateOpened
                        ||
                        !dropped.isValid()
                        ||
                        dropped.isDead()) {

                    cancel();

                    return;
                }

                if (insideWall(
                        dropped.getLocation(),
                        KEY_WALL
                )) {

                    dropped.remove();

                    openTunnelGate(
                            thrower
                    );

                    cancel();

                    return;
                }

                if (ticks >= 200) {

                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    private void openTunnelGate(
            Player keyBearer
    ) {

        if (gateOpened) {

            return;
        }

        gateOpened =
                true;

        plugin.getConfig()
                .set(
                        GATE_OPEN,
                        true
                );

        /*
         * The party already crossed the portal before reaching this door.
         * Keep the staging/Nether state true.
         */
        plugin.getConfig()
                .set(
                        IN_NETHER,
                        true
                );

        plugin.saveConfig();

        destroyBlocksInsideKeyWall();

        for (Player player :
                onlineParticipants()) {

            player.sendTitle(
                    "§6§lTHE KEY ANSWERS",
                    "§7The tunnel gate breaks open.",
                    6,
                    40,
                    12
            );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_VAULT_OPEN_SHUTTER,
                    1.4f,
                    0.7f
            );
        }

        if (keyBearer != null
                &&
                keyBearer.isOnline()) {

            keyBearer.sendMessage(
                    "§6The Key dissolves as the tunnel gate opens."
            );
        }
    }

    private void destroyBlocksInsideKeyWall() {

        Location first =
                loadLocation(
                        KEY_WALL + ".pos1"
                );

        Location second =
                loadLocation(
                        KEY_WALL + ".pos2"
                );

        if (first == null
                ||
                second == null
                ||
                first.getWorld() == null
                ||
                second.getWorld() == null
                ||
                !first.getWorld()
                        .equals(
                                second.getWorld()
                        )) {

            broadcast(
                    "§cThe tunnel gate wall has not been configured correctly."
            );

            return;
        }

        World world =
                first.getWorld();

        int minX =
                Math.min(
                        first.getBlockX(),
                        second.getBlockX()
                );

        int maxX =
                Math.max(
                        first.getBlockX(),
                        second.getBlockX()
                );

        int minY =
                Math.min(
                        first.getBlockY(),
                        second.getBlockY()
                );

        int maxY =
                Math.max(
                        first.getBlockY(),
                        second.getBlockY()
                );

        int minZ =
                Math.min(
                        first.getBlockZ(),
                        second.getBlockZ()
                );

        int maxZ =
                Math.max(
                        first.getBlockZ(),
                        second.getBlockZ()
                );

        for (int x = minX;
             x <= maxX;
             x++) {

            for (int y = minY;
                 y <= maxY;
                 y++) {

                for (int z = minZ;
                     z <= maxZ;
                     z++) {

                    Material material =
                            world.getBlockAt(
                                            x,
                                            y,
                                            z
                                    )
                                    .getType();

                    if (material
                            ==
                            Material.AIR
                            ||
                            material
                                    ==
                                    Material.CAVE_AIR
                            ||
                            material
                                    ==
                                    Material.VOID_AIR
                            ||
                            material
                                    ==
                                    Material.BEDROCK) {

                        continue;
                    }

                    world.getBlockAt(
                                    x,
                                    y,
                                    z
                            )
                            .setType(
                                    Material.AIR,
                                    false
                            );
                }
            }
        }

        Location center =
                first.clone()
                        .add(
                                second
                                        .toVector()
                                        .subtract(
                                                first.toVector()
                                        )
                                        .multiply(
                                                0.5
                                        )
                        );

        world.spawnParticle(
                Particle.EXPLOSION,
                center,
                12,
                1.8,
                2.0,
                1.8,
                0.02
        );

        world.playSound(
                center,
                Sound.ENTITY_GENERIC_EXPLODE,
                1.8f,
                0.65f
        );
    }

    private boolean isKeyItem(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.PAPER) {

            return false;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {

            return false;
        }

        Byte marker =
                meta.getPersistentDataContainer()
                        .get(
                                keyItemKey,
                                PersistentDataType.BYTE
                        );

        return marker != null
                &&
                marker
                        ==
                        (byte) 1;
    }

    private void phasePartyToStagingArea() {

        Location destination =
                loadLocation(
                        STAGING_DESTINATION
                );

        if (destination == null) {

            stagingTeleportTriggered =
                    false;

            broadcast(
                    "§cThe Nether staging destination has not been configured."
            );

            return;
        }

        List<Player> players =
                onlineParticipants();

        if (players.isEmpty()) {
            return;
        }

        phasePlayers(
                players,
                destination,
                "§8§lLEGACY TRANSITION",
                "§7The gate tears open.",
                55,
                () -> {

                    plugin.getConfig()
                            .set(
                                    IN_NETHER,
                                    true
                            );

                    plugin.saveConfig();

                    for (Player player :
                            players) {

                        player.sendMessage(
                                "§8The gate closes behind you."
                        );

                        player.sendMessage(
                                "§7Somewhere ahead, another descent waits."
                        );
                    }
                }
        );
    }

    /*
     * ========================================
     * SECOND WALL -> DROP INTO MINIBOSS 2
     * ========================================
     */

    private void phasePartyDownAndStartBoss() {

        Location arena =
                getBossArena();

        if (arena == null) {

            bossDropTriggered =
                    false;

            broadcast(
                    "§cThe second miniboss arena has not been configured."
            );

            return;
        }

        List<Player> players =
                onlineParticipants();

        if (players.isEmpty()) {
            return;
        }

        Map<UUID, Location> starts =
                new HashMap<>();

        Map<UUID, Location> ends =
                new HashMap<>();

        for (int i = 0;
             i < players.size();
             i++) {

            Player player =
                    players.get(
                            i
                    );

            starts.put(
                    player.getUniqueId(),
                    player.getLocation()
                            .clone()
            );

            double angle =
                    players.size()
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
                                    players.size();

            Location end =
                    arena.clone()
                            .add(
                                    Math.cos(
                                            angle
                                    )
                                            *
                                            12.0,
                                    0,
                                    Math.sin(
                                            angle
                                    )
                                            *
                                            12.0
                            );

            ends.put(
                    player.getUniqueId(),
                    end
            );

            plugin.getArcTasks().protect(player);

            player.sendTitle(
                    "§8§lDESCENT",
                    "§7Something enormous moves below.",
                    6,
                    45,
                    10
            );
        }

        plugin.getArcTasks().track(new BukkitRunnable() {

            private int tick;

            private static final int DURATION =
                    72;

            @Override
            public void run() {

                tick++;

                double t =
                        Math.min(
                                1.0,
                                tick
                                        /
                                        (double) DURATION
                        );

                /*
                 * Same smooth-stop feel as the Crawler lair:
                 * quick descent at first, slow landing.
                 */
                double eased =
                        1.0
                                -
                                Math.pow(
                                        1.0 - t,
                                        3.0
                                );

                double shake =
                        0.40
                                *
                                Math.sin(
                                        Math.PI
                                                *
                                                t
                                );

                double circle =
                        tick
                                *
                                0.58;

                for (Player player :
                        players) {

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

                    Location next =
                            new Location(
                                    arena.getWorld(),
                                    lerp(
                                            start.getX(),
                                            end.getX(),
                                            eased
                                    )
                                            +
                                            Math.cos(
                                                    circle
                                            )
                                                    *
                                                    shake,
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
                                                    circle
                                            )
                                                    *
                                                    shake,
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

                if (tick
                        <
                        DURATION) {

                    return;
                }

                cancel();

                for (Player player :
                        players) {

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

                    player.setFallDistance(
                            0
                    );

                    plugin.getArcTasks().release(player);
                }

                plugin.getNetherTitanBossManager()
                        .start(
                                arena,
                                participants
                        );
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    /*
     * ========================================
     * BOSS 2 COMPLETION
     * ========================================
     */

    public boolean debugCompleteSecondBoss(
            Player player
    ) {

        completeSecondBoss();

        if (player != null) {

            player.sendMessage(
                    "§6DEBUG: §fDivider stage completed."
            );
        }

        return true;
    }

    public void completeSecondBoss() {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        gateActive =
                false;

        plugin.getConfig()
                .set(
                        ACTIVE,
                        false
                );

        plugin.getConfig()
                .set(
                        COMPLETE,
                        true
                );

        plugin.saveConfig();

        if (plugin.getCompassManager()
                !=
                null) {

            plugin.getCompassManager()
                    .issueStoryCompass(
                            6
                    );
        }

        List<Player> recipients =
                onlineParticipants();

        /*
         * Debug-starting The Divider bypasses the normal gateway stage, so the
         * gateway participant set can be empty. The final story signal must
         * still reach everybody.
         */
        if (recipients.isEmpty()) {

            recipients =
                    new ArrayList<>(
                            Bukkit.getOnlinePlayers()
                    );
        }

        for (Player player :
                recipients) {

            player.sendTitle(
                    "§5§lUse the Matrix.",
                    "§dI've been waiting.",
                    10,
                    65,
                    20
            );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_BEACON_ACTIVATE,
                    1.6f,
                    0.7f
            );
        }
    }

    /*
     * ========================================
     * PUBLIC CONFIG ACCESS
     * ========================================
     */

    public Location getBossArena() {

        return loadLocation(
                BOSS_ARENA
        );
    }

    /*
     * ========================================
     * KEY
     * ========================================
     */

    private boolean hasKey(
            Player player
    ) {

        for (ItemStack item :
                player.getInventory()
                        .getContents()) {

            if (item == null
                    ||
                    item.getType()
                            !=
                            Material.PAPER) {

                continue;
            }

            ItemMeta meta =
                    item.getItemMeta();

            if (meta == null) {
                continue;
            }

            Byte marker =
                    meta.getPersistentDataContainer()
                            .get(
                                    keyItemKey,
                                    PersistentDataType.BYTE
                            );

            if (marker != null
                    &&
                    marker
                            ==
                            (byte) 1) {

                return true;
            }
        }

        return false;
    }

    private void consumeKey(
            Player player
    ) {

        for (int slot = 0;
             slot < player.getInventory()
                     .getSize();
             slot++) {

            ItemStack item =
                    player.getInventory()
                            .getItem(
                                    slot
                            );

            if (item == null
                    ||
                    item.getType()
                            !=
                            Material.PAPER) {

                continue;
            }

            ItemMeta meta =
                    item.getItemMeta();

            if (meta == null) {
                continue;
            }

            Byte marker =
                    meta.getPersistentDataContainer()
                            .get(
                                    keyItemKey,
                                    PersistentDataType.BYTE
                            );

            if (marker != null
                    &&
                    marker
                            ==
                            (byte) 1) {

                player.getInventory()
                        .setItem(
                                slot,
                                null
                        );

                return;
            }
        }
    }

    /*
     * ========================================
     * WALL / TELEPORT HELPERS
     * ========================================
     */

    private boolean insideWall(
            Location location,
            String path
    ) {

        Location first =
                loadLocation(
                        path + ".pos1"
                );

        Location second =
                loadLocation(
                        path + ".pos2"
                );

        if (first == null
                ||
                second == null
                ||
                first.getWorld()
                        !=
                        second.getWorld()
                ||
                location.getWorld()
                        !=
                        first.getWorld()) {

            return false;
        }

        return location.getX()
                >=
                Math.min(
                        first.getBlockX(),
                        second.getBlockX()
                )
                        -
                        0.35
                &&
                location.getX()
                        <=
                        Math.max(
                                first.getBlockX(),
                                second.getBlockX()
                        )
                                +
                                1.35
                &&
                location.getY()
                        >=
                        Math.min(
                                first.getBlockY(),
                                second.getBlockY()
                        )
                                -
                                0.35
                &&
                location.getY()
                        <=
                        Math.max(
                                first.getBlockY(),
                                second.getBlockY()
                        )
                                +
                                1.35
                &&
                location.getZ()
                        >=
                        Math.min(
                                first.getBlockZ(),
                                second.getBlockZ()
                        )
                                -
                                0.35
                &&
                location.getZ()
                        <=
                        Math.max(
                                first.getBlockZ(),
                                second.getBlockZ()
                        )
                                +
                                1.35;
    }

    private Location getGateWallCenter() {

        Location first =
                loadLocation(
                        GATE_WALL + ".pos1"
                );

        Location second =
                loadLocation(
                        GATE_WALL + ".pos2"
                );

        if (first == null
                ||
                second == null
                ||
                first.getWorld()
                        !=
                        second.getWorld()) {

            return null;
        }

        return new Location(
                first.getWorld(),
                (
                        first.getX()
                                +
                                second.getX()
                )
                        /
                        2.0,
                (
                        first.getY()
                                +
                                second.getY()
                )
                        /
                        2.0,
                (
                        first.getZ()
                                +
                                second.getZ()
                )
                        /
                        2.0
        );
    }

    private void phasePlayers(
            List<Player> players,
            Location destination,
            String title,
            String subtitle,
            int duration,
            Runnable whenDone
    ) {

        Map<UUID, Location> starts =
                new HashMap<>();

        Map<UUID, Location> ends =
                new HashMap<>();

        for (int i = 0;
             i < players.size();
             i++) {

            Player player =
                    players.get(
                            i
                    );

            starts.put(
                    player.getUniqueId(),
                    player.getLocation()
                            .clone()
            );

            double angle =
                    players.size()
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
                                    players.size();

            Location end =
                    destination.clone()
                            .add(
                                    Math.cos(
                                            angle
                                    )
                                            *
                                            3.5,
                                    0,
                                    Math.sin(
                                            angle
                                    )
                                            *
                                            3.5
                            );

            ends.put(
                    player.getUniqueId(),
                    end
            );

            plugin.getArcTasks().protect(player);

            player.sendTitle(
                    title,
                    subtitle,
                    8,
                    50,
                    12
            );
        }

        plugin.getArcTasks().track(new BukkitRunnable() {

            private int tick;

            @Override
            public void run() {

                tick++;

                double t =
                        Math.min(
                                1.0,
                                tick
                                        /
                                        (double) duration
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
                        players) {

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

                    Location next =
                            new Location(
                                    end.getWorld(),
                                    lerp(
                                            start.getX(),
                                            end.getX(),
                                            eased
                                    ),
                                    lerp(
                                            start.getY(),
                                            end.getY(),
                                            eased
                                    ),
                                    lerp(
                                            start.getZ(),
                                            end.getZ(),
                                            eased
                                    ),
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

                if (tick
                        <
                        duration) {

                    return;
                }

                cancel();

                for (Player player :
                        players) {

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

                    player.setFallDistance(
                            0
                    );

                    plugin.getArcTasks().release(player);
                }

                if (whenDone != null) {

                    whenDone.run();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L));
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

    /*
     * ========================================
     * PERSISTENCE
     * ========================================
     */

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

        plugin.getConfig()
                .set(
                        path + ".yaw",
                        (double) location.getYaw()
                );

        plugin.getConfig()
                .set(
                        path + ".pitch",
                        (double) location.getPitch()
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
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                path + ".yaw",
                                0
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                path + ".pitch",
                                0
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

    public void stopTransitions() {
        stagingTeleportTriggered = false;
        bossDropTriggered = false;
        firstWallClicks.clear();
    }

    public void resetStoryState() {

        gateActive =
                false;

        gateOpened =
                false;

        stagingTeleportTriggered =
                false;

        bossDropTriggered =
                false;

        participants.clear();

        firstWallClicks.clear();

        plugin.getConfig()
                .set(
                        ACTIVE,
                        false
                );

        plugin.getConfig()
                .set(
                        GATE_OPEN,
                        false
                );

        plugin.getConfig()
                .set(
                        IN_NETHER,
                        false
                );

        plugin.getConfig()
                .set(
                        COMPLETE,
                        false
                );

        /*
         * All four configured locations are preserved:
         * gate wall, staging destination, boss drop wall,
         * and boss arena.
         */
        plugin.saveConfig();
    }
}
