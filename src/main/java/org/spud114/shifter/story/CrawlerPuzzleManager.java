package org.spud114.shifter.story;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Interlude between the four Crawler spawners and Boss 1.
 *
 * 1. Four numbered papers are thrown into the configured 4x4 wall.
 * 2. The wall announces each accepted number.
 * 3. Players type the four-number sequence in chat.
 * 4. Correct answer destroys three block layers behind the wall.
 * 5. A second invisible trigger wall starts the phase-down into Boss 1.
 */
public class CrawlerPuzzleManager
        implements Listener {

    private static final String BASE =
            "story.crawler-puzzle";

    private static final String CODE_WALL =
            BASE + ".code-wall";

    private static final String DROP_WALL =
            BASE + ".drop-wall";

    private static final String CONFIG_SOLVED =
            BASE + ".solved";

    private static final String CONFIG_ACTIVE =
            BASE + ".active";

    private final Shifter plugin;

    private final NamespacedKey setterTypeKey;

    private final NamespacedKey codePaperKey;

    private final Map<UUID, Location> firstClicks =
            new HashMap<>();

    private final Set<UUID> participants =
            new HashSet<>();

    private final List<Integer> acceptedNumbers =
            new ArrayList<>();

    private boolean active;

    private boolean dropTriggered;

    public CrawlerPuzzleManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        this.setterTypeKey =
                new NamespacedKey(
                        plugin,
                        "crawler_puzzle_setter"
                );

        this.codePaperKey =
                new NamespacedKey(
                        plugin,
                        "crawler_code_paper"
                );

        this.active =
                plugin.getConfig()
                        .getBoolean(
                                CONFIG_ACTIVE,
                                false
                        );
    }

    /*
     * ========================================
     * SETUP ITEMS
     * ========================================
     */

    public void giveCodeWallSetter(
            Player player
    ) {

        giveSetter(
                player,
                "codewall",
                "§6§lCode Wall Setter",
                List.of(
                        "§7Right-click corner 1.",
                        "§7Right-click corner 2.",
                        "§7This defines the invisible 4x4",
                        "§7paper-detection wall."
                )
        );
    }

    public void giveDropWallSetter(
            Player player
    ) {

        giveSetter(
                player,
                "dropwall",
                "§5§lBoss Drop Wall Setter",
                List.of(
                        "§7Right-click corner 1.",
                        "§7Right-click corner 2.",
                        "§7The first player crossing it",
                        "§7phases everyone into Boss 1."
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
                        setterTypeKey,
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

        String type =
                getSetterType(
                        event.getItem()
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
                    "§cPuzzle setup sticks are OP-only."
            );

            return;
        }

        Location click =
                event.getClickedBlock()
                        .getLocation();

        handleTwoClickWall(
                player,
                type,
                click
        );
    }

    private void handleTwoClickWall(
            Player player,
            String type,
            Location click
    ) {

        UUID playerId =
                player.getUniqueId();

        Location first =
                firstClicks.get(
                        playerId
                );

        if (first == null) {

            firstClicks.put(
                    playerId,
                    click.clone()
            );

            player.sendMessage(
                    "§ePosition 1 set. Right-click the opposite corner."
            );

            return;
        }

        if (first.getWorld()
                !=
                click.getWorld()) {

            firstClicks.remove(
                    playerId
            );

            player.sendMessage(
                    "§cBoth corners must be in the same world."
            );

            return;
        }

        String path =
                type.equals(
                        "codewall"
                )
                        ?
                        CODE_WALL
                        :
                        DROP_WALL;

        saveLocation(
                path + ".pos1",
                first
        );

        saveLocation(
                path + ".pos2",
                click
        );

        Vector inward =
                getWallInwardDirection(
                        first,
                        click,
                        player.getLocation()
                                .getDirection()
                );

        plugin.getConfig()
                .set(
                        path + ".inward-x",
                        inward.getX()
                );

        plugin.getConfig()
                .set(
                        path + ".inward-z",
                        inward.getZ()
                );

        plugin.saveConfig();

        firstClicks.remove(
                playerId
        );

        player.sendMessage(
                "§a"
                        +
                        (
                                type.equals(
                                        "codewall"
                                )
                                        ?
                                        "Code wall"
                                        :
                                        "Boss drop wall"
                        )
                        +
                        " saved."
        );
    }

    private String getSetterType(
            ItemStack item
    ) {

        if (item == null
                ||
                item.getType()
                        !=
                        Material.STICK) {

            return null;
        }

        ItemMeta meta =
                item.getItemMeta();

        if (meta == null) {
            return null;
        }

        return meta.getPersistentDataContainer()
                .get(
                        setterTypeKey,
                        PersistentDataType.STRING
                );
    }

    /*
     * ========================================
     * PUZZLE START
     * ========================================
     */

    public void beginPuzzle(
            Collection<UUID> playerIds
    ) {

        participants.clear();

        participants.addAll(
                playerIds
        );

        acceptedNumbers.clear();

        active =
                true;

        dropTriggered =
                false;

        plugin.getConfig()
                .set(
                        CONFIG_ACTIVE,
                        true
                );

        plugin.getConfig()
                .set(
                        CONFIG_SOLVED,
                        false
                );

        plugin.saveConfig();

        broadcast(
                "§6§lTHE SPAWNERS ARE SILENT."
        );

        broadcast(
                "§7Four numbered fragments are required at the sealed wall."
        );
    }

    /*
     * ========================================
     * DEBUG CODE PAPERS
     * ========================================
     */

    public void giveCodePapers(
            Player player
    ) {

        acceptedNumbers.clear();

        List<Integer> numbers =
                new ArrayList<>(
                        List.of(
                                1,
                                2,
                                3,
                                4,
                                5,
                                6,
                                7,
                                8,
                                9
                        )
                );

        Collections.shuffle(
                numbers
        );

        for (int i = 0;
             i < 4;
             i++) {

            int number =
                    numbers.get(
                            i
                    );

            ItemStack paper =
                    new ItemStack(
                            Material.PAPER
                    );

            ItemMeta meta =
                    paper.getItemMeta();

            if (meta == null) {
                continue;
            }

            meta.setDisplayName(
                    "§f§l"
                            +
                            number
            );

            meta.setLore(
                    List.of(
                            "§7A numbered fragment.",
                            "§8Throw it into the sealed wall."
                    )
            );

            meta.getPersistentDataContainer()
                    .set(
                            codePaperKey,
                            PersistentDataType.INTEGER,
                            number
                    );

            paper.setItemMeta(
                    meta
            );

            player.getInventory()
                    .addItem(
                            paper
                    );
        }

        player.sendMessage(
                "§aFour numbered papers given."
        );
    }

    /*
     * ========================================
     * TICK
     * ========================================
     */

    public void tick() {

        if (!active) {
            return;
        }

        detectCodePapers();

        if (plugin.getConfig()
                .getBoolean(
                        CONFIG_SOLVED,
                        false
                )
                &&
                !dropTriggered) {

            detectDropWallCrossing();
        }
    }

    private void detectCodePapers() {

        if (acceptedNumbers.size()
                >=
                4) {

            return;
        }

        WallBounds bounds =
                loadWallBounds(
                        CODE_WALL
                );

        if (bounds == null) {
            return;
        }

        for (Item item :
                new ArrayList<>(
                        bounds.world()
                                .getEntitiesByClass(
                                        Item.class
                                )
                )) {

            if (!bounds.contains(
                    item.getLocation()
            )) {

                continue;
            }

            ItemStack stack =
                    item.getItemStack();

            if (stack.getType()
                    !=
                    Material.PAPER) {

                continue;
            }

            ItemMeta meta =
                    stack.getItemMeta();

            if (meta == null) {
                continue;
            }

            Integer number =
                    meta.getPersistentDataContainer()
                            .get(
                                    codePaperKey,
                                    PersistentDataType.INTEGER
                            );

            if (number == null) {
                continue;
            }

            item.remove();

            acceptedNumbers.add(
                    number
            );

            broadcast(
                    "§6["
                            +
                            acceptedNumbers.size()
                            +
                            "/4] §fThe wall accepts the number §e"
                            +
                            number
                            +
                            "§f."
            );

            bounds.world()
                    .playSound(
                            item.getLocation(),
                            Sound.BLOCK_CHISELED_BOOKSHELF_INSERT,
                            1.3f,
                            0.8f
                    );

            if (acceptedNumbers.size()
                    ==
                    4) {

                broadcast(
                        "§cThe wall is waiting for the sequence."
                );

                broadcast(
                        "§7Say the four numbers in chat with no spaces."
                );
            }
        }
    }

    /*
     * ========================================
     * CHAT ANSWER
     * ========================================
     */

    @EventHandler
    public void onChat(
            AsyncPlayerChatEvent event
    ) {

        if (!active
                ||
                acceptedNumbers.size()
                        !=
                        4
                ||
                plugin.getConfig()
                        .getBoolean(
                                CONFIG_SOLVED,
                                false
                        )) {

            return;
        }

        String normalized =
                event.getMessage()
                        .replaceAll(
                                "[^0-9]",
                                ""
                        );

        if (normalized.length()
                !=
                4) {

            return;
        }

        StringBuilder expected =
                new StringBuilder();

        for (Integer number :
                acceptedNumbers) {

            expected.append(
                    number
            );
        }

        if (!normalized.equals(
                expected.toString()
        )) {

            Bukkit.getScheduler()
                    .runTask(
                            plugin,
                            () -> {

                                broadcast(
                                        "§4Incorrect sequence."
                                );

                                event.getPlayer()
                                        .playSound(
                                                event.getPlayer()
                                                        .getLocation(),
                                                Sound.BLOCK_VAULT_REJECT_REWARDED_PLAYER,
                                                1.0f,
                                                0.8f
                                        );
                            }
                    );

            return;
        }

        plugin.getConfig()
                .set(
                        CONFIG_SOLVED,
                        true
                );

        plugin.saveConfig();

        Bukkit.getScheduler()
                .runTask(
                        plugin,
                        () -> {

                            broadcast(
                                    "§a§lTHE SEQUENCE IS ACCEPTED."
                            );

                            destroyThreeLayersBehindCodeWall();
                        }
                );
    }

    /*
     * ========================================
     * WALL DESTRUCTION
     * ========================================
     */

    private void destroyThreeLayersBehindCodeWall() {

        WallBounds bounds =
                loadWallBounds(
                        CODE_WALL
                );

        if (bounds == null) {
            return;
        }

        Vector inward =
                loadInwardDirection(
                        CODE_WALL
                );

        if (inward == null) {
            return;
        }

        World world =
                bounds.world();

        for (int x = bounds.minX();
             x <= bounds.maxX();
             x++) {

            for (int y = bounds.minY();
                 y <= bounds.maxY();
                 y++) {

                for (int z = bounds.minZ();
                     z <= bounds.maxZ();
                     z++) {

                    for (int layer = 1;
                         layer <= 3;
                         layer++) {

                        int targetX =
                                x
                                        +
                                        (int) inward.getX()
                                                *
                                                layer;

                        int targetZ =
                                z
                                        +
                                        (int) inward.getZ()
                                                *
                                                layer;

                        Block block =
                                world.getBlockAt(
                                        targetX,
                                        y,
                                        targetZ
                                );

                        if (block.getType()
                                ==
                                Material.BEDROCK) {

                            continue;
                        }

                        block.setType(
                                Material.AIR,
                                false
                        );
                    }

                    world.spawnParticle(
                            Particle.EXPLOSION,
                            new Location(
                                    world,
                                    x + 0.5,
                                    y + 0.5,
                                    z + 0.5
                            ),
                            2,
                            0.3,
                            0.3,
                            0.3,
                            0.02
                    );
                }
            }
        }

        Location center =
                bounds.center();

        world.playSound(
                center,
                Sound.ENTITY_GENERIC_EXPLODE,
                3.0f,
                0.75f
        );
    }

    /*
     * ========================================
     * SECOND WALL -> BOSS 1
     * ========================================
     */

    private void detectDropWallCrossing() {

        WallBounds bounds =
                loadWallBounds(
                        DROP_WALL
                );

        if (bounds == null) {
            return;
        }

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (!bounds.contains(
                    player.getLocation()
            )) {

                continue;
            }

            dropTriggered =
                    true;

            participants.add(
                    player.getUniqueId()
            );

            plugin.getLavaCrawlerBossManager()
                    .phasePlayersAndStart(
                            participants
                    );

            return;
        }
    }

    /*
     * ========================================
     * WALL HELPERS
     * ========================================
     */

    private record WallBounds(
            World world,
            int minX,
            int maxX,
            int minY,
            int maxY,
            int minZ,
            int maxZ
    ) {

        boolean contains(
                Location location
        ) {

            if (location.getWorld()
                    !=
                    world) {

                return false;
            }

            double x =
                    location.getX();

            double y =
                    location.getY();

            double z =
                    location.getZ();

            return x >= minX - 0.35
                    &&
                    x <= maxX + 1.35
                    &&
                    y >= minY - 0.35
                    &&
                    y <= maxY + 1.35
                    &&
                    z >= minZ - 0.35
                    &&
                    z <= maxZ + 1.35;
        }

        Location center() {

            return new Location(
                    world,
                    (
                            minX
                                    +
                                    maxX
                    )
                            /
                            2.0
                            +
                            0.5,
                    (
                            minY
                                    +
                                    maxY
                    )
                            /
                            2.0
                            +
                            0.5,
                    (
                            minZ
                                    +
                                    maxZ
                    )
                            /
                            2.0
                            +
                            0.5
            );
        }
    }

    private WallBounds loadWallBounds(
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
                        second.getWorld()) {

            return null;
        }

        return new WallBounds(
                first.getWorld(),
                Math.min(
                        first.getBlockX(),
                        second.getBlockX()
                ),
                Math.max(
                        first.getBlockX(),
                        second.getBlockX()
                ),
                Math.min(
                        first.getBlockY(),
                        second.getBlockY()
                ),
                Math.max(
                        first.getBlockY(),
                        second.getBlockY()
                ),
                Math.min(
                        first.getBlockZ(),
                        second.getBlockZ()
                ),
                Math.max(
                        first.getBlockZ(),
                        second.getBlockZ()
                )
        );
    }

    private Vector getWallInwardDirection(
            Location first,
            Location second,
            Vector playerFacing
    ) {

        if (first.getBlockX()
                ==
                second.getBlockX()) {

            return new Vector(
                    playerFacing.getX()
                            >=
                            0
                            ?
                            1
                            :
                            -1,
                    0,
                    0
            );
        }

        if (first.getBlockZ()
                ==
                second.getBlockZ()) {

            return new Vector(
                    0,
                    0,
                    playerFacing.getZ()
                            >=
                            0
                            ?
                            1
                            :
                            -1
            );
        }

        /*
         * If setup isn't perfectly one-block-thick, use the
         * dominant facing direction.
         */
        if (Math.abs(
                playerFacing.getX()
        )
                >=
                Math.abs(
                        playerFacing.getZ()
                )) {

            return new Vector(
                    playerFacing.getX()
                            >=
                            0
                            ?
                            1
                            :
                            -1,
                    0,
                    0
            );
        }

        return new Vector(
                0,
                0,
                playerFacing.getZ()
                        >=
                        0
                        ?
                        1
                        :
                        -1
        );
    }

    private Vector loadInwardDirection(
            String path
    ) {

        if (!plugin.getConfig()
                .contains(
                        path + ".inward-x"
                )) {

            return null;
        }

        return new Vector(
                plugin.getConfig()
                        .getDouble(
                                path + ".inward-x"
                        ),
                0,
                plugin.getConfig()
                        .getDouble(
                                path + ".inward-z"
                        )
        );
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

    private void broadcast(
            String message
    ) {

        for (UUID playerId :
                participants) {

            Player player =
                    Bukkit.getPlayer(
                            playerId
                    );

            if (player != null
                    &&
                    player.isOnline()) {

                player.sendMessage(
                        message
                );
            }
        }
    }

    public void resetStoryState() {

        active =
                false;

        dropTriggered =
                false;

        participants.clear();

        acceptedNumbers.clear();

        firstClicks.clear();

        plugin.getConfig()
                .set(
                        CONFIG_ACTIVE,
                        false
                );

        plugin.getConfig()
                .set(
                        CONFIG_SOLVED,
                        false
                );

        /*
         * Configured wall geometry is intentionally preserved.
         */
        plugin.saveConfig();
    }
}
