package org.spud114.shifter.story;

import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.spud114.shifter.Shifter;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class StoryLifeManager implements Listener {

    public enum StoryDamageSource {
        SHIFTER,
        HEROBRINE
    }

    private static final int MAX_LIVES =
            5;

    /*
     * If a player dies within 10 seconds of being
     * damaged by Herobrine/Shifter, attribute the
     * death to that story attacker.
     */
    private static final long DAMAGE_ATTRIBUTION_MILLIS =
            10_000L;

    private static final String LIFE_CONFIG_PATH =
            "story.lives.";

    private final Shifter plugin;

    private final Map<UUID, RecentStoryDamage> recentDamage =
            new HashMap<>();

    private final Map<UUID, Integer> pendingRespawnLives =
            new HashMap<>();

    private static class RecentStoryDamage {

        private final StoryDamageSource source;

        private final long timestamp;

        private RecentStoryDamage(
                StoryDamageSource source,
                long timestamp
        ) {

            this.source =
                    source;

            this.timestamp =
                    timestamp;
        }
    }

    public StoryLifeManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;
    }

    /*
     * ========================================
     * DAMAGE ATTRIBUTION
     * ========================================
     */

    public void markShifterDamage(
            Player player
    ) {

        markStoryDamage(
                player,
                StoryDamageSource.SHIFTER
        );
    }

    public void markHerobrineDamage(
            Player player
    ) {

        markStoryDamage(
                player,
                StoryDamageSource.HEROBRINE
        );
    }

    private void markStoryDamage(
            Player player,
            StoryDamageSource source
    ) {

        if (player == null
                ||
                source == null) {

            return;
        }

        recentDamage.put(
                player.getUniqueId(),
                new RecentStoryDamage(
                        source,
                        System.currentTimeMillis()
                )
        );
    }

    /*
     * ========================================
     * PLAYER DEATH
     * ========================================
     */

    @EventHandler
    public void onPlayerDeath(
            PlayerDeathEvent event
    ) {

        Player player =
                event.getEntity();

        UUID playerId =
                player.getUniqueId();

        RecentStoryDamage damage =
                recentDamage.remove(
                        playerId
                );

        /*
         * No Shifter/Herobrine attribution:
         * completely ordinary Minecraft death.
         */
        if (damage == null) {
            return;
        }

        long elapsed =
                System.currentTimeMillis()
                        -
                        damage.timestamp;

        if (elapsed >
                DAMAGE_ATTRIBUTION_MILLIS) {

            return;
        }

        /*
         * ========================================
         * SPECIAL DEATH MESSAGE
         * ========================================
         */

        if (damage.source
                ==
                StoryDamageSource.HEROBRINE) {

            event.setDeathMessage(
                    ChatColor.WHITE
                            +
                            player.getName()
                            +
                            ChatColor.GRAY
                            +
                            " was slain by "
                            +
                            ChatColor.DARK_RED
                            +
                            ChatColor.MAGIC
                            +
                            "Herobrine"
                            +
                            ChatColor.RESET
            );
        }

        int lives =
                getLives(
                        playerId
                );

        lives =
                Math.max(
                        0,
                        lives - 1
                );

        setLives(
                playerId,
                lives
        );

        if (lives <= 0) {

            handleElimination(
                    player
            );

            return;
        }

        /*
         * Save this so the respawn handler knows that
         * THIS death cost a Story Life.
         */
        pendingRespawnLives.put(
                playerId,
                lives
        );
    }

    /*
     * ========================================
     * RESPAWN EFFECT
     * ========================================
     */

    @EventHandler
    public void onPlayerRespawn(
            PlayerRespawnEvent event
    ) {

        Player player =
                event.getPlayer();

        Integer lives =
                pendingRespawnLives.remove(
                        player.getUniqueId()
                );

        /*
         * Ordinary death. No special Story-Life effect.
         */
        if (lives == null) {
            return;
        }

        /*
         * Wait a few ticks so the player is fully back
         * in the world before sounds/title fire.
         */
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () ->
                                showLifeLossEffect(
                                        player,
                                        lives
                                ),
                        5L
                );
    }

    private void showLifeLossEffect(
            Player player,
            int lives
    ) {

        if (!player.isOnline()) {
            return;
        }

        /*
         * Warden heartbeat.
         */
        player.playSound(
                player.getLocation(),
                Sound.ENTITY_WARDEN_HEARTBEAT,
                2.0f,
                0.65f
        );

        /*
         * Curse / shrieker-type sound.
         */
        player.playSound(
                player.getLocation(),
                Sound.BLOCK_SCULK_SHRIEKER_SHRIEK,
                1.7f,
                0.8f
        );

        player.spawnParticle(
                Particle.SCULK_SOUL,
                player.getLocation()
                        .clone()
                        .add(
                                0,
                                1.0,
                                0
                        ),
                25,
                0.8,
                1.0,
                0.8,
                0.03
        );

        player.sendTitle(
                ChatColor.DARK_RED.toString()
                        +
                        ChatColor.BOLD
                        +
                        lives
                        +
                        " LIVES REMAINING",
                ChatColor.RED.toString()
                        +
                        ChatColor.BOLD
                        +
                        "Beware the Shifter!",
                10,
                70,
                20
        );

        player.sendMessage(
                ChatColor.DARK_RED.toString()
                        +
                        ChatColor.BOLD
                        +
                        "You have "
                        +
                        lives
                        +
                        " lives remaining."
        );

        player.sendMessage(
                ChatColor.RED.toString()
                        +
                        ChatColor.BOLD
                        +
                        "Beware the Shifter!"
        );
    }

    /*
     * ========================================
     * ZERO LIVES
     * ========================================
     */

    private void handleElimination(
            Player player
    ) {

        UUID playerId =
                player.getUniqueId();

        pendingRespawnLives.remove(
                playerId
        );

        /*
         * Wait until the death processing completes,
         * then ban/kick on the main server thread.
         */
        Bukkit.getScheduler()
                .runTaskLater(
                        plugin,
                        () -> {

                            Bukkit.getBanList(
                                            BanList.Type.NAME
                                    )
                                    .addBan(
                                            player.getName(),
                                            "You lost all 5 lives to the Shifter/Herobrine.",
                                            null,
                                            "Shifter"
                                    );

                            if (player.isOnline()) {

                                player.kickPlayer(
                                        ChatColor.DARK_RED.toString()
                                                +
                                                ChatColor.BOLD
                                                +
                                                "YOU HAVE LOST ALL 5 LIVES\n"
                                                +
                                                ChatColor.RED
                                                +
                                                "You have been eliminated."
                                );
                            }
                        },
                        1L
                );
    }

    /*
     * ========================================
     * PERSISTENT LIVES
     * ========================================
     */

    public int getLives(
            Player player
    ) {

        return getLives(
                player.getUniqueId()
        );
    }

    public int getLives(
            UUID playerId
    ) {

        String path =
                LIFE_CONFIG_PATH
                        +
                        playerId;

        if (!plugin.getConfig()
                .contains(
                        path
                )) {

            plugin.getConfig()
                    .set(
                            path,
                            MAX_LIVES
                    );

            plugin.saveConfig();

            return MAX_LIVES;
        }

        return Math.max(
                0,
                Math.min(
                        MAX_LIVES,
                        plugin.getConfig()
                                .getInt(
                                        path,
                                        MAX_LIVES
                                )
                )
        );
    }

    private void setLives(
            UUID playerId,
            int lives
    ) {

        plugin.getConfig()
                .set(
                        LIFE_CONFIG_PATH
                                +
                                playerId,
                        Math.max(
                                0,
                                Math.min(
                                        MAX_LIVES,
                                        lives
                                )
                        )
                );

        plugin.saveConfig();
    }

    /*
     * ========================================
     * OPTIONAL ADMIN / DEBUG SUPPORT
     * ========================================
     */

    public void resetLives(
            Player player
    ) {

        setLives(
                player.getUniqueId(),
                MAX_LIVES
        );

        recentDamage.remove(
                player.getUniqueId()
        );

        pendingRespawnLives.remove(
                player.getUniqueId()
        );
    }

    /*
     * Clear stale damage attribution on join.
     */
    @EventHandler
    public void onJoin(
            PlayerJoinEvent event
    ) {

        recentDamage.remove(
                event.getPlayer()
                        .getUniqueId()
        );
    }
}