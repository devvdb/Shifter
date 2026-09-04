package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.util.Vector;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * After the FIRST successful Matrix use, the story stops using
 * beds / the original Story Spawn as the practical respawn point.
 *
 * Every join and every death is redirected near the currently
 * active Survivor group.
 *
 * If nobody else is online, the manager falls back to the last
 * saved rally position.
 */
public class SurvivorRallyManager
        implements Listener {

    private static final String CONFIG_RALLY_BASE =
            "story.rally.last-location";

    private final Shifter plugin;

    private final ShifterStoryManager storyManager;

    private boolean previousMatrixUsed;

    private int tickCounter;

    public SurvivorRallyManager(
            Shifter plugin,
            ShifterStoryManager storyManager
    ) {

        this.plugin =
                plugin;

        this.storyManager =
                storyManager;

        this.previousMatrixUsed =
                plugin.getMatrixManager()
                        .hasMatrixBeenUsed();
    }

    /*
     * Called from Shifter's main tick.
     *
     * This detects the moment the first Matrix use has
     * completed without requiring us to rewrite the existing
     * TeleportationMatrixManager.
     */
    public void tick() {

        boolean matrixUsed =
                plugin.getMatrixManager()
                        .hasMatrixBeenUsed();

        if (matrixUsed
                &&
                !previousMatrixUsed) {

            saveCurrentRallyFromSurvivors();
        }

        previousMatrixUsed =
                matrixUsed;

        /*
         * Refresh occasionally as the group travels so the
         * fallback remains reasonably close to the story.
         */
        tickCounter++;

        if (matrixUsed
                &&
                tickCounter >= 200) {

            tickCounter = 0;

            saveCurrentRallyFromSurvivors();
        }
    }

    public boolean isRallyModeActive() {

        return plugin.getMatrixManager()
                .hasMatrixBeenUsed();
    }

    /*
     * ========================================
     * JOIN
     * ========================================
     *
     * Players who have already seen the intro are moved to the
     * group shortly after joining.
     *
     * Brand-new players still complete the black intro first;
     * StoryIntroManager calls getRallyLocation() when that intro
     * finishes.
     */

    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        if (!isRallyModeActive()) {
            return;
        }

        Player player =
                event.getPlayer();

        /*
         * A brand-new player still gets the black intro first.
         * StoryIntroManager will place them at the rally when
         * the intro finishes.
         */
        if (!plugin.getStoryIntroManager()
                .hasSeenIntro(
                        player
                )) {

            return;
        }

        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {

                            if (!player.isOnline()) {
                                return;
                            }

                            if (plugin.getStoryIntroManager()
                                    .isInIntro(
                                            player
                                    )) {

                                return;
                            }

                            Location rally =
                                    getRallyLocation(
                                            player
                                    );

                            if (rally != null) {

                                player.teleport(
                                        rally
                                );

                                player.setFallDistance(
                                        0
                                );
                            }
                        },
                        10L
                );
    }

    /*
     * ========================================
     * DEATH / RESPAWN
     * ========================================
     *
     * HIGHEST priority intentionally overrides beds and
     * respawn anchors after the Matrix storyline begins.
     */

    @EventHandler(
            priority = EventPriority.HIGHEST
    )
    public void onRespawn(
            PlayerRespawnEvent event
    ) {

        if (!isRallyModeActive()) {
            return;
        }

        Location rally =
                getRallyLocation(
                        event.getPlayer()
                );

        if (rally != null) {

            event.setRespawnLocation(
                    rally
            );
        }
    }

    /*
     * ========================================
     * LOCATION SELECTION
     * ========================================
     */

    public Location getRallyLocation(
            Player arrivingPlayer
    ) {

        if (!isRallyModeActive()) {
            return null;
        }

        List<Player> candidates =
                new ArrayList<>();

        /*
         * "Near the other Survivors" means use the current
         * story party as anchors. The arriving player is
         * excluded so we do not select their own stale join
         * position.
         */
        for (Player player :
                storyManager.getOnlineParticipants()) {

            if (!player.isOnline()
                    ||
                    player.isDead()
                    ||
                    player.equals(
                            arrivingPlayer
                    )) {

                continue;
            }

            candidates.add(
                    player
            );
        }

        Collections.shuffle(
                candidates
        );

        for (Player anchor :
                candidates) {

            Location safe =
                    findSafeNearby(
                            anchor.getLocation()
                    );

            if (safe != null) {

                saveRallyLocation(
                        safe
                );

                return safe;
            }
        }

        Location saved =
                loadRallyLocation();

        if (saved != null) {

            Location safe =
                    findSafeNearby(
                            saved
                    );

            return safe == null
                    ?
                    saved
                    :
                    safe;
        }

        /*
         * Last-resort fallback if the Matrix was somehow
         * marked used without a saved party location.
         */
        if (arrivingPlayer != null) {

            return arrivingPlayer
                    .getWorld()
                    .getSpawnLocation()
                    .clone()
                    .add(
                            0.5,
                            0,
                            0.5
                    );
        }

        return null;
    }

    private Location findSafeNearby(
            Location anchor
    ) {

        if (anchor == null
                ||
                anchor.getWorld() == null) {

            return null;
        }

        World world =
                anchor.getWorld();

        /*
         * Try random positions 2-5 blocks from another
         * Survivor so respawning players do not stack.
         */
        for (int attempt = 0;
             attempt < 20;
             attempt++) {

            double angle =
                    ThreadLocalRandom.current()
                            .nextDouble(
                                    Math.PI
                                            *
                                            2.0
                            );

            double radius =
                    ThreadLocalRandom.current()
                            .nextDouble(
                                    2.0,
                                    5.0
                            );

            double x =
                    anchor.getX()
                            +
                            Math.cos(
                                    angle
                            )
                                    *
                                    radius;

            double z =
                    anchor.getZ()
                            +
                            Math.sin(
                                    angle
                            )
                                    *
                                    radius;

            int centerY =
                    anchor.getBlockY();

            for (int yOffset = 3;
                 yOffset >= -5;
                 yOffset--) {

                int y =
                        centerY
                                +
                                yOffset;

                if (y <= world.getMinHeight()
                        ||
                        y >= world.getMaxHeight() - 2) {

                    continue;
                }

                Block floor =
                        world.getBlockAt(
                                (int) Math.floor(
                                        x
                                ),
                                y - 1,
                                (int) Math.floor(
                                        z
                                )
                        );

                Block feet =
                        world.getBlockAt(
                                (int) Math.floor(
                                        x
                                ),
                                y,
                                (int) Math.floor(
                                        z
                                )
                        );

                Block head =
                        world.getBlockAt(
                                (int) Math.floor(
                                        x
                                ),
                                y + 1,
                                (int) Math.floor(
                                        z
                                )
                        );

                if (!floor.getType()
                        .isSolid()
                        ||
                        !feet.isPassable()
                        ||
                        !head.isPassable()) {

                    continue;
                }

                Location result =
                        new Location(
                                world,
                                Math.floor(
                                        x
                                )
                                        +
                                        0.5,
                                y,
                                Math.floor(
                                        z
                                )
                                        +
                                        0.5,
                                anchor.getYaw(),
                                anchor.getPitch()
                        );

                return result;
            }
        }

        return anchor.clone()
                .add(
                        0,
                        0.1,
                        0
                );
    }

    private void saveCurrentRallyFromSurvivors() {

        List<Player> participants =
                storyManager.getOnlineParticipants();

        if (participants.isEmpty()) {
            return;
        }

        Player player =
                participants.get(
                        0
                );

        saveRallyLocation(
                player.getLocation()
        );
    }

    private void saveRallyLocation(
            Location location
    ) {

        if (location == null
                ||
                location.getWorld() == null) {

            return;
        }

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".world",
                        location.getWorld()
                                .getName()
                );

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".x",
                        location.getX()
                );

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".y",
                        location.getY()
                );

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".z",
                        location.getZ()
                );

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".yaw",
                        (double) location.getYaw()
                );

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE + ".pitch",
                        (double) location.getPitch()
                );

        plugin.saveConfig();
    }

    private Location loadRallyLocation() {

        String worldName =
                plugin.getConfig()
                        .getString(
                                CONFIG_RALLY_BASE
                                        +
                                        ".world"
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
                        CONFIG_RALLY_BASE
                                +
                                ".x"
                )) {

            return null;
        }

        return new Location(
                world,
                plugin.getConfig()
                        .getDouble(
                                CONFIG_RALLY_BASE
                                        +
                                        ".x"
                        ),
                plugin.getConfig()
                        .getDouble(
                                CONFIG_RALLY_BASE
                                        +
                                        ".y"
                        ),
                plugin.getConfig()
                        .getDouble(
                                CONFIG_RALLY_BASE
                                        +
                                        ".z"
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                CONFIG_RALLY_BASE
                                        +
                                        ".yaw",
                                0
                        ),
                (float) plugin.getConfig()
                        .getDouble(
                                CONFIG_RALLY_BASE
                                        +
                                        ".pitch",
                                0
                        )
        );
    }

    public void resetStoryState() {

        plugin.getConfig()
                .set(
                        CONFIG_RALLY_BASE,
                        null
                );

        plugin.saveConfig();

        previousMatrixUsed =
                false;

        tickCounter =
                0;
    }
}
