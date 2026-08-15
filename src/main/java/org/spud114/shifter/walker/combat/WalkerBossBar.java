package org.spud114.shifter.walker.combat;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.spud114.shifter.walker.Walker;

import java.util.ArrayList;

public class WalkerBossBar {

    private static final double VIEW_DISTANCE =
            250.0;

    private final Walker walker;

    private final BossBar bossBar;

    public WalkerBossBar(
            Walker walker
    ) {

        this.walker =
                walker;

        bossBar =
                Bukkit.createBossBar(
                        "SHIFTER — LEGS",
                        BarColor.RED,
                        BarStyle.SOLID
                );

        bossBar.setProgress(
                1.0
        );
    }

    public void updatePhaseOne(
            double health,
            double maxHealth
    ) {

        bossBar.setTitle(
                "SHIFTER — LEGS — "
                        + (int) Math.ceil(health)
                        + " / "
                        + (int) maxHealth
        );

        bossBar.setColor(
                BarColor.RED
        );

        bossBar.setProgress(
                progress(
                        health,
                        maxHealth
                )
        );
    }

    public void updatePhaseTwo(
            double health,
            double maxHealth
    ) {

        bossBar.setTitle(
                "SHIFTER — CORE — "
                        + (int) Math.ceil(health)
                        + " / "
                        + (int) maxHealth
        );

        bossBar.setColor(
                BarColor.PURPLE
        );

        bossBar.setProgress(
                progress(
                        health,
                        maxHealth
                )
        );
    }

    public void defeated() {

        bossBar.setTitle(
                "SHIFTER — DEFEATED"
        );

        bossBar.setProgress(
                0.0
        );
    }

    public void updateViewers() {

        Location center =
                walker.getRootLocation();

        /*
         * Remove players that should no longer see it.
         */
        for (Player viewer :
                new ArrayList<>(
                        bossBar.getPlayers()
                )) {

            if (!viewer.isOnline()
                    ||
                    viewer.getWorld()
                            != center.getWorld()
                    ||
                    viewer.getLocation()
                            .distanceSquared(center)
                            >
                            VIEW_DISTANCE
                                    * VIEW_DISTANCE) {

                bossBar.removePlayer(
                        viewer
                );
            }
        }

        /*
         * Add nearby players.
         */
        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (player.getWorld()
                    != center.getWorld()) {

                continue;
            }

            if (player.getLocation()
                    .distanceSquared(center)
                    <=
                    VIEW_DISTANCE
                            * VIEW_DISTANCE) {

                bossBar.addPlayer(
                        player
                );
            }
        }
    }

    private double progress(
            double health,
            double maxHealth
    ) {

        if (maxHealth <= 0) {
            return 0;
        }

        return Math.max(
                0.0,
                Math.min(
                        1.0,
                        health / maxHealth
                )
        );
    }

    public void remove() {

        bossBar.removeAll();
    }
}