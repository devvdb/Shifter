package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.spud114.shifter.Shifter;

import java.util.UUID;

/**
 * Persistent story-arc state.
 *
 * Arc 1 = original Herobrine storyline.
 * Arc 2 = preparation / Ten Beasts transition.
 * Arc 3 = final-plan arc; Beast Binding powers may activate.
 */
public final class StoryArcManager {

    private static final String ARC_PATH =
            "story.arc.current";

    private static final String BEAST_BASE =
            "story.arc2.beasts.";

    private final Shifter plugin;

    public StoryArcManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;

        if (!plugin.getConfig()
                .contains(
                        ARC_PATH
                )) {

            plugin.getConfig()
                    .set(
                            ARC_PATH,
                            1
                    );

            plugin.saveConfig();
        }
    }

    public int getCurrentArc() {

        return Math.max(
                1,
                Math.min(
                        3,
                        plugin.getConfig()
                                .getInt(
                                        ARC_PATH,
                                        1
                                )
                )
        );
    }

    public boolean isArc(
            int arc
    ) {

        return getCurrentArc()
                ==
                arc;
    }

    public boolean isArcOne() {

        return isArc(
                1
        );
    }

    public boolean isArcTwo() {

        return isArc(
                2
        );
    }

    public boolean isArcThree() {

        return isArc(
                3
        );
    }

    public boolean isPostArcOne() {

        return getCurrentArc()
                >
                1;
    }

    public boolean beastPowersEnabled() {

        return getCurrentArc()
                >=
                3;
    }

    public boolean setCurrentArc(
            int arc
    ) {

        if (arc < 1
                ||
                arc > 3) {

            return false;
        }

        int previous = getCurrentArc();
        plugin.getConfig()
                .set(
                        ARC_PATH,
                        arc
                );

        plugin.saveConfig();

        if (previous != arc && plugin.getCinematicCameraPrototype() != null) {
            plugin.getCinematicCameraPrototype().cancel();
        }
        // Camera diagnostics end even on 2 <-> 3, where reusable encounters continue.
        if (previous != arc && plugin.getCutsceneAdapter() != null) {
            plugin.getCutsceneAdapter().cancel();
        }
        if ((previous == 1) != isArcOne()) {
            plugin.onArcBoundary();
        }

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            player.sendMessage(
                    ChatColor.DARK_PURPLE.toString()
                            +
                            ChatColor.BOLD
                            +
                            "STORY ARC "
                            +
                            arc
                            +
                            ChatColor.GRAY
                            +
                            " is now active."
            );
        }

        return true;
    }

    public boolean isBeastDefeated(
            int beast
    ) {

        if (!validBeast(
                beast
        )) {

            return false;
        }

        return plugin.getConfig()
                .getBoolean(
                        beastPath(
                                beast
                        )
                                +
                                ".defeated",
                        false
                );
    }

    public UUID getBoundPlayerId(
            int beast
    ) {

        if (!validBeast(
                beast
        )) {

            return null;
        }

        String value =
                plugin.getConfig()
                        .getString(
                                beastPath(
                                        beast
                                )
                                        +
                                        ".bound-player"
                        );

        if (value == null
                ||
                value.isBlank()) {

            return null;
        }

        try {

            return UUID.fromString(
                    value
            );

        } catch (IllegalArgumentException ignored) {

            return null;
        }
    }

    public OfflinePlayer getBoundPlayer(
            int beast
    ) {

        UUID id =
                getBoundPlayerId(
                        beast
                );

        return id == null
                ?
                null
                :
                Bukkit.getOfflinePlayer(
                        id
                );
    }

    /**
     * Records a completed Beast encounter and permanently binds that
     * Beast form to one player. Existing bindings are not silently moved.
     */
    public boolean bindBeast(
            int beast,
            Player player
    ) {

        if (!validBeast(
                beast
        )
                ||
                player == null) {

            return false;
        }

        UUID existing =
                getBoundPlayerId(
                        beast
                );

        if (existing != null
                &&
                !existing.equals(
                        player.getUniqueId()
                )) {

            return false;
        }

        String base =
                beastPath(
                        beast
                );

        plugin.getConfig()
                .set(
                        base + ".defeated",
                        true
                );

        plugin.getConfig()
                .set(
                        base + ".bound-player",
                        player.getUniqueId()
                                .toString()
                );

        plugin.saveConfig();

        player.sendTitle(
                "§5§lTHE BINDING HAS CHOSEN",
                "§7Something followed you out of the beast's death.",
                10,
                70,
                20
        );

        player.sendMessage(
                "§5A new form is bound to you. §7Its deeper power remains silent."
        );

        return true;
    }

    public int getCompletedBeastCount() {

        int total =
                0;

        for (int beast = 1;
             beast <= 10;
             beast++) {

            if (isBeastDefeated(
                    beast
            )) {

                total++;
            }
        }

        return total;
    }

    public int getBoundBeastFor(
            UUID playerId
    ) {

        if (playerId == null) {

            return 0;
        }

        for (int beast = 1;
             beast <= 10;
             beast++) {

            UUID bound =
                    getBoundPlayerId(
                            beast
                    );

            if (playerId.equals(
                    bound
            )) {

                return beast;
            }
        }

        return 0;
    }

    public void clearBeastProgress() {

        plugin.getConfig()
                .set(
                        "story.arc2.beasts",
                        null
                );

        plugin.saveConfig();
    }

    private boolean validBeast(
            int beast
    ) {

        return beast >= 1
                &&
                beast <= 10;
    }

    private String beastPath(
            int beast
    ) {

        return BEAST_BASE
                +
                beast;
    }
}
