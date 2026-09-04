package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.scheduler.BukkitTask;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Toggleable temporary black-dunes story dimension.
 *
 * Command:
 * /shift debug dunes
 *
 * First use:
 * - saves every online player's exact Location
 * - creates/loads an endless black-dune world
 * - locks it to night
 * - puts the command user at the scene origin
 * - puts everyone else about 15 blocks in front
 * - puts an invisible Barrier wall 10 blocks in front
 *
 * Second use:
 * - returns every still-online player to the exact saved Location
 */
public final class DuneDimensionManager {

    private static final String WORLD_NAME =
            "shifter_black_dunes";

    private static final int WALL_Z =
            10;

    private static final int SURVIVOR_Z =
            15;

    private static final int WALL_HALF_WIDTH =
            30;

    private static final Map<UUID, Location> RETURN_LOCATIONS =
            new HashMap<>();

    private static boolean active;

    private static BukkitTask nightTask;

    private DuneDimensionManager() {
    }

    public static boolean isActive() {

        return active;
    }

    public static boolean toggle(
            Shifter plugin,
            Player commandUser
    ) {

        if (active) {

            leaveScene(
                    commandUser
            );

            return true;
        }

        return enterScene(
                plugin,
                commandUser
        );
    }

    private static boolean enterScene(
            Shifter plugin,
            Player commandUser
    ) {

        if (commandUser == null) {

            return false;
        }

        World world =
                getOrCreateWorld();

        if (world == null) {

            commandUser.sendMessage(
                    "§cCould not create the black-dunes dimension."
            );

            return false;
        }

        RETURN_LOCATIONS.clear();

        /*
         * Save everybody BEFORE moving anybody.
         */
        for (Player player :
                Bukkit.getOnlinePlayers()) {

            RETURN_LOCATIONS.put(
                    player.getUniqueId(),
                    player.getLocation()
                            .clone()
            );
        }

        configureNight(
                plugin,
                world
        );

        buildBarrierWall(
                world
        );

        /*
         * Story Master at the origin, facing toward +Z.
         */
        Location master =
                standingLocation(
                        world,
                        0,
                        0
                );

        master.setYaw(
                0.0f
        );

        master.setPitch(
                0.0f
        );

        commandUser.teleport(
                master
        );

        commandUser.setFallDistance(
                0.0f
        );

        List<Player> others =
                new ArrayList<>();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (!player.getUniqueId()
                    .equals(
                            commandUser.getUniqueId()
                    )) {

                others.add(
                        player
                );
            }
        }

        double spacing =
                2.5;

        double center =
                (others.size() - 1)
                        *
                        spacing
                        /
                        2.0;

        for (int i = 0;
             i < others.size();
             i++) {

            Player player =
                    others.get(
                            i
                    );

            int x =
                    (int) Math.round(
                            i
                                    *
                                    spacing
                                    -
                                    center
                    );

            Location survivor =
                    standingLocation(
                            world,
                            x,
                            SURVIVOR_Z
                    );

            survivor.setYaw(
                    180.0f
            );

            survivor.setPitch(
                    0.0f
            );

            player.teleport(
                    survivor
            );

            player.setFallDistance(
                    0.0f
            );
        }

        active =
                true;

        commandUser.sendMessage(
                "§8§lBLACK DUNES §7scene started."
        );

        commandUser.sendMessage(
                "§7Run §f/shift debug dunes §7again to return everyone exactly where they were."
        );

        return true;
    }

    private static void leaveScene(
            Player commandUser
    ) {

        if (nightTask != null) {

            nightTask.cancel();

            nightTask =
                    null;
        }

        Map<UUID, Location> saved =
                new HashMap<>(
                        RETURN_LOCATIONS
                );

        active =
                false;

        RETURN_LOCATIONS.clear();

        for (Map.Entry<UUID, Location> entry :
                saved.entrySet()) {

            Player player =
                    Bukkit.getPlayer(
                            entry.getKey()
                    );

            Location original =
                    entry.getValue();

            if (player == null
                    ||
                    !player.isOnline()
                    ||
                    original == null
                    ||
                    original.getWorld() == null) {

                continue;
            }

            player.teleport(
                    original
            );

            player.setFallDistance(
                    0.0f
            );
        }

        if (commandUser != null
                &&
                commandUser.isOnline()) {

            commandUser.sendMessage(
                    "§7Black-dunes scene ended. Everyone was returned."
            );
        }
    }

    private static World getOrCreateWorld() {

        World existing =
                Bukkit.getWorld(
                        WORLD_NAME
                );

        if (existing != null) {

            return existing;
        }

        WorldCreator creator =
                new WorldCreator(
                        WORLD_NAME
                );

        creator.environment(
                World.Environment.NORMAL
        );

        creator.generateStructures(
                false
        );

        creator.generator(
                new BlackDuneGenerator()
        );

        World world =
                Bukkit.createWorld(
                        creator
                );

        if (world != null) {

            world.setSpawnLocation(
                    0,
                    surfaceY(
                            0,
                            0
                    )
                            +
                            1,
                    0
            );
        }

        return world;
    }

    /**
     * Avoids GameRule constants entirely so this compiles against the
     * Spigot/Paper API version being used by this project.
     *
     * The task continuously forces night and clear weather instead.
     */
    private static void configureNight(
            Shifter plugin,
            World world
    ) {

        if (nightTask != null) {

            nightTask.cancel();
        }

        world.setTime(
                18000L
        );

        world.setStorm(
                false
        );

        world.setThundering(
                false
        );

        nightTask =
                Bukkit.getScheduler()
                        .runTaskTimer(
                                plugin,
                                () -> {

                                    if (!active
                                            &&
                                            RETURN_LOCATIONS.isEmpty()) {

                                        return;
                                    }

                                    if (world.getTime()
                                            !=
                                            18000L) {

                                        world.setTime(
                                                18000L
                                        );
                                    }

                                    if (world.hasStorm()) {

                                        world.setStorm(
                                                false
                                        );
                                    }

                                    if (world.isThundering()) {

                                        world.setThundering(
                                                false
                                        );
                                    }
                                },
                                1L,
                                20L
                        );
    }

    private static void buildBarrierWall(
            World world
    ) {

        /*
         * 61 blocks wide and full world height.
         *
         * Players cannot jump over or tunnel under it,
         * but they can walk around either end.
         */
        for (int x = -WALL_HALF_WIDTH;
             x <= WALL_HALF_WIDTH;
             x++) {

            for (int y = world.getMinHeight();
                 y < world.getMaxHeight();
                 y++) {

                world.getBlockAt(
                                x,
                                y,
                                WALL_Z
                        )
                        .setType(
                                Material.BARRIER,
                                false
                        );
            }
        }
    }

    private static Location standingLocation(
            World world,
            int x,
            int z
    ) {

        return new Location(
                world,
                x + 0.5,
                surfaceY(
                        x,
                        z
                )
                        +
                        1,
                z + 0.5
        );
    }

    private static int surfaceY(
            int x,
            int z
    ) {

        double broad =
                Math.sin(
                        x * 0.045
                )
                        *
                        4.3
                        +
                        Math.cos(
                                z * 0.038
                        )
                                *
                                3.8;

        double crossing =
                Math.sin(
                        (x + z)
                                *
                                0.024
                )
                        *
                        4.8;

        double detail =
                Math.sin(
                        (x - z)
                                *
                                0.083
                )
                        *
                        1.6;

        int y =
                66
                        +
                        (int) Math.round(
                                broad
                                        +
                                        crossing
                                        +
                                        detail
                        );

        return Math.max(
                55,
                Math.min(
                        79,
                        y
                )
        );
    }

    private static long hash(
            int x,
            int z
    ) {

        long h =
                x * 341873128712L
                        ^
                        z * 132897987541L;

        h ^= h >>> 13;
        h *= 1274126177L;
        h ^= h >>> 16;

        return h;
    }

    private static final class BlackDuneGenerator
            extends ChunkGenerator {

        @Override
        public ChunkData generateChunkData(
                World world,
                Random random,
                int chunkX,
                int chunkZ,
                BiomeGrid biome
        ) {

            ChunkData data =
                    createChunkData(
                            world
                    );

            int minY =
                    Math.max(
                            world.getMinHeight(),
                            0
                    );

            for (int localX = 0;
                 localX < 16;
                 localX++) {

                for (int localZ = 0;
                     localZ < 16;
                     localZ++) {

                    int worldX =
                            chunkX
                                    *
                                    16
                                    +
                                    localX;

                    int worldZ =
                            chunkZ
                                    *
                                    16
                                    +
                                    localZ;

                    int top =
                            surfaceY(
                                    worldX,
                                    worldZ
                            );

                    for (int y = minY;
                         y <= top - 3;
                         y++) {

                        data.setBlock(
                                localX,
                                y,
                                localZ,
                                Material.BLACK_TERRACOTTA
                        );
                    }

                    long h =
                            hash(
                                    worldX,
                                    worldZ
                            );

                    data.setBlock(
                            localX,
                            top - 2,
                            localZ,
                            (h & 1L) == 0L
                                    ?
                                    Material.BLACK_CONCRETE
                                    :
                                    Material.BLACK_TERRACOTTA
                    );

                    data.setBlock(
                            localX,
                            top - 1,
                            localZ,
                            Material.BLACK_CONCRETE
                    );

                    Material topBlock;

                    if (Math.floorMod(
                            h,
                            97L
                    )
                            ==
                            0L) {

                        topBlock =
                                Material.OCHRE_FROGLIGHT;

                    } else if (Math.floorMod(
                            h,
                            7L
                    )
                            <=
                            2L) {

                        topBlock =
                                Material.BLACK_CONCRETE_POWDER;

                    } else if (Math.floorMod(
                            h,
                            11L
                    )
                            ==
                            0L) {

                        topBlock =
                                Material.BLACK_TERRACOTTA;

                    } else {

                        topBlock =
                                Material.BLACK_CONCRETE;
                    }

                    data.setBlock(
                            localX,
                            top,
                            localZ,
                            topBlock
                    );
                }
            }

            return data;
        }

        @Override
        public boolean shouldGenerateNoise() {

            return false;
        }

        @Override
        public boolean shouldGenerateSurface() {

            return false;
        }

        @Override
        public boolean shouldGenerateCaves() {

            return false;
        }

        @Override
        public boolean shouldGenerateDecorations() {

            return false;
        }

        @Override
        public boolean shouldGenerateMobs() {

            return false;
        }

        @Override
        public boolean shouldGenerateStructures() {

            return false;
        }
    }
}
