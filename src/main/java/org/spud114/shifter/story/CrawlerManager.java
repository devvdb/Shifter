package org.spud114.shifter.story;

import org.bukkit.*;
import org.bukkit.block.Block;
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
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spud114.shifter.Shifter;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

public class CrawlerManager implements Listener {

    private static final String BASE = "story.crawler";
    private static final String LAIR = BASE + ".lair-entrance";
    private static final String WALL = BASE + ".elevator-wall";
    private static final String SPAWNERS = BASE + ".spawners";
    private static final String CHAMBER = BASE + ".boss-chamber";
    private static final String COMPLETED = BASE + ".completed";
    private static final String REPLAY_READY_AT = BASE + ".replay-ready-at";
    private static final long REPLAY_COOLDOWN_MILLIS = 20L * 60L * 1000L;
    private static final double REPLAY_SUPPLY_CHANCE = 0.35;
    private static final double REPLAY_RELIC_CHANCE = 0.00005;

    private static final String TAG = "shifter_crawler";
    private static final String TAG_SPAWNER = "shifter_crawler_spawner";
    private static final String TAG_BOSS = "shifter_crawler_boss";

    private static final double CRAWLER_HP = 20.0;
    private static final double CRAWLER_SPEED = 0.22;
    private static final double CRAWLER_RANGE = 55.0;
    /*
     * Packs are still exactly five Crawlers, but the previous
     * 5-second cadence/35-active cap flooded the arena.
     *
     * Now there can be at most two packs alive at once.
     */
    private static final int PACK_SIZE = 5;
    private static final int WAVE_INTERVAL = 20 * 12;
    private static final int MAX_CRAWLERS = 10;
    private static final double CRAWLER_MELEE = 4.0;
    private static final double GRAB_CHANCE = 0.38;

    private static final double SPAWNER_HP = 60.0;

    private static final double BOSS_SCALE = 5.5;
    private static final double BOSS_HP = 900.0;
    private static final double BOSS_RADIUS = 15.0;
    private static final double BOSS_CENTER_Y = 9.0;
    private static final int BOSS_ORBIT_TICKS = 20 * 12;
    private static final int BOSS_DESCENT_TICKS = 34;
    private static final int BOSS_STUN_TICKS = 20 * 8;
    private static final double BOSS_REPEL_SPEED = 1.35;
    private static final double BOSS_WALL_RADIUS = 15.5;
    private static final double BOSS_BOW_DAMAGE = 8.0;
    private static final double BOSS_CROSSBOW_DAMAGE = 12.0;

    private static final int FLYER_COUNT = 3;
    private static final double FLYER_SPEED = 0.55;
    private static final double FLYER_HP = 20.0;

    /*
     * The three airborne attackers are HEADS ONLY.
     * They orbit the Great Crawler before breaking formation.
     */
    private static final int FLYER_ORBIT_TICKS = 20 * 3;
    private static final double FLYER_ORBIT_RADIUS = 5.75;
    private static final double FLYER_ORBIT_HEIGHT = 2.4;
    private static final double FLYER_ORBIT_SPEED = 0.15;

    /*
     * Normal Crawlers can transition from floor to a solid
     * vertical surface and climb it like spiders.
     */
    private static final int FORCED_WALL_CLIMB_TICKS = 26;
    private static final double WALL_ATTACH_DISTANCE = 0.85;
    private static final double WALL_FACE_OFFSET = 0.04;

    private record ModelPart(
            Material material,
            double tx, double ty, double tz,
            double sx, double sy, double sz,
            double yaw,
            int legGroup,
            int legDepth
    ) {}

    /*
     * Exact 14-part model from the supplied summon.
     * Boss uses the same model multiplied by 5.5.
     */
    private static final List<ModelPart> MODEL = List.of(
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

    private enum BossState {
        ORBIT, DESCENT, GROUND, REPEL, STUNNED, DYING, DEAD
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

    private static final class Visual {

        final List<RenderedPart> parts =
                new ArrayList<>();

        Interaction hitbox;

        Location origin;

        Location lastRenderedOrigin;

        final double scale;

        float yaw;

        /*
         * Direction pointing OUT from the surface the spider
         * is attached to.
         *
         * Floor = (0,1,0)
         * Wall  = +/-X or +/-Z
         *
         * The boss uses radial normals on the sphere.
         */
        Vector surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        CrawlerLeg[] legs;

        int nextLegIndex;

        boolean proceduralEnabled =
                true;

        boolean terrainSnap =
                true;

        boolean headOnly;

        Visual(
                Location origin,
                double scale
        ) {

            this.origin =
                    origin.clone();

            this.lastRenderedOrigin =
                    origin.clone();

            this.scale =
                    scale;
        }
    }

    private static final class Crawler {

        final Visual visual;

        double health =
                CRAWLER_HP;

        UUID latched;

        UUID pendingTarget;

        int pendingTicks;

        int cooldown;

        /*
         * When a floor Crawler finds a wall directly between
         * itself and the target, it deliberately climbs up for
         * a short time so it can crest the obstacle instead of
         * simply flattening its movement vector.
         */
        int forcedWallClimbTicks;

        Crawler(
                Visual visual
        ) {

            this.visual =
                    visual;
        }
    }

    private static final class Flyer {

        final Visual visual;

        double health =
                FLYER_HP;

        UUID target;

        int cooldown;

        int orbitTicks;

        double orbitAngle;

        boolean attacking;

        Flyer(
                Visual visual
        ) {

            this.visual =
                    visual;
        }
    }

    private static final class Spawner {
        final int index;
        final Location location;
        BlockDisplay display;
        Interaction hitbox;
        double health = SPAWNER_HP;
        boolean firstHit;
        boolean destroyed;

        Spawner(int index, Location location) {
            this.index = index;
            this.location = location.clone();
        }
    }

    private static final class Boss {
        final Visual visual;
        double health = BOSS_HP;
        BossState state = BossState.ORBIT;
        double orbitAngle;
        int stateTicks;
        Location descentStart;
        Vector repelDirection;
        double gait;
        BossBar bar;

        Boss(Visual visual) {
            this.visual = visual;
        }
    }

    private final Shifter plugin;
    private final ShifterStoryManager storyManager;
    private final NamespacedKey setterTypeKey;
    private final NamespacedKey setterIndexKey;
    private final NamespacedKey projectileKey;

    private final Map<UUID, Location> firstWallClicks = new HashMap<>();
    private final Map<Integer, Spawner> spawners = new HashMap<>();
    private final Map<UUID, Integer> spawnerHitboxes = new HashMap<>();
    private final Map<UUID, Crawler> crawlerHitboxes = new HashMap<>();
    private final Map<UUID, Flyer> flyerHitboxes = new HashMap<>();
    private final List<Crawler> crawlers = new ArrayList<>();
    private final List<Flyer> flyers = new ArrayList<>();
    private final Set<UUID> encounterPlayers = new HashSet<>();
    private final Set<UUID> elevatorUsed = new HashSet<>();

    private Boss boss;
    private boolean waveActive;
    private boolean transitioning;
    private int tick;
    private int nextWave;

    public CrawlerManager(Shifter plugin) {
        this.plugin = plugin;
        this.storyManager = plugin.getStoryManager();
        this.setterTypeKey = new NamespacedKey(plugin, "crawler_setter_type");
        this.setterIndexKey = new NamespacedKey(plugin, "crawler_setter_index");
        this.projectileKey = new NamespacedKey(plugin, "crawler_projectile");
    }

    /* =========================================================
       SETUP STICKS
       ========================================================= */

    public void giveLairSetter(Player player) {
        giveSetter(player, "lair", 0,
                "§5§lCrawler Lair Entrance Setter",
                List.of("§7Right-click where Story Compass 5", "§7should point."));
    }

    public void giveElevatorWallSetter(Player player) {
        giveSetter(player, "wall", 0,
                "§8§lCrawler Elevator Wall Setter",
                List.of("§7Right-click corner 1.", "§7Right-click corner 2.",
                        "§7Keep X or Z the same", "§7for a one-block-thick rectangle."));
    }

    public void giveSpawnerSetter(Player player, int index) {
        if (index < 1 || index > 4) return;
        giveSetter(player, "spawner", index,
                "§4§lCrawler Spawner " + index + " Setter",
                List.of("§7Right-click the block below", "§7Spawner " + index + "."));
    }

    public void giveChamberSetter(Player player) {
        giveSetter(player, "chamber", 0,
                "§4§lCrawler Boss Chamber Setter",
                List.of("§7Right-click the floor at", "§7the chamber center."));
    }

    private void giveSetter(Player player, String type, int index, String name, List<String> lore) {
        ItemStack item = new ItemStack(Material.STICK);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        meta.setDisplayName(name);
        meta.setLore(lore);
        meta.getPersistentDataContainer().set(setterTypeKey, PersistentDataType.STRING, type);
        if (index > 0) {
            meta.getPersistentDataContainer().set(setterIndexKey, PersistentDataType.INTEGER, index);
        }
        item.setItemMeta(meta);

        var leftovers = player.getInventory().addItem(item);
        for (ItemStack extra : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), extra);
        }
    }

    @EventHandler
    public void onSetterUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || event.getAction() != Action.RIGHT_CLICK_BLOCK
                || event.getClickedBlock() == null) {
            return;
        }

        String type = setterType(event.getItem());
        if (type == null) return;

        event.setCancelled(true);

        Player player = event.getPlayer();
        if (!player.isOp()) {
            player.sendMessage("§cCrawler setup sticks are OP-only.");
            return;
        }

        Location click = event.getClickedBlock().getLocation();

        switch (type) {
            case "lair" -> {
                Location target = click.clone().add(.5, 1, .5);
                target.setYaw(player.getLocation().getYaw());
                target.setPitch(0);
                saveLocation(LAIR, target);
                player.sendMessage("§aCrawler lair entrance saved at " + fmt(target));
            }
            case "wall" -> handleWallClick(player, click);
            case "spawner" -> {
                Integer index = setterIndex(event.getItem());
                if (index == null || index < 1 || index > 4) return;

                Location target = click.clone().add(.5, 1.5, .5);
                saveLocation(SPAWNERS + "." + index, target);
                spawnOrReplaceSpawner(index, target);
                player.sendMessage("§aCrawler Spawner " + index + " saved at " + fmt(target));
            }
            case "chamber" -> {
                Location target = click.clone().add(.5, 1, .5);
                target.setYaw(player.getLocation().getYaw());
                target.setPitch(0);
                saveLocation(CHAMBER, target);
                player.sendMessage("§aCrawler boss chamber saved at " + fmt(target));
            }
        }
    }

    private void handleWallClick(Player player, Location click) {
        UUID id = player.getUniqueId();
        Location first = firstWallClicks.get(id);

        if (first == null) {
            firstWallClicks.put(id, click.clone());
            player.sendMessage("§eElevator wall position 1 set at " + fmt(click));
            player.sendMessage("§eRight-click the opposite corner.");
            return;
        }

        if (first.getWorld() != click.getWorld()) {
            firstWallClicks.remove(id);
            player.sendMessage("§cBoth wall positions must be in the same world.");
            return;
        }

        saveLocation(WALL + ".pos1", first);
        saveLocation(WALL + ".pos2", click);
        firstWallClicks.remove(id);

        player.sendMessage("§aCrawler elevator wall completed.");
        if (first.getBlockX() != click.getBlockX()
                && first.getBlockZ() != click.getBlockZ()) {
            player.sendMessage("§6For exactly one-block thickness, keep either X or Z the same.");
        }
    }

    private String setterType(ItemStack item) {
        if (item == null || item.getType() != Material.STICK) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(setterTypeKey, PersistentDataType.STRING);
    }

    private Integer setterIndex(ItemStack item) {
        if (item == null) return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return null;
        return meta.getPersistentDataContainer().get(setterIndexKey, PersistentDataType.INTEGER);
    }

    public Location getLairEntrance() {
        return loadLocation(LAIR);
    }

    /* =========================================================
       ELEVATOR
       ========================================================= */

    @EventHandler
    public void onMove(PlayerMoveEvent event) {
        if (boss != null) return;
        if (event.getTo() == null) return;

        Player player = event.getPlayer();
        if (elevatorUsed.contains(player.getUniqueId())) return;

        if (plugin.getStoryArcManager().isArcOne()
                && plugin.getConfig().getBoolean(COMPLETED, false)) {
            return;
        }

        if (plugin.getStoryArcManager().isPostArcOne()
                && isReplayCoolingDown()) {
            return;
        }

        if (!insideElevatorWall(event.getTo())) return;

        beginElevator(player);
    }

    private boolean insideElevatorWall(Location location) {
        Location a = loadLocation(WALL + ".pos1");
        Location b = loadLocation(WALL + ".pos2");

        if (a == null || b == null || a.getWorld() != b.getWorld()
                || location.getWorld() != a.getWorld()) {
            return false;
        }

        double minX = Math.min(a.getBlockX(), b.getBlockX()) - .35;
        double maxX = Math.max(a.getBlockX(), b.getBlockX()) + 1.35;
        double minY = Math.min(a.getBlockY(), b.getBlockY()) - .25;
        double maxY = Math.max(a.getBlockY(), b.getBlockY()) + 1.25;
        double minZ = Math.min(a.getBlockZ(), b.getBlockZ()) - .35;
        double maxZ = Math.max(a.getBlockZ(), b.getBlockZ()) + 1.35;

        return location.getX() >= minX && location.getX() <= maxX
                && location.getY() >= minY && location.getY() <= maxY
                && location.getZ() >= minZ && location.getZ() <= maxZ;
    }

    private void beginElevator(Player player) {
        UUID id = player.getUniqueId();

        elevatorUsed.add(id);
        encounterPlayers.add(id);

        if (!waveActive) startWaveEncounter();

        Location start = player.getLocation().clone();
        Location end = elevatorDestination(start);

        plugin.getArcTasks().protect(player);
        player.setFallDistance(0);

        player.sendTitle("§8§lDESCENT", "§7Something below is moving...", 5, 40, 10);
        player.playSound(player.getLocation(), Sound.BLOCK_PISTON_EXTEND, 1.2f, .55f);

        plugin.getArcTasks().track(new BukkitRunnable() {
            int step;
            static final int DURATION = 72;

            @Override
            public void run() {
                if (!player.isOnline()) {
                    plugin.getArcTasks().release(player);
                    cancel();
                    return;
                }

                step++;
                double t = Math.min(1.0, step / (double) DURATION);

                // ease-out cubic: fast start, smooth stop
                double eased = 1.0 - Math.pow(1.0 - t, 3.0);

                double x = lerp(start.getX(), end.getX(), eased);
                double y = lerp(start.getY(), end.getY(), eased);
                double z = lerp(start.getZ(), end.getZ(), eased);

                // small circular shake that fades away at both ends
                double r = .38 * Math.sin(Math.PI * t);
                double angle = step * .62;

                Location next = new Location(
                        end.getWorld(),
                        x + Math.cos(angle) * r,
                        y,
                        z + Math.sin(angle) * r,
                        start.getYaw(),
                        start.getPitch()
                );

                player.teleport(next);
                player.setFallDistance(0);

                if (step % 3 == 0) {
                    player.getWorld().spawnParticle(
                            Particle.SCULK_SOUL,
                            player.getLocation().clone().add(0, 1, 0),
                            3, .4, .5, .4, .01
                    );
                }

                if (step < DURATION) return;

                cancel();
                player.teleport(end);
                player.setFallDistance(0);
                plugin.getArcTasks().release(player);
                player.playSound(player.getLocation(), Sound.BLOCK_PISTON_CONTRACT, 1.1f, .65f);
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    private Location elevatorDestination(Location start) {
        World world = start.getWorld();

        double preferred = waveArenaY();
        int yStart = (int) Math.floor(Math.min(start.getY() - 6, preferred + 8));

        for (int y = yStart; y >= world.getMinHeight() + 2; y--) {
            Block floor = world.getBlockAt(start.getBlockX(), y, start.getBlockZ());
            Block feet = world.getBlockAt(start.getBlockX(), y + 1, start.getBlockZ());
            Block head = world.getBlockAt(start.getBlockX(), y + 2, start.getBlockZ());

            if (floor.getType().isSolid() && feet.isPassable() && head.isPassable()) {
                return new Location(
                        world,
                        start.getBlockX() + .5,
                        y + 1.0,
                        start.getBlockZ() + .5,
                        start.getYaw(),
                        start.getPitch()
                );
            }
        }

        return start.clone().subtract(0, 12, 0);
    }

    private double waveArenaY() {
        double sum = 0;
        int count = 0;

        for (int i = 1; i <= 4; i++) {
            Location loc = loadLocation(SPAWNERS + "." + i);
            if (loc != null) {
                sum += loc.getY();
                count++;
            }
        }

        if (count > 0) return sum / count;

        Location lair = getLairEntrance();
        return lair == null ? 0 : lair.getY() - 12;
    }

    /* =========================================================
       WAVES
       ========================================================= */

    public boolean debugWaveStart(Player player) {
        if (boss != null) return false;
        if (!allSpawnersConfigured()) {
            player.sendMessage("§cConfigure all four Crawler spawners first.");
            return false;
        }

        encounterPlayers.add(player.getUniqueId());
        startWaveEncounter();
        return true;
    }

    private void startWaveEncounter() {
        if (waveActive) return;

        if (!allSpawnersConfigured()) {
            plugin.getLogger().warning("Crawler wave start blocked: all four spawners are not configured.");
            return;
        }

        if (plugin.getStoryArcManager().isArcOne()) {

            plugin.getConfig().set(COMPLETED, false);
            plugin.saveConfig();
        }

        ensureSpawnerVisuals();

        waveActive = true;
        nextWave = tick + 10;

        forEachEncounterPlayer(player -> {
            player.sendTitle("§4§lCRAWLERS", "§7Destroy the four red spawners.", 8, 50, 12);
            player.playSound(player.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1.8f, .65f);
        });
    }

    public void tick() {
        tick++;

        if (plugin.getStoryArcManager().isPostArcOne()
                && tick % 20 == 0
                && !waveActive && boss == null
                && !isReplayCoolingDown()
                && spawners.isEmpty()) {

            ensureSpawnerVisuals();
        }

        if (waveActive && !transitioning && boss == null && tick >= nextWave) {
            spawnPack();
            nextWave = tick + WAVE_INTERVAL;
        }

        tickCrawlers();
        tickFlyers();
        tickBoss();
    }

    private void spawnPack() {
        if (crawlers.size() >= MAX_CRAWLERS) return;

        List<Spawner> live = liveSpawners();
        if (live.isEmpty()) return;

        Spawner source = live.get(ThreadLocalRandom.current().nextInt(live.size()));

        for (int i = 0; i < PACK_SIZE && crawlers.size() < MAX_CRAWLERS; i++) {
            Location loc = source.location.clone().add(
                    ThreadLocalRandom.current().nextDouble(-2.2, 2.2),
                    -.8,
                    ThreadLocalRandom.current().nextDouble(-2.2, 2.2)
            );

            loc = snapGround(loc);

            Visual visual = spawnVisual(loc, 1.0, false);
            Crawler crawler = new Crawler(visual);

            crawlerHitboxes.put(visual.hitbox.getUniqueId(), crawler);
            crawlers.add(crawler);

            loc.getWorld().spawnParticle(
                    Particle.SMOKE,
                    loc.clone().add(0, .8, 0),
                    8, .4, .3, .4, .02
            );
        }
    }

    private void tickCrawlers() {

        Iterator<Crawler> iterator =
                crawlers.iterator();

        while (iterator.hasNext()) {

            Crawler crawler =
                    iterator.next();

            if (!crawler.visual.hitbox
                    .isValid()) {

                iterator.remove();

                continue;
            }

            if (crawler.cooldown
                    >
                    0) {

                crawler.cooldown--;
            }

            if (crawler.latched
                    !=
                    null) {

                tickLatched(
                        crawler
                );

                /*
                 * While attached to somebody the spider is
                 * riding the host rather than taking steps.
                 */
                crawler.visual.proceduralEnabled =
                        false;

                updateVisual(
                        crawler.visual,
                        0,
                        new Vector()
                );

                continue;
            }

            crawler.visual.proceduralEnabled =
                    true;

            if (crawler.pendingTicks
                    >
                    0) {

                crawler.pendingTicks--;

                if (crawler.pendingTicks
                        ==
                        0) {

                    resolveCrawlerAttack(
                            crawler
                    );
                }
            }

            Player target =
                    closestEncounterPlayer(
                            crawler.visual.origin,
                            CRAWLER_RANGE
                    );

            if (target == null) {

                updateVisual(
                        crawler.visual,
                        0,
                        new Vector()
                );

                continue;
            }

            double distance =
                    target.getLocation()
                            .distance(
                                    crawler.visual.origin
                            );

            if (distance
                    >
                    0.05) {

                moveCrawlerAcrossSurfaces(
                        crawler,
                        target
                );
            }

            /*
             * The visual update now computes the ACTUAL body
             * movement since last render and feeds it into the
             * same planted-foot gait used by the Walker.
             */
            updateVisual(
                    crawler.visual,
                    0,
                    new Vector()
            );

            if (distance
                    <=
                    3.1
                    &&
                    crawler.cooldown
                            <=
                            0
                    &&
                    crawler.pendingTicks
                            <=
                            0) {

                push(
                        target,
                        crawler.visual.origin,
                        0.82,
                        0.24
                );

                crawler.pendingTarget =
                        target.getUniqueId();

                crawler.pendingTicks =
                        10;

                crawler.cooldown =
                        35;
            }
        }
    }

    private void resolveCrawlerAttack(Crawler crawler) {
        UUID id = crawler.pendingTarget;
        crawler.pendingTarget = null;
        if (id == null) return;

        Player target = Bukkit.getPlayer(id);
        if (target == null || !target.isOnline()
                || target.getWorld() != crawler.visual.origin.getWorld()) {
            return;
        }

        if (target.getLocation().distanceSquared(crawler.visual.origin) > 25.0) return;

        if (ThreadLocalRandom.current().nextDouble() < GRAB_CHANCE) {
            crawler.latched = target.getUniqueId();
            target.sendTitle("§4§lCRAWLER LATCHED", "§cAnother player must hit it off you!", 4, 35, 8);
            target.playSound(target.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, 1.4f, .55f);
            return;
        }

        target.damage(CRAWLER_MELEE);
        target.playSound(target.getLocation(), Sound.ENTITY_SPIDER_HURT, 1.0f, .75f);
    }

    private void tickLatched(Crawler crawler) {
        Player host = Bukkit.getPlayer(crawler.latched);

        if (host == null || !host.isOnline()) {
            crawler.latched = null;
            return;
        }

        Vector forward = host.getLocation().getDirection();
        forward.setY(0);
        if (forward.lengthSquared() < .001) forward = new Vector(0, 0, 1);
        forward.normalize();

        Vector right = new Vector(-forward.getZ(), 0, forward.getX());

        crawler.visual.origin = host.getLocation().clone()
                .add(right.multiply(.55))
                .add(0, 1.15, 0);

        crawler.visual.yaw = host.getLocation().getYaw();

        host.addPotionEffect(new PotionEffect(
                PotionEffectType.WITHER, 30, 0, false, false, true
        ));

        host.addPotionEffect(new PotionEffect(
                PotionEffectType.SLOWNESS, 30, 3, false, false, true
        ));

        if (tick % 20 == 0) host.damage(1.0);
    }

    private void knockLatchedCrawlerOff(Crawler crawler, Player helper) {
        Player host = Bukkit.getPlayer(crawler.latched);
        crawler.latched = null;

        if (host != null && host.isOnline()) {
            Vector away = host.getLocation().getDirection().setY(0).multiply(-1);
            if (away.lengthSquared() < .001) away = new Vector(1, 0, 0);
            away.normalize().multiply(1.5);

            crawler.visual.origin =
                    snapGround(
                            host.getLocation()
                                    .clone()
                                    .add(
                                            away
                                    )
                    );

            crawler.visual.surfaceNormal =
                    new Vector(
                            0,
                            1,
                            0
                    );

            crawler.visual.proceduralEnabled =
                    true;

            crawler.visual.terrainSnap =
                    true;

            reinitializeLegs(
                    crawler.visual
            );

            host.sendMessage("§aThe Crawler was knocked off you!");
        }

        if (helper != null) {
            helper.sendMessage("§aYou knocked the Crawler loose.");
        }
    }

    /* =========================================================
       SPAWNERS
       ========================================================= */

    private void ensureSpawnerVisuals() {
        for (int i = 1; i <= 4; i++) {
            Location loc = loadLocation(SPAWNERS + "." + i);
            if (loc == null) continue;

            Spawner existing = spawners.get(i);
            if (existing == null || existing.destroyed
                    || existing.display == null || !existing.display.isValid()) {
                spawnOrReplaceSpawner(i, loc);
            }
        }
    }

    private void spawnOrReplaceSpawner(int index, Location location) {
        removeSpawner(index);

        Spawner spawner = new Spawner(index, location);

        BlockDisplay display = location.getWorld().spawn(location, BlockDisplay.class);
        tag(display);
        display.addScoreboardTag(TAG_SPAWNER);
        display.setGravity(false);
        display.setInvulnerable(true);
        display.setTeleportDuration(1);
        display.setBlock(Material.NETHERITE_BLOCK.createBlockData());
        setCenteredScale(display, 1.0f);
        display.setGlowing(true);
        display.setGlowColorOverride(Color.RED);
        spawner.display = display;

        Interaction hitbox = location.getWorld().spawn(
                location.clone().add(0, -.75, 0),
                Interaction.class
        );
        tag(hitbox);
        hitbox.addScoreboardTag(TAG_SPAWNER);
        hitbox.setInteractionWidth(1.6f);
        hitbox.setInteractionHeight(1.6f);
        hitbox.setResponsive(true);
        hitbox.setSilent(true);
        spawner.hitbox = hitbox;

        spawners.put(index, spawner);
        spawnerHitboxes.put(hitbox.getUniqueId(), index);
    }

    private void firstSpawnerHit(Spawner spawner) {
        if (spawner.firstHit) return;
        spawner.firstHit = true;

        for (int i = 0; i < 4; i++) {
            double a = Math.PI * 2.0 * i / 4.0;
            spawner.location.getWorld().strikeLightningEffect(
                    spawner.location.clone().add(Math.cos(a) * 2.6, 0, Math.sin(a) * 2.6)
            );
        }

        spawner.location.getWorld().playSound(
                spawner.location,
                Sound.ENTITY_LIGHTNING_BOLT_THUNDER,
                1.5f,
                1.25f
        );
    }

    private void damageSpawner(Spawner spawner, Player player, double damage) {
        if (spawner.destroyed) return;

        firstSpawnerHit(spawner);
        spawner.health = Math.max(0, spawner.health - damage);

        player.sendMessage(
                "§4Spawner " + spawner.index + ": §f"
                        + (int) Math.ceil(spawner.health) + "/" + (int) SPAWNER_HP
        );

        spawner.location.getWorld().spawnParticle(
                Particle.DAMAGE_INDICATOR,
                spawner.location,
                8, .6, .6, .6, .05
        );

        if (spawner.health <= 0) destroySpawner(spawner);
    }

    private void destroySpawner(Spawner spawner) {
        spawner.destroyed = true;

        if (spawner.display != null && spawner.display.isValid()) spawner.display.remove();

        if (spawner.hitbox != null) {
            spawnerHitboxes.remove(spawner.hitbox.getUniqueId());
            if (spawner.hitbox.isValid()) spawner.hitbox.remove();
        }

        spawner.location.getWorld().spawnParticle(
                Particle.EXPLOSION_EMITTER,
                spawner.location,
                2, .5, .5, .5, 0
        );

        spawner.location.getWorld().playSound(
                spawner.location,
                Sound.ENTITY_GENERIC_EXPLODE,
                1.5f,
                1.1f
        );

        if (liveSpawners()
                .isEmpty()) {

            if (plugin.getStoryArcManager()
                    .isPostArcOne()) {

                completeReplayEncounter();
                return;
            }

            /*
             * ========================================
             * NEW POST-SPAWNER FLOW
             * ========================================
             *
             * The old spherical Great Crawler no longer begins
             * here.
             *
             * Four destroyed spawners now lead into the numbered
             * paper / code-wall puzzle. Boss 1 begins only after
             * that puzzle and the second trigger wall.
             */
            waveActive =
                    false;

            removeNormalCrawlers();

            plugin.getCrawlerPuzzleManager()
                    .beginPuzzle(
                            new HashSet<>(
                                    encounterPlayers
                            )
                    );
        }
    }

    /* =========================================================
       SWORD DAMAGE
       ========================================================= */

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        UUID id = event.getEntity().getUniqueId();

        Integer spawnerIndex = spawnerHitboxes.get(id);
        if (spawnerIndex != null) {
            event.setCancelled(true);
            if (!(event.getDamager() instanceof Player player)) return;

            double damage = swordDamage(player.getInventory().getItemInMainHand().getType());
            if (damage <= 0) {
                player.sendMessage("§cUse a sword against Crawler spawners.");
                return;
            }

            Spawner spawner = spawners.get(spawnerIndex);
            if (spawner != null && boss == null) damageSpawner(spawner, player, damage);
            return;
        }

        Crawler crawler = crawlerHitboxes.get(id);
        if (crawler != null) {
            event.setCancelled(true);
            if (!(event.getDamager() instanceof Player player)) return;

            double damage = swordDamage(player.getInventory().getItemInMainHand().getType());
            if (damage <= 0) {
                player.sendMessage("§cCrawlers can only be damaged with a sword.");
                return;
            }

            if (crawler.latched != null) {
                if (crawler.latched.equals(player.getUniqueId())) {
                    player.sendMessage("§cYou cannot reach the Crawler latched onto you. Someone else must hit it off.");
                    return;
                }
                knockLatchedCrawlerOff(crawler, player);
            }

            crawler.health = Math.max(0, crawler.health - damage);
            if (crawler.health <= 0) killCrawler(crawler);
            return;
        }

        Flyer flyer = flyerHitboxes.get(id);
        if (flyer != null) {
            event.setCancelled(true);
            if (!(event.getDamager() instanceof Player player)) return;

            double damage = swordDamage(player.getInventory().getItemInMainHand().getType());
            if (damage <= 0) {
                player.sendMessage("§cFlying Crawlers can only be damaged with a sword.");
                return;
            }

            flyer.health = Math.max(0, flyer.health - damage);
            if (flyer.health <= 0) killFlyer(flyer);
            return;
        }

        if (boss != null && boss.visual.hitbox != null
                && boss.visual.hitbox.getUniqueId().equals(id)) {
            event.setCancelled(true);
            if (!(event.getDamager() instanceof Player player)) return;

            if (boss.state != BossState.STUNNED) {
                player.sendMessage("§cRepel the Great Crawler into the chamber wall before swords can hurt it.");
                return;
            }

            double damage = swordDamage(player.getInventory().getItemInMainHand().getType());
            if (damage <= 0) {
                player.sendMessage("§cUse a sword while the Great Crawler is stunned.");
                return;
            }

            damageBoss(damage);
        }
    }

    private double swordDamage(Material material) {
        return switch (material) {
            case WOODEN_SWORD, GOLDEN_SWORD -> 5.0;
            case STONE_SWORD -> 7.0;
            case IRON_SWORD -> 9.0;
            case DIAMOND_SWORD -> 11.0;
            case NETHERITE_SWORD -> 13.0;
            default -> 0.0;
        };
    }

    /* =========================================================
       TRANSITION TO BOSS
       ========================================================= */

    private void beginBossTransition() {
        if (transitioning) return;

        transitioning = true;
        waveActive = false;
        removeNormalCrawlers();

        Location chamber = loadLocation(CHAMBER);
        if (chamber == null) {
            transitioning = false;
            forEachEncounterPlayer(p ->
                    p.sendMessage("§cCrawler boss chamber is not configured. Use /shift item setcrawlerchamber."));
            return;
        }

        List<Player> players = onlineEncounterPlayers();

        if (players.isEmpty()) {
            transitioning = false;
            spawnBoss(chamber);
            return;
        }

        Map<UUID, Location> starts = new HashMap<>();
        Map<UUID, Location> ends = new HashMap<>();

        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            starts.put(player.getUniqueId(), player.getLocation().clone());

            double angle = players.size() <= 1 ? 0 : Math.PI * 2.0 * i / players.size();
            ends.put(
                    player.getUniqueId(),
                    chamber.clone().add(Math.cos(angle) * 4.0, 0, Math.sin(angle) * 4.0)
            );

            plugin.getArcTasks().protect(player);
            player.sendTitle("§4§lTHE NEST OPENS", "§7The floor gives way beneath you.", 6, 45, 10);
        }

        plugin.getArcTasks().track(new BukkitRunnable() {
            int step;
            static final int DURATION = 70;

            @Override
            public void run() {
                step++;
                double t = Math.min(1.0, step / (double) DURATION);
                double eased = t * t * (3.0 - 2.0 * t);

                for (Player player : players) {
                    if (!player.isOnline()) continue;

                    Location start = starts.get(player.getUniqueId());
                    Location end = ends.get(player.getUniqueId());
                    if (start == null || end == null) continue;

                    double r = Math.sin(Math.PI * t) * .45;
                    double a = step * .48;

                    Location next = new Location(
                            chamber.getWorld(),
                            lerp(start.getX(), end.getX(), eased) + Math.cos(a) * r,
                            lerp(start.getY(), end.getY(), eased),
                            lerp(start.getZ(), end.getZ(), eased) + Math.sin(a) * r,
                            end.getYaw(),
                            end.getPitch()
                    );

                    player.teleport(next);
                    player.setFallDistance(0);

                    if (step % 3 == 0) {
                        player.getWorld().spawnParticle(
                                Particle.SCULK_SOUL,
                                player.getLocation().clone().add(0, 1, 0),
                                4, .4, .6, .4, .02
                        );
                    }
                }

                if (step < DURATION) return;

                cancel();

                for (Player player : players) {
                    if (!player.isOnline()) continue;
                    Location end = ends.get(player.getUniqueId());
                    if (end != null) player.teleport(end);
                    plugin.getArcTasks().release(player);
                    player.setFallDistance(0);
                }

                transitioning = false;
                spawnBoss(chamber);
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    /* =========================================================
       GREAT CRAWLER
       ========================================================= */

    public boolean debugStartBoss(
            Player player
    ) {

        /*
         * Compatibility shim:
         * /shift debug crawlerboss now means the NEW Lava
         * Crawler rather than the retired spherical boss.
         */
        return plugin.getLavaCrawlerBossManager()
                .debugStartBoss(
                        player
                );
    }

    // The original crawlerboss action remains a Lava Crawler alias.
    public void debugStartGreatCrawler(Player player) {
        if (!plugin.getStoryArcManager().isPostArcOne()) return;
        if (waveActive || transitioning || boss != null || isReplayCoolingDown()) {
            player.sendMessage("§cThe Crawler encounter is active or cooling down.");
            return;
        }
        Location chamber = loadLocation(CHAMBER);
        if (chamber == null || chamber.getWorld() != player.getWorld()) {
            player.sendMessage("§cA configured Crawler boss chamber in this world is required.");
            return;
        }
        encounterPlayers.add(player.getUniqueId());
        spawnBoss(chamber);
    }

    private void spawnBoss(Location chamberFloor) {
        removeBoss();

        Location center = sphereCenter(chamberFloor);
        Location start = orbitPoint(center, 0);

        Visual visual = spawnVisual(start, BOSS_SCALE, true);
        boss = new Boss(visual);

        boss.bar = Bukkit.createBossBar(
                "THE GREAT CRAWLER",
                BarColor.RED,
                BarStyle.SEGMENTED_10
        );
        boss.bar.setVisible(true);
        updateBossBar();

        forEachEncounterPlayer(player -> {
            player.sendTitle("§4§lTHE GREAT CRAWLER", "§7The walls are alive.", 8, 55, 12);
            player.playSound(player.getLocation(), Sound.ENTITY_WARDEN_EMERGE, 2.0f, .75f);
        });
    }

    private void tickBoss() {
        if (boss == null) return;

        boss.gait += .28;
        boss.stateTicks++;

        switch (boss.state) {
            case ORBIT -> tickBossOrbit();
            case DESCENT -> tickBossDescent();
            case GROUND -> tickBossGround();
            case REPEL -> tickBossRepel();
            case STUNNED -> tickBossStunned();
            case DYING -> tickBossDying();
            case DEAD -> {}
        }

        if (boss != null && boss.state != BossState.DEAD) {
            updateVisual(boss.visual, boss.gait, new Vector());
            updateBossBar();
        }
    }

    private void tickBossOrbit() {
        Location chamber = loadLocation(CHAMBER);
        if (chamber == null) return;

        Location center = sphereCenter(chamber);
        double previous = boss.orbitAngle;

        boss.orbitAngle = Math.min(
                Math.PI * 2,
                Math.PI * 2 * boss.stateTicks / BOSS_ORBIT_TICKS
        );

        Location next = orbitPoint(center, boss.orbitAngle);
        Location old = orbitPoint(center, previous);
        Vector movement = next.toVector().subtract(old.toVector());

        boss.visual.origin =
                next;

        Vector radial =
                next.toVector()
                        .subtract(
                                center.toVector()
                        );

        if (radial.lengthSquared()
                >
                0.001) {

            boss.visual.surfaceNormal =
                    radial.normalize();
        }

        boss.visual.terrainSnap =
                false;

        boss.visual.proceduralEnabled =
                true;

        if (movement.lengthSquared()
                >
                .001) {

            boss.visual.yaw =
                    yaw(
                            movement
                    );
        }

        if (tick % 3 == 0) renderSphere(center);
        checkBossProjectiles();

        if (boss.stateTicks >= BOSS_ORBIT_TICKS) {
            boss.state = BossState.DESCENT;
            boss.stateTicks = 0;
            boss.descentStart = boss.visual.origin.clone();

            forEachEncounterPlayer(p ->
                    p.sendMessage("§4The Great Crawler leaves the wall!"));
        }
    }

    private void tickBossDescent() {
        Location chamber = loadLocation(CHAMBER);
        if (chamber == null) return;

        double t = Math.min(1.0, boss.stateTicks / (double) BOSS_DESCENT_TICKS);
        double eased = t * t * (3.0 - 2.0 * t);

        Location start = boss.descentStart;
        Location end = chamber;

        boss.visual.origin = new Location(
                chamber.getWorld(),
                lerp(start.getX(), end.getX(), eased),
                lerp(start.getY(), end.getY(), eased) + Math.sin(Math.PI * t) * 3.5,
                lerp(start.getZ(), end.getZ(), eased)
        );

        if (boss.stateTicks < BOSS_DESCENT_TICKS) return;

        boss.visual.origin =
                chamber.clone();

        boss.visual.surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        boss.visual.terrainSnap =
                true;

        reinitializeLegs(
                boss.visual
        );

        boss.state =
                BossState.GROUND;
        boss.stateTicks = 0;
        spawnFlyers();

        chamber.getWorld().playSound(chamber, Sound.ENTITY_WARDEN_STEP, 2.5f, .55f);

        forEachEncounterPlayer(player -> {
            player.sendMessage("§bTechnician: use The Magnet to REPEL the Great Crawler into the wall!");
            player.sendMessage("§7Three flying Crawlers are hunting the group.");
        });
    }

    private void tickBossGround() {

        boss.visual.surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        boss.visual.terrainSnap =
                true;

        Player target = closestEncounterPlayer(boss.visual.origin, 60);
        if (target == null) return;

        Vector move = target.getLocation().toVector().subtract(boss.visual.origin.toVector());
        move.setY(0);

        if (move.lengthSquared() <= .001) return;

        move.normalize().multiply(.11);
        boss.visual.origin = boss.visual.origin.clone().add(move);
        boss.visual.yaw = yaw(move);
    }

    /*
     * DrifterManager delegates the Technician's Magnet here first.
     */
    public boolean tryUseMagnet(Player technician) {
        if (boss == null || boss.state != BossState.GROUND) return false;
        if (technician.getWorld() != boss.visual.origin.getWorld()) return false;

        if (technician.getLocation().distanceSquared(boss.visual.origin) > 30 * 30) {
            technician.sendMessage("§cMove within 30 blocks of the Great Crawler.");
            return true;
        }

        Vector repel = boss.visual.origin.toVector()
                .subtract(technician.getLocation().toVector());
        repel.setY(0);

        if (repel.lengthSquared() < .001) {
            repel = technician.getLocation().getDirection().setY(0);
        }
        if (repel.lengthSquared() < .001) repel = new Vector(1, 0, 0);

        boss.repelDirection = repel.normalize();
        boss.state = BossState.REPEL;
        boss.stateTicks = 0;

        glow(boss.visual, true, Color.AQUA);

        technician.sendMessage("§b§lMAGNET REPULSION!");
        technician.playSound(
                technician.getLocation(),
                Sound.BLOCK_BEACON_ACTIVATE,
                1.8f,
                1.5f
        );

        return true;
    }

    private void tickBossRepel() {

        boss.visual.surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        boss.visual.terrainSnap =
                true;

        Location chamber = loadLocation(CHAMBER);
        if (chamber == null || boss.repelDirection == null) return;

        boss.visual.origin = boss.visual.origin.clone()
                .add(boss.repelDirection.clone().multiply(BOSS_REPEL_SPEED));
        boss.visual.yaw = yaw(boss.repelDirection);

        Vector horizontal = boss.visual.origin.toVector().subtract(chamber.toVector());
        horizontal.setY(0);

        if (horizontal.length() < BOSS_WALL_RADIUS) return;

        boss.state = BossState.STUNNED;
        boss.stateTicks = 0;
        boss.repelDirection = null;

        glow(boss.visual, true, Color.ORANGE);

        boss.visual.origin.getWorld().spawnParticle(
                Particle.EXPLOSION_EMITTER,
                boss.visual.origin,
                3, 2, 2, 2, 0
        );

        boss.visual.origin.getWorld().playSound(
                boss.visual.origin,
                Sound.BLOCK_ANVIL_LAND,
                3.0f,
                .55f
        );

        forEachEncounterPlayer(p ->
                p.sendMessage("§6§lTHE GREAT CRAWLER HIT THE WALL! §fUse swords!"));
    }

    private void tickBossStunned() {

        boss.visual.surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        boss.visual.terrainSnap =
                true;

        if (tick % 4 == 0) {
            boss.visual.origin.getWorld().spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    boss.visual.origin,
                    18, 3, 3, 3, .05
            );
        }

        if (boss.stateTicks < BOSS_STUN_TICKS) return;

        removeFlyers();
        glow(boss.visual, false, null);
        boss.state = BossState.ORBIT;
        boss.stateTicks = 0;
        boss.orbitAngle = 0;
    }

    private void damageBoss(double damage) {
        if (boss == null) return;

        boss.health = Math.max(0, boss.health - damage);

        boss.visual.origin.getWorld().spawnParticle(
                Particle.DAMAGE_INDICATOR,
                boss.visual.origin,
                16, 2, 2, 2, .05
        );

        boss.visual.origin.getWorld().playSound(
                boss.visual.origin,
                Sound.ENTITY_SPIDER_HURT,
                1.8f,
                .6f
        );

        if (boss.health <= 0) beginBossDeath();
    }

    private void beginBossDeath() {
        if (boss == null || boss.state == BossState.DYING || boss.state == BossState.DEAD) return;

        boss.state = BossState.DYING;
        boss.stateTicks = 0;
        removeFlyers();
        glow(boss.visual, true, Color.RED);
    }

    private void tickBossDying() {
        boss.visual.origin = boss.visual.origin.clone().add(0, .09, 0);

        if (tick % 2 == 0) {
            boss.visual.origin.getWorld().spawnParticle(
                    Particle.LAVA,
                    boss.visual.origin,
                    6, 2, 2, 2, .03
            );
        }

        if (boss.stateTicks < 50) return;
        finishBossDeath();
    }

    private void finishBossDeath() {
        if (boss == null) return;

        Location death = boss.visual.origin.clone();

        death.getWorld().spawnParticle(
                Particle.EXPLOSION_EMITTER,
                death,
                8, 4, 4, 4, 0
        );

        death.getWorld().playSound(
                death,
                Sound.ENTITY_WARDEN_DEATH,
                4.0f,
                .75f
        );

        forEachEncounterPlayer(player -> {
            player.sendTitle(
                    "§6§lTHE GREAT CRAWLER HAS FALLEN",
                    "§7The nest is silent.",
                    8, 60, 15
            );

            giveBossReward(
                    player
            );
        });

        /*
         * RETIRED GREAT-CRAWLER FINALE:
         *
         * Story Compass 6 and the final Matrix message are no
         * longer issued by this retired boss path.
         *
         * The real progression is now:
         * Crawler spawners -> code puzzle -> Lava Crawler
         * -> Nether Boss 2 -> Compass 6 / final Matrix message.
         */

        if (plugin.getStoryArcManager().isArcOne()) {
            plugin.getConfig().set(COMPLETED, true);
            plugin.saveConfig();
        }

        Boss dead = boss;
        boss = null;
        removeBossVisual(dead);
        encounterPlayers.clear();

        waveActive = false;
        transitioning = false;
        removeNormalCrawlers();
        removeFlyers();
    }

    private void giveBossReward(Player player) {
        var leftovers = player.getInventory().addItem(
                new ItemStack(Material.TOTEM_OF_UNDYING, 1),
                new ItemStack(Material.GOLDEN_APPLE, 2)
        );

        for (ItemStack item : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), item);
        }

        player.sendMessage("§6Nest reward: §f1 Totem of Undying + 2 Golden Apples.");
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.5f, 1.0f);
    }

    /* =========================================================
       RANGED BOSS DAMAGE
       ========================================================= */

    @EventHandler
    public void onShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player)) return;

        ItemStack weapon = event.getBow();
        if (weapon == null) return;

        byte type;
        if (weapon.getType() == Material.BOW) type = 1;
        else if (weapon.getType() == Material.CROSSBOW) type = 2;
        else return;

        event.getProjectile().getPersistentDataContainer().set(
                projectileKey,
                PersistentDataType.BYTE,
                type
        );
    }

    private void checkBossProjectiles() {
        if (boss == null || boss.state != BossState.ORBIT) return;

        World world = boss.visual.origin.getWorld();
        double radius = 5.5;

        for (AbstractArrow arrow : new ArrayList<>(world.getEntitiesByClass(AbstractArrow.class))) {
            Byte type = arrow.getPersistentDataContainer().get(
                    projectileKey,
                    PersistentDataType.BYTE
            );

            if (type == null) continue;
            if (arrow.getLocation().distanceSquared(boss.visual.origin) > radius * radius) continue;

            damageBoss(type == (byte) 2 ? BOSS_CROSSBOW_DAMAGE : BOSS_BOW_DAMAGE);
            arrow.remove();
        }
    }

    /* =========================================================
       THREE FLYING CRAWLERS
       ========================================================= */

    private void spawnFlyers() {

        removeFlyers();

        Location chamber =
                loadLocation(
                        CHAMBER
                );

        if (chamber == null) {
            return;
        }

        List<Player> players =
                onlineEncounterPlayers();

        Location orbitCenter =
                boss == null
                        ?
                        chamber.clone()
                        :
                        boss.visual.origin
                                .clone();

        for (int i = 0;
             i < FLYER_COUNT;
             i++) {

            double angle =
                    Math.PI
                            *
                            2.0
                            *
                            i
                            /
                            FLYER_COUNT;

            Location location =
                    orbitCenter.clone()
                            .add(
                                    Math.cos(
                                            angle
                                    )
                                            *
                                            FLYER_ORBIT_RADIUS,
                                    FLYER_ORBIT_HEIGHT,
                                    Math.sin(
                                            angle
                                    )
                                            *
                                            FLYER_ORBIT_RADIUS
                            );

            /*
             * HEAD ONLY:
             *
             * no Netherite legs at all. Only the two Resin
             * Brick body/head pieces from the supplied model.
             */
            Visual visual =
                    spawnHeadVisual(
                            location
                    );

            Flyer flyer =
                    new Flyer(
                            visual
                    );

            flyer.orbitAngle =
                    angle;

            if (!players.isEmpty()) {

                flyer.target =
                        players.get(
                                        i
                                                %
                                                players.size()
                                )
                                .getUniqueId();
            }

            flyers.add(
                    flyer
            );

            flyerHitboxes.put(
                    visual.hitbox
                            .getUniqueId(),
                    flyer
            );
        }

        if (boss != null) {

            boss.visual.origin
                    .getWorld()
                    .playSound(
                            boss.visual.origin,
                            Sound.BLOCK_RESPAWN_ANCHOR_CHARGE,
                            1.8f,
                            0.65f
                    );
        }
    }

    private void tickFlyers() {

        Iterator<Flyer> iterator =
                flyers.iterator();

        while (iterator.hasNext()) {

            Flyer flyer =
                    iterator.next();

            if (!flyer.visual.hitbox
                    .isValid()) {

                iterator.remove();

                continue;
            }

            if (flyer.cooldown
                    >
                    0) {

                flyer.cooldown--;
            }

            /*
             * ====================================
             * FORMATION ORBIT
             * ====================================
             *
             * For the first three seconds the three Resin
             * heads circle the Great Crawler as one formation.
             */
            if (!flyer.attacking) {

                flyer.orbitTicks++;

                flyer.orbitAngle +=
                        FLYER_ORBIT_SPEED;

                Location center;

                if (boss != null) {

                    center =
                            boss.visual.origin
                                    .clone();

                } else {

                    Location chamber =
                            loadLocation(
                                    CHAMBER
                            );

                    if (chamber == null) {

                        flyerHitboxes.remove(
                                flyer.visual.hitbox
                                        .getUniqueId()
                        );

                        removeVisual(
                                flyer.visual
                        );

                        iterator.remove();

                        continue;
                    }

                    center =
                            chamber;
                }

                Location next =
                        center.clone()
                                .add(
                                        Math.cos(
                                                flyer.orbitAngle
                                        )
                                                *
                                                FLYER_ORBIT_RADIUS,
                                        FLYER_ORBIT_HEIGHT
                                                +
                                                Math.sin(
                                                        flyer.orbitTicks
                                                                *
                                                                0.20
                                                )
                                                        *
                                                        0.35,
                                        Math.sin(
                                                flyer.orbitAngle
                                        )
                                                *
                                                FLYER_ORBIT_RADIUS
                                );

                Vector movement =
                        next.toVector()
                                .subtract(
                                        flyer.visual.origin
                                                .toVector()
                                );

                flyer.visual.origin =
                        next;

                if (movement.lengthSquared()
                        >
                        0.001) {

                    flyer.visual.yaw =
                            yaw(
                                    movement
                            );
                }

                updateVisual(
                        flyer.visual,
                        0,
                        movement
                );

                if (flyer.orbitTicks
                        >=
                        FLYER_ORBIT_TICKS) {

                    flyer.attacking =
                            true;

                    Player target =
                            randomEncounterPlayer(
                                    flyer.visual.origin
                                            .getWorld()
                            );

                    if (target != null) {

                        flyer.target =
                                target.getUniqueId();
                    }

                    flyer.visual.origin
                            .getWorld()
                            .spawnParticle(
                                    Particle.ELECTRIC_SPARK,
                                    flyer.visual.origin,
                                    12,
                                    0.5,
                                    0.5,
                                    0.5,
                                    0.04
                            );

                    flyer.visual.origin
                            .getWorld()
                            .playSound(
                                    flyer.visual.origin,
                                    Sound.ENTITY_PHANTOM_FLAP,
                                    1.25f,
                                    1.35f
                            );
                }

                continue;
            }

            /*
             * ====================================
             * ATTACK
             * ====================================
             */

            Player target =
                    Bukkit.getPlayer(
                            flyer.target
                    );

            if (target == null
                    ||
                    !target.isOnline()
                    ||
                    target.getWorld()
                            !=
                            flyer.visual.origin
                                    .getWorld()) {

                target =
                        randomEncounterPlayer(
                                flyer.visual.origin
                                        .getWorld()
                        );

                flyer.target =
                        target == null
                                ?
                                null
                                :
                                target.getUniqueId();
            }

            if (target == null) {

                updateVisual(
                        flyer.visual,
                        0,
                        new Vector()
                );

                continue;
            }

            Location destination =
                    target.getLocation()
                            .clone()
                            .add(
                                    0,
                                    1.2,
                                    0
                            );

            Vector direction =
                    destination.toVector()
                            .subtract(
                                    flyer.visual.origin
                                            .toVector()
                            );

            double distance =
                    direction.length();

            if (distance
                    >
                    0.05) {

                Vector movement =
                        direction.normalize()
                                .multiply(
                                        Math.min(
                                                FLYER_SPEED,
                                                distance
                                        )
                                );

                flyer.visual.origin =
                        flyer.visual.origin
                                .clone()
                                .add(
                                        movement
                                );

                flyer.visual.yaw =
                        yaw(
                                movement
                        );

                updateVisual(
                        flyer.visual,
                        0,
                        movement
                );
            }

            if (distance
                    <=
                    2.3
                    &&
                    flyer.cooldown
                            <=
                            0) {

                push(
                        target,
                        flyer.visual.origin,
                        1.05,
                        0.38
                );

                target.damage(
                        4.0
                );

                flyer.cooldown =
                        24;

                Player nextTarget =
                        randomEncounterPlayer(
                                flyer.visual.origin
                                        .getWorld()
                        );

                flyer.target =
                        nextTarget == null
                                ?
                                null
                                :
                                nextTarget.getUniqueId();
            }
        }
    }

    /* =========================================================
       MODEL + PROCEDURAL LEGS
       ========================================================= */

    private Visual spawnVisual(
            Location origin,
            double scale,
            boolean bossModel
    ) {

        Visual visual =
                new Visual(
                        origin,
                        scale
                );

        visual.terrainSnap =
                !bossModel;

        visual.headOnly =
                false;

        World world =
                origin.getWorld();

        for (ModelPart definition :
                MODEL) {

            BlockDisplay display =
                    world.spawn(
                            origin,
                            BlockDisplay.class
                    );

            tag(
                    display
            );

            if (bossModel) {

                display.addScoreboardTag(
                        TAG_BOSS
                );
            }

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

            visual.parts.add(
                    new RenderedPart(
                            definition,
                            display
                    )
            );
        }

        Interaction hitbox =
                world.spawn(
                        origin,
                        Interaction.class
                );

        tag(
                hitbox
        );

        if (bossModel) {

            hitbox.addScoreboardTag(
                    TAG_BOSS
            );
        }

        hitbox.setInteractionWidth(
                (float) Math.max(
                        1.8,
                        2.1
                                *
                                scale
                )
        );

        hitbox.setInteractionHeight(
                (float) Math.max(
                        1.6,
                        2.0
                                *
                                scale
                )
        );

        hitbox.setResponsive(
                true
        );

        hitbox.setSilent(
                true
        );

        visual.hitbox =
                hitbox;

        initializeProceduralLegs(
                visual
        );

        updateVisual(
                visual,
                0,
                new Vector()
        );

        return visual;
    }

    /*
     * ========================================
     * HEAD-ONLY FLYER
     * ========================================
     */

    private Visual spawnHeadVisual(
            Location origin
    ) {

        Visual visual =
                new Visual(
                        origin,
                        1.0
                );

        visual.headOnly =
                true;

        visual.proceduralEnabled =
                false;

        visual.terrainSnap =
                false;

        World world =
                origin.getWorld();

        for (ModelPart definition :
                MODEL) {

            if (definition.legGroup()
                    !=
                    -1) {

                continue;
            }

            BlockDisplay display =
                    world.spawn(
                            origin,
                            BlockDisplay.class
                    );

            tag(
                    display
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

            visual.parts.add(
                    new RenderedPart(
                            definition,
                            display
                    )
            );
        }

        Interaction hitbox =
                world.spawn(
                        origin,
                        Interaction.class
                );

        tag(
                hitbox
        );

        hitbox.setInteractionWidth(
                1.35f
        );

        hitbox.setInteractionHeight(
                1.35f
        );

        hitbox.setResponsive(
                true
        );

        hitbox.setSilent(
                true
        );

        visual.hitbox =
                hitbox;

        updateVisual(
                visual,
                0,
                new Vector()
        );

        return visual;
    }

    /*
     * ========================================
     * EXACT WALKER-STYLE PROCEDURAL GAIT
     * ========================================
     */

    private void initializeProceduralLegs(
            Visual visual
    ) {

        if (visual.headOnly) {
            return;
        }

        visual.legs =
                new CrawlerLeg[] {

                        new CrawlerLeg(
                                visual.origin
                                        .getWorld(),
                                new Vector(
                                        -0.875,
                                        0,
                                        -0.1875
                                ),
                                visual.scale
                        ),

                        new CrawlerLeg(
                                visual.origin
                                        .getWorld(),
                                new Vector(
                                        0.425625,
                                        0,
                                        0.81
                                ),
                                visual.scale
                        ),

                        new CrawlerLeg(
                                visual.origin
                                        .getWorld(),
                                new Vector(
                                        0.726875,
                                        0,
                                        -0.66625
                                ),
                                visual.scale
                        )
                };

        visual.nextLegIndex =
                0;

        reinitializeLegs(
                visual
        );
    }

    private void reinitializeLegs(
            Visual visual
    ) {

        if (visual.legs == null) {
            return;
        }

        Quaternionf bodyRotation =
                createBodyRotation(
                        visual
                );

        for (CrawlerLeg leg :
                visual.legs) {

            leg.initialize(
                    visual.origin,
                    bodyRotation,
                    visual.surfaceNormal,
                    visual.terrainSnap
            );
        }

        visual.lastRenderedOrigin =
                visual.origin.clone();
    }

    /*
     * This is copied structurally from Walker.updateLegGait():
     *
     * - while one leg is stepping, only that leg is allowed
     *   to continue its active step;
     * - when all legs are planted, only the next candidate
     *   can begin a new step;
     * - candidates rotate A -> B -> C.
     *
     * Therefore these are actual planted procedural feet,
     * not a sine-wave animation.
     */
    private void updateProceduralLegs(
            Visual visual,
            Vector movement
    ) {

        if (!visual.proceduralEnabled
                ||
                visual.legs == null
                ||
                visual.headOnly) {

            return;
        }

        Quaternionf bodyRotation =
                createBodyRotation(
                        visual
                );

        boolean somethingIsStepping =
                visual.legs[0].isStepping()
                        ||
                        visual.legs[1].isStepping()
                        ||
                        visual.legs[2].isStepping();

        if (somethingIsStepping) {

            for (CrawlerLeg leg :
                    visual.legs) {

                leg.tick(
                        visual.origin,
                        movement,
                        leg.isStepping(),
                        bodyRotation,
                        visual.surfaceNormal,
                        visual.terrainSnap
                );
            }

            return;
        }

        CrawlerLeg candidate =
                visual.legs[
                        visual.nextLegIndex
                        ];

        candidate.tick(
                visual.origin,
                movement,
                true,
                bodyRotation,
                visual.surfaceNormal,
                visual.terrainSnap
        );

        for (int i = 0;
             i < visual.legs.length;
             i++) {

            if (i
                    ==
                    visual.nextLegIndex) {

                continue;
            }

            visual.legs[i]
                    .tick(
                            visual.origin,
                            movement,
                            false,
                            bodyRotation,
                            visual.surfaceNormal,
                            visual.terrainSnap
                    );
        }

        visual.nextLegIndex =
                (
                        visual.nextLegIndex
                                +
                                1
                )
                        %
                        visual.legs.length;
    }

    private void updateVisual(
            Visual visual,
            double ignoredOldGait,
            Vector ignoredOldMovement
    ) {

        /*
         * Use REAL body displacement rather than an artificial
         * gait timer. The Walker's legs respond to where the
         * body actually moved, so the Crawler now does too.
         */
        Vector actualMovement =
                visual.origin
                        .toVector()
                        .subtract(
                                visual.lastRenderedOrigin
                                        .toVector()
                        );

        updateProceduralLegs(
                visual,
                actualMovement
        );

        Quaternionf bodyRotation =
                createBodyRotation(
                        visual
                );

        Vector[] legOffsets =
                new Vector[] {
                        new Vector(),
                        new Vector(),
                        new Vector()
                };

        if (visual.legs != null
                &&
                visual.proceduralEnabled) {

            for (int i = 0;
                 i < 3;
                 i++) {

                legOffsets[i] =
                        visual.legs[i]
                                .getModelOffset(
                                        visual.origin,
                                        bodyRotation
                                );
            }
        }

        for (RenderedPart rendered :
                visual.parts) {

            ModelPart definition =
                    rendered.definition;

            BlockDisplay display =
                    rendered.display;

            if (!display.isValid()) {
                continue;
            }

            /*
             * Rotate the ORIGINAL model translation as one
             * rigid spider body first.
             */
            Vector3f translated =
                    new Vector3f(
                            (float) (
                                    definition.tx()
                                            *
                                            visual.scale
                            ),
                            (float) (
                                    definition.ty()
                                            *
                                            visual.scale
                            ),
                            (float) (
                                    definition.tz()
                                            *
                                            visual.scale
                            )
                    );

            bodyRotation.transform(
                    translated
            );

            Vector articulatedOffset =
                    new Vector();

            if (definition.legGroup()
                    >=
                    0
                    &&
                    visual.legs != null
                    &&
                    visual.proceduralEnabled) {

                /*
                 * EXACTLY the WalkerModel articulation rule:
                 *
                 * foot = 100% logical foot offset
                 * hip  = 0%
                 *
                 * This model has four pieces per leg, hence:
                 *
                 * depth 0 = 1.000
                 * depth 1 = 0.667
                 * depth 2 = 0.333
                 * depth 3 = 0.000
                 */
                double chainPosition =
                        definition.legDepth()
                                /
                                3.0;

                double weight =
                        1.0
                                -
                                clamp01(
                                        chainPosition
                                );

                articulatedOffset =
                        legOffsets[
                                definition.legGroup()
                                ]
                                .clone()
                                .multiply(
                                        weight
                                );
            }

            Location location =
                    visual.origin
                            .clone()
                            .add(
                                    translated.x
                                            +
                                            articulatedOffset.getX(),
                                    translated.y
                                            +
                                            articulatedOffset.getY(),
                                    translated.z
                                            +
                                            articulatedOffset.getZ()
                            );

            display.teleport(
                    location
            );

            Quaternionf partRotation =
                    new Quaternionf(
                            bodyRotation
                    )
                            .mul(
                                    new Quaternionf()
                                            .rotateY(
                                                    (float) Math.toRadians(
                                                            definition.yaw()
                                                    )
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
                                                    visual.scale
                                    ),
                                    (float) (
                                            definition.sy()
                                                    *
                                                    visual.scale
                                    ),
                                    (float) (
                                            definition.sz()
                                                    *
                                                    visual.scale
                                    )
                            ),
                            new Quaternionf()
                    )
            );
        }

        if (visual.hitbox != null
                &&
                visual.hitbox.isValid()) {

            /*
             * Keep the hitbox centered on the logical body.
             * It does not need to rotate to receive attacks.
             */
            visual.hitbox.teleport(
                    visual.origin
            );
        }

        visual.lastRenderedOrigin =
                visual.origin.clone();
    }

    private Quaternionf createBodyRotation(
            Visual visual
    ) {

        Quaternionf surface =
                rotationFromUpToNormal(
                        visual.surfaceNormal
                );

        Quaternionf facing =
                new Quaternionf()
                        .rotateY(
                                (float) Math.toRadians(
                                        visual.yaw
                                )
                        );

        return new Quaternionf(
                surface
        )
                .mul(
                        facing
                );
    }

    /*
     * Rotates the model's local +Y direction so it sits
     * against the current floor/wall/spherical surface.
     */
    private Quaternionf rotationFromUpToNormal(
            Vector normal
    ) {

        Vector n =
                normal == null
                        ||
                        normal.lengthSquared()
                                <
                                0.000001
                        ?
                        new Vector(
                                0,
                                1,
                                0
                        )
                        :
                        normal.clone()
                                .normalize();

        Vector from =
                new Vector(
                        0,
                        1,
                        0
                );

        double dot =
                Math.max(
                        -1.0,
                        Math.min(
                                1.0,
                                from.dot(
                                        n
                                )
                        )
                );

        if (dot
                >
                0.999999) {

            return new Quaternionf();
        }

        if (dot
                <
                -0.999999) {

            return new Quaternionf()
                    .rotateX(
                            (float) Math.PI
                    );
        }

        Vector axis =
                from.clone()
                        .crossProduct(
                                n
                        );

        if (axis.lengthSquared()
                <
                0.000001) {

            return new Quaternionf();
        }

        axis.normalize();

        float angle =
                (float) Math.acos(
                        dot
                );

        return new Quaternionf()
                .rotateAxis(
                        angle,
                        (float) axis.getX(),
                        (float) axis.getY(),
                        (float) axis.getZ()
                );
    }

    private void glow(
            Visual visual,
            boolean enabled,
            Color color
    ) {

        for (RenderedPart rendered :
                visual.parts) {

            BlockDisplay display =
                    rendered.display;

            if (!display.isValid()) {
                continue;
            }

            display.setGlowing(
                    enabled
            );

            display.setGlowColorOverride(
                    enabled
                            ?
                            color
                            :
                            null
            );
        }
    }

    /* =========================================================
       SPHERE WALK
       ========================================================= */

    private Location sphereCenter(Location chamber) {
        return chamber.clone().add(0, BOSS_CENTER_Y, 0);
    }

    private Location orbitPoint(Location center, double theta) {
        double tilt = Math.toRadians(58);

        double x = Math.cos(theta) * BOSS_RADIUS;
        double circle = Math.sin(theta) * BOSS_RADIUS;
        double y = circle * Math.sin(tilt);
        double z = circle * Math.cos(tilt);

        return center.clone().add(x, y, z);
    }

    private void renderSphere(Location center) {
        World world = center.getWorld();
        int points = 24;

        for (int ring = 0; ring < 3; ring++) {
            for (int i = 0; i < points; i++) {
                double a = Math.PI * 2 * i / points;
                double x, y, z;

                if (ring == 0) {
                    x = Math.cos(a) * BOSS_RADIUS;
                    y = 0;
                    z = Math.sin(a) * BOSS_RADIUS;
                } else if (ring == 1) {
                    x = Math.cos(a) * BOSS_RADIUS;
                    y = Math.sin(a) * BOSS_RADIUS;
                    z = 0;
                } else {
                    x = 0;
                    y = Math.sin(a) * BOSS_RADIUS;
                    z = Math.cos(a) * BOSS_RADIUS;
                }

                world.spawnParticle(
                        Particle.END_ROD,
                        center.clone().add(x, y, z),
                        1, 0, 0, 0, 0
                );
            }
        }
    }

    private void updateBossBar() {
        if (boss == null || boss.bar == null) return;

        boss.bar.setProgress(Math.max(0, Math.min(1, boss.health / BOSS_HP)));

        String state = switch (boss.state) {
            case ORBIT -> "WALL WALK — BOW / CROSSBOW";
            case DESCENT -> "DESCENDING";
            case GROUND -> "TECHNICIAN: MAGNET";
            case REPEL -> "MAGNET REPULSION";
            case STUNNED -> "STUNNED — SWORDS";
            case DYING -> "DYING";
            case DEAD -> "DEAD";
        };

        boss.bar.setTitle(
                "THE GREAT CRAWLER — " + state + " — "
                        + (int) Math.ceil(boss.health) + "/" + (int) BOSS_HP
        );

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld() == boss.visual.origin.getWorld()) {
                boss.bar.addPlayer(player);
            } else {
                boss.bar.removePlayer(player);
            }
        }
    }

    private boolean isReplayCoolingDown() {

        long readyAt =
                plugin.getConfig()
                        .getLong(
                                REPLAY_READY_AT,
                                0L
                        );

        return readyAt
                >
                System.currentTimeMillis();
    }

    private void completeReplayEncounter() {

        waveActive =
                false;

        transitioning =
                false;

        removeNormalCrawlers();
        removeFlyers();

        forEachEncounterPlayer(
                this::rollReplayRewards
        );

        long readyAt =
                System.currentTimeMillis()
                        +
                        REPLAY_COOLDOWN_MILLIS;

        plugin.getConfig()
                .set(
                        REPLAY_READY_AT,
                        readyAt
                );

        plugin.saveConfig();

        forEachEncounterPlayer(
                player -> {

                    player.sendTitle(
                            "§6§lNEST CLEARED",
                            "§7The Crawlers will return in 20 minutes.",
                            8,
                            50,
                            12
                    );

                    player.playSound(
                            player.getLocation(),
                            Sound.UI_TOAST_CHALLENGE_COMPLETE,
                            1.2f,
                            1.0f
                    );
                }
        );

        plugin.getArcTasks().encounterLater(this::resetRuntime, 20L);
    }

    private void rollReplayRewards(
            Player player
    ) {

        if (ThreadLocalRandom.current()
                .nextDouble()
                <
                REPLAY_SUPPLY_CHANCE) {

            ItemStack reward =
                    createReplaySupplyReward();

            var leftovers =
                    player.getInventory()
                            .addItem(
                                    reward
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
                    "§6The nest left something useful behind."
            );
        }

        /*
         * Exact requested chance:
         * 0.005% = 0.00005 = 1 in 20,000.
         *
         * These are OPTIONAL relics, not required story relics.
         */
        if (ThreadLocalRandom.current()
                .nextDouble()
                <
                REPLAY_RELIC_CHANCE) {

            String[] optionalRelics = {
                    "heartforge",
                    "gale",
                    "voidwing",
                    "gravetide",
                    "ashenstep",
                    "wardensbell",
                    "frostbound",
                    "echoshard"
            };

            String selected =
                    optionalRelics[
                            ThreadLocalRandom.current()
                                    .nextInt(
                                            optionalRelics.length
                                    )
                            ];

            plugin.getRelicWeaponManager()
                    .giveRelic(
                            player,
                            selected
                    );

            player.sendTitle(
                    "§5§lRELIC FOUND",
                    "§7Something old was buried in the nest.",
                    10,
                    60,
                    15
            );
        }
    }

    private ItemStack createReplaySupplyReward() {

        int roll =
                ThreadLocalRandom.current()
                        .nextInt(
                                5
                        );

        return switch (roll) {

            case 0 ->
                    new ItemStack(
                            Material.GOLDEN_APPLE,
                            2
                    );

            case 1 ->
                    new ItemStack(
                            Material.DIAMOND,
                            3
                    );

            case 2 ->
                    new ItemStack(
                            Material.ENDER_PEARL,
                            6
                    );

            case 3 ->
                    new ItemStack(
                            Material.EXPERIENCE_BOTTLE,
                            12
                    );

            default ->
                    new ItemStack(
                            Material.ARROW,
                            24
                    );
        };
    }

    /* =========================================================
       LOAD / RESET
       ========================================================= */

    public void loadConfiguredVisuals() {
        if (waveActive || transitioning || boss != null || !spawners.isEmpty()) return;
        removeTaggedEntities();

        if (plugin.getStoryArcManager().isPostArcOne()) {

            if (!isReplayCoolingDown()) {
                ensureSpawnerVisuals();
            }

            return;
        }

        if (!plugin.getConfig().getBoolean(COMPLETED, false)) {
            ensureSpawnerVisuals();
        }
    }

    public void resetStoryState() {
        plugin.getConfig().set(COMPLETED, false);
        plugin.saveConfig();

        resetRuntime();
        ensureSpawnerVisuals();
    }

    private void clearLatchEffect(Player host, PotionEffectType type, int amplifier) {
        PotionEffect effect = host.getPotionEffect(type);
        if (effect != null && effect.getAmplifier() == amplifier && effect.getDuration() <= 30
                && !effect.isInfinite() && !effect.hasParticles() && effect.hasIcon()) {
            host.removePotionEffect(type);
        }
    }

    public void resetRuntime() {
        for (Crawler crawler : crawlers) {
            if (crawler.latched == null) continue;
            Player host = Bukkit.getPlayer(crawler.latched);
            if (host != null) {
                clearLatchEffect(host, PotionEffectType.WITHER, 0);
                clearLatchEffect(host, PotionEffectType.SLOWNESS, 3);
            }
        }
        waveActive = false;
        transitioning = false;
        tick = 0;
        nextWave = 0;

        encounterPlayers.clear();
        elevatorUsed.clear();
        firstWallClicks.clear();

        removeNormalCrawlers();
        removeFlyers();
        removeBoss();

        for (Integer index : new ArrayList<>(spawners.keySet())) {
            removeSpawner(index);
        }

        spawners.clear();
        spawnerHitboxes.clear();
    }

    public void shutdown() {
        resetRuntime();
        removeTaggedEntities();
    }

    /* =========================================================
       REMOVE
       ========================================================= */

    private void killCrawler(Crawler crawler) {
        crawlerHitboxes.remove(crawler.visual.hitbox.getUniqueId());
        removeVisual(crawler.visual);
        crawlers.remove(crawler);
    }

    private void killFlyer(Flyer flyer) {
        flyerHitboxes.remove(flyer.visual.hitbox.getUniqueId());
        removeVisual(flyer.visual);
        flyers.remove(flyer);
    }

    private void removeNormalCrawlers() {
        for (Crawler crawler : new ArrayList<>(crawlers)) {
            if (crawler.visual.hitbox != null) {
                crawlerHitboxes.remove(crawler.visual.hitbox.getUniqueId());
            }
            removeVisual(crawler.visual);
        }
        crawlers.clear();
        crawlerHitboxes.clear();
    }

    private void removeFlyers() {
        for (Flyer flyer : new ArrayList<>(flyers)) {
            if (flyer.visual.hitbox != null) {
                flyerHitboxes.remove(flyer.visual.hitbox.getUniqueId());
            }
            removeVisual(flyer.visual);
        }
        flyers.clear();
        flyerHitboxes.clear();
    }

    private void removeBoss() {
        if (boss == null) return;
        Boss removing = boss;
        boss = null;
        removeBossVisual(removing);
    }

    private void removeBossVisual(Boss removing) {
        if (removing.bar != null) {
            removing.bar.removeAll();
            removing.bar.setVisible(false);
        }
        removeVisual(removing.visual);
    }

    private void removeVisual(Visual visual) {
        for (RenderedPart rendered :
                visual.parts) {

            BlockDisplay display =
                    rendered.display;

            if (display != null
                    &&
                    display.isValid()) {

                display.remove();
            }
        }
        if (visual.hitbox != null && visual.hitbox.isValid()) visual.hitbox.remove();
    }

    private void removeSpawner(int index) {
        Spawner spawner = spawners.remove(index);
        if (spawner == null) return;

        if (spawner.hitbox != null) {
            spawnerHitboxes.remove(spawner.hitbox.getUniqueId());
            if (spawner.hitbox.isValid()) spawner.hitbox.remove();
        }

        if (spawner.display != null && spawner.display.isValid()) spawner.display.remove();
    }

    private void removeTaggedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (entity.getScoreboardTags().contains(TAG)) entity.remove();
            }
        }
    }

    /* =========================================================
       HELPERS
       ========================================================= */

    private boolean allSpawnersConfigured() {
        for (int i = 1; i <= 4; i++) {
            if (loadLocation(SPAWNERS + "." + i) == null) return false;
        }
        return true;
    }

    private List<Spawner> liveSpawners() {
        List<Spawner> list = new ArrayList<>();
        for (Spawner spawner : spawners.values()) {
            if (!spawner.destroyed) list.add(spawner);
        }
        return list;
    }

    private Player closestEncounterPlayer(Location origin, double range) {
        Player closest = null;
        double best = range * range;

        for (UUID id : encounterPlayers) {
            Player player = Bukkit.getPlayer(id);
            if (player == null || !player.isOnline() || player.isDead()
                    || player.getWorld() != origin.getWorld()) {
                continue;
            }

            double d = player.getLocation().distanceSquared(origin);
            if (d < best) {
                best = d;
                closest = player;
            }
        }

        return closest;
    }

    private Player randomEncounterPlayer(World world) {
        List<Player> players = new ArrayList<>();

        for (UUID id : encounterPlayers) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getWorld() == world) {
                players.add(player);
            }
        }

        if (players.isEmpty()) return null;
        return players.get(ThreadLocalRandom.current().nextInt(players.size()));
    }

    private List<Player> onlineEncounterPlayers() {
        List<Player> list = new ArrayList<>();

        for (UUID id : encounterPlayers) {
            Player player = Bukkit.getPlayer(id);
            if (player != null && player.isOnline()) list.add(player);
        }

        return list;
    }

    private void forEachEncounterPlayer(Consumer<Player> action) {
        for (Player player : onlineEncounterPlayers()) action.accept(player);
    }

    private void push(Player player, Location from, double horizontal, double vertical) {
        Vector v = player.getLocation().toVector().subtract(from.toVector());
        v.setY(0);

        if (v.lengthSquared() < .001) v = new Vector(1, 0, 0);

        v.normalize().multiply(horizontal);
        v.setY(vertical);
        player.setVelocity(v);
    }

    /*
     * ========================================
     * SPIDER SURFACE LOCOMOTION
     * ========================================
     */

    private void moveCrawlerAcrossSurfaces(
            Crawler crawler,
            Player target
    ) {

        Visual visual =
                crawler.visual;

        Vector normal =
                normalizedOrUp(
                        visual.surfaceNormal
                );

        Vector toTarget =
                target.getLocation()
                        .clone()
                        .add(
                                0,
                                0.75,
                                0
                        )
                        .toVector()
                        .subtract(
                                visual.origin
                                        .toVector()
                        );

        /*
         * ====================================
         * FLOOR
         * ====================================
         */

        if (normal.getY()
                >
                0.80) {

            Vector horizontal =
                    toTarget.clone();

            horizontal.setY(
                    0
            );

            if (horizontal.lengthSquared()
                    <
                    0.001) {

                return;
            }

            horizontal.normalize();

            Block wall =
                    findWallAhead(
                            visual.origin,
                            horizontal
                    );

            if (wall != null) {

                Vector cardinal =
                        cardinalHorizontal(
                                horizontal
                        );

                /*
                 * Outward wall normal points back toward the
                 * side the spider approached from.
                 */
                Vector wallNormal =
                        cardinal.clone()
                                .multiply(
                                        -1
                                );

                visual.surfaceNormal =
                        wallNormal;

                visual.origin =
                        alignToWallFace(
                                visual.origin,
                                wall,
                                wallNormal
                        );

                crawler.forcedWallClimbTicks =
                        FORCED_WALL_CLIMB_TICKS;

                reinitializeLegs(
                        visual
                );

                /*
                 * Immediately start crawling upward so it
                 * visibly transfers onto the wall.
                 */
                visual.origin =
                        visual.origin
                                .clone()
                                .add(
                                        0,
                                        CRAWLER_SPEED,
                                        0
                                );

                return;
            }

            Vector movement =
                    horizontal.multiply(
                            CRAWLER_SPEED
                    );

            visual.origin =
                    snapGround(
                            visual.origin
                                    .clone()
                                    .add(
                                            movement
                                    )
                    );

            visual.surfaceNormal =
                    new Vector(
                            0,
                            1,
                            0
                    );

            visual.yaw =
                    yaw(
                            movement
                    );

            return;
        }

        /*
         * ====================================
         * WALL
         * ====================================
         */

        if (!hasWallSupport(
                visual.origin,
                normal
        )) {

            crestWallOntoTop(
                    crawler,
                    normal
            );

            return;
        }

        Vector tangent =
                toTarget.clone();

        /*
         * Remove movement through/away from the wall.
         * A wall Crawler moves only across that wall plane.
         */
        tangent.subtract(
                normal.clone()
                        .multiply(
                                tangent.dot(
                                        normal
                                )
                        )
        );

        if (crawler.forcedWallClimbTicks
                >
                0) {

            crawler.forcedWallClimbTicks--;

            tangent.add(
                    new Vector(
                            0,
                            1.35,
                            0
                    )
            );
        }

        if (tangent.lengthSquared()
                <
                0.001) {

            tangent =
                    new Vector(
                            0,
                            1,
                            0
                    );
        }

        tangent.normalize()
                .multiply(
                        CRAWLER_SPEED
                );

        Location next =
                visual.origin
                        .clone()
                        .add(
                                tangent
                        );

        /*
         * Keep the body locked to the same exposed wall face
         * rather than letting floating-point drift slowly pull
         * it away.
         */
        Block support =
                findWallSupportBlock(
                        next,
                        normal
                );

        if (support == null) {

            visual.origin =
                    next;

            crestWallOntoTop(
                    crawler,
                    normal
            );

            return;
        }

        visual.origin =
                alignToWallFace(
                        next,
                        support,
                        normal
                );

        visual.surfaceNormal =
                normal;

        visual.yaw =
                yawOnSurface(
                        tangent,
                        normal
                );
    }

    private Block findWallAhead(
            Location origin,
            Vector direction
    ) {

        Vector cardinal =
                cardinalHorizontal(
                        direction
                );

        Location sample =
                origin.clone()
                        .add(
                                cardinal.clone()
                                        .multiply(
                                                WALL_ATTACH_DISTANCE
                                        )
                        )
                        .add(
                                0,
                                0.55,
                                0
                        );

        Block block =
                sample.getBlock();

        if (block.getType()
                .isSolid()) {

            return block;
        }

        /*
         * Check slightly higher as well so a one-block step
         * and a two-block wall are both recognized.
         */
        block =
                sample.clone()
                        .add(
                                0,
                                0.75,
                                0
                        )
                        .getBlock();

        return block.getType()
                .isSolid()
                ?
                block
                :
                null;
    }

    private boolean hasWallSupport(
            Location origin,
            Vector normal
    ) {

        return findWallSupportBlock(
                origin,
                normal
        )
                !=
                null;
    }

    private Block findWallSupportBlock(
            Location origin,
            Vector normal
    ) {

        Vector inward =
                normalizedOrUp(
                        normal
                )
                        .multiply(
                                -0.30
                        );

        /*
         * Search at two heights because the body root may be
         * crossing a block seam while climbing.
         */
        for (double yOffset :
                new double[] {
                        0.20,
                        0.85
                }) {

            Block block =
                    origin.clone()
                            .add(
                                    inward
                            )
                            .add(
                                    0,
                                    yOffset,
                                    0
                            )
                            .getBlock();

            if (block.getType()
                    .isSolid()) {

                return block;
            }
        }

        return null;
    }

    private Location alignToWallFace(
            Location origin,
            Block wall,
            Vector normal
    ) {

        Location result =
                origin.clone();

        if (normal.getX()
                >
                0.80) {

            result.setX(
                    wall.getX()
                            +
                            1.0
                            +
                            WALL_FACE_OFFSET
            );

        } else if (normal.getX()
                <
                -0.80) {

            result.setX(
                    wall.getX()
                            -
                            WALL_FACE_OFFSET
            );

        } else if (normal.getZ()
                >
                0.80) {

            result.setZ(
                    wall.getZ()
                            +
                            1.0
                            +
                            WALL_FACE_OFFSET
            );

        } else if (normal.getZ()
                <
                -0.80) {

            result.setZ(
                    wall.getZ()
                            -
                            WALL_FACE_OFFSET
            );
        }

        return result;
    }

    private void crestWallOntoTop(
            Crawler crawler,
            Vector previousWallNormal
    ) {

        Visual visual =
                crawler.visual;

        /*
         * Step over the lip toward the top of the wall.
         * -normal points through/across the obstacle.
         */
        Location overLip =
                visual.origin
                        .clone()
                        .add(
                                previousWallNormal
                                        .clone()
                                        .multiply(
                                                -0.85
                                        )
                        )
                        .add(
                                0,
                                0.35,
                                0
                        );

        visual.surfaceNormal =
                new Vector(
                        0,
                        1,
                        0
                );

        visual.terrainSnap =
                true;

        visual.origin =
                snapGround(
                        overLip
                );

        crawler.forcedWallClimbTicks =
                0;

        reinitializeLegs(
                visual
        );
    }

    private Vector cardinalHorizontal(
            Vector direction
    ) {

        if (Math.abs(
                direction.getX()
        )
                >=
                Math.abs(
                        direction.getZ()
                )) {

            return new Vector(
                    direction.getX()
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
                direction.getZ()
                        >=
                        0
                        ?
                        1
                        :
                        -1
        );
    }

    private Vector normalizedOrUp(
            Vector value
    ) {

        if (value == null
                ||
                value.lengthSquared()
                        <
                        0.000001) {

            return new Vector(
                    0,
                    1,
                    0
            );
        }

        return value.clone()
                .normalize();
    }

    private float yawOnSurface(
            Vector movement,
            Vector normal
    ) {

        /*
         * Floor yaw is the normal Minecraft horizontal yaw.
         *
         * On a wall the body's surface quaternion handles the
         * 90-degree attachment, and this yaw keeps the spider
         * turning along the wall plane.
         */
        if (Math.abs(
                normal.getY()
        )
                >
                0.80) {

            return yaw(
                    movement
            );
        }

        if (Math.abs(
                movement.getY()
        )
                >
                Math.abs(
                        movement.getX()
                )
                        +
                        Math.abs(
                                movement.getZ()
                        )) {

            return movement.getY()
                    >=
                    0
                    ?
                    0.0f
                    :
                    180.0f;
        }

        return yaw(
                movement
        );
    }

    private double clamp01(
            double value
    ) {

        return Math.max(
                0.0,
                Math.min(
                        1.0,
                        value
                )
        );
    }

    private Location snapGround(Location location) {
        World world = location.getWorld();
        int start = Math.min(world.getMaxHeight() - 2, location.getBlockY() + 3);
        int min = Math.max(world.getMinHeight() + 1, location.getBlockY() - 5);

        for (int y = start; y >= min; y--) {
            Block floor = world.getBlockAt(location.getBlockX(), y, location.getBlockZ());
            Block above = world.getBlockAt(location.getBlockX(), y + 1, location.getBlockZ());

            if (floor.getType().isSolid() && above.isPassable()) {
                return new Location(
                        world,
                        location.getX(),
                        y + 1.0,
                        location.getZ(),
                        location.getYaw(),
                        location.getPitch()
                );
            }
        }

        return location;
    }

    private float yaw(Vector v) {
        return (float) Math.toDegrees(Math.atan2(-v.getX(), v.getZ()));
    }

    private void tag(Entity entity) {
        entity.addScoreboardTag(TAG);
        entity.setPersistent(false);
    }

    private void setCenteredScale(BlockDisplay display, float scale) {
        float half = scale / 2.0f;
        display.setTransformation(new Transformation(
                new Vector3f(-half, -half, -half),
                new Quaternionf(),
                new Vector3f(scale, scale, scale),
                new Quaternionf()
        ));
    }

    private void saveLocation(String path, Location location) {
        plugin.getConfig().set(path + ".world", location.getWorld().getName());
        plugin.getConfig().set(path + ".x", location.getX());
        plugin.getConfig().set(path + ".y", location.getY());
        plugin.getConfig().set(path + ".z", location.getZ());
        plugin.getConfig().set(path + ".yaw", (double) location.getYaw());
        plugin.getConfig().set(path + ".pitch", (double) location.getPitch());
        plugin.saveConfig();
    }

    private Location loadLocation(String path) {
        String worldName = plugin.getConfig().getString(path + ".world");
        if (worldName == null) return null;

        World world = Bukkit.getWorld(worldName);
        if (world == null) return null;

        if (!plugin.getConfig().contains(path + ".x")
                || !plugin.getConfig().contains(path + ".y")
                || !plugin.getConfig().contains(path + ".z")) {
            return null;
        }

        return new Location(
                world,
                plugin.getConfig().getDouble(path + ".x"),
                plugin.getConfig().getDouble(path + ".y"),
                plugin.getConfig().getDouble(path + ".z"),
                (float) plugin.getConfig().getDouble(path + ".yaw", 0),
                (float) plugin.getConfig().getDouble(path + ".pitch", 0)
        );
    }

    private double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private String fmt(Location location) {
        return location.getWorld().getName() + " "
                + location.getBlockX() + ", "
                + location.getBlockY() + ", "
                + location.getBlockZ();
    }
}
