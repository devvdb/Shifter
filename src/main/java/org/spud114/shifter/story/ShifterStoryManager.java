package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.*;

public class ShifterStoryManager {

    private static final String CONFIG_PATH =
            "story.roles";

    /*
     * For now, this is the protected Story Master.
     */
    private static final String STORY_MASTER_NAME =
            "mrSpud114_";

    private final JavaPlugin plugin;

    /*
     * Only special roles need to be persisted.
     *
     * Everyone else automatically becomes a Survivor.
     */
    private final Map<UUID, ShifterRole> roles =
            new HashMap<>();

    public ShifterStoryManager(
            JavaPlugin plugin
    ) {

        this.plugin =
                plugin;

        load();
    }

    /*
     * ========================================
     * STORY MASTER
     * ========================================
     */

    public boolean isStoryMaster(
            Player player
    ) {

        if (player == null) {
            return false;
        }

        return player.getName()
                .equalsIgnoreCase(
                        STORY_MASTER_NAME
                );
    }

    public boolean isStoryMaster(
            UUID playerId
    ) {

        if (playerId == null) {
            return false;
        }

        OfflinePlayer player =
                Bukkit.getOfflinePlayer(
                        playerId
                );

        String name =
                player.getName();

        return name != null
                &&
                name.equalsIgnoreCase(
                        STORY_MASTER_NAME
                );
    }

    /*
     * ========================================
     * MATRIX BEARER
     * ========================================
     */

    public void setMatrixBearer(
            UUID playerId
    ) {

        if (playerId == null) {
            return;
        }

        /*
         * Story Master can never become Matrix Bearer.
         */
        if (isStoryMaster(
                playerId
        )) {

            return;
        }

        /*
         * Only one Matrix Bearer at a time.
         */
        roles.entrySet()
                .removeIf(
                        entry ->
                                entry.getValue()
                                        ==
                                        ShifterRole.MATRIX_BEARER
                );

        roles.put(
                playerId,
                ShifterRole.MATRIX_BEARER
        );

        save();
    }

    public void removeRole(
            UUID playerId
    ) {

        if (playerId == null) {
            return;
        }

        roles.remove(
                playerId
        );

        save();
    }

    public ShifterRole getRole(
            UUID playerId
    ) {

        if (playerId == null) {
            return null;
        }

        return roles.get(
                playerId
        );
    }

    public boolean isMatrixBearer(
            Player player
    ) {

        if (player == null) {
            return false;
        }

        return isMatrixBearer(
                player.getUniqueId()
        );
    }

    public boolean isMatrixBearer(
            UUID playerId
    ) {

        return getRole(
                playerId
        )
                ==
                ShifterRole.MATRIX_BEARER;
    }

    public UUID getMatrixBearerId() {

        for (Map.Entry<UUID, ShifterRole> entry :
                roles.entrySet()) {

            if (entry.getValue()
                    ==
                    ShifterRole.MATRIX_BEARER) {

                return entry.getKey();
            }
        }

        return null;
    }

    public Player getOnlineMatrixBearer() {

        UUID id =
                getMatrixBearerId();

        if (id == null) {
            return null;
        }

        return Bukkit.getPlayer(
                id
        );
    }

    /*
     * ========================================
     * SURVIVOR
     * ========================================
     *
     * Survivor means:
     *
     * - online player
     * - not Story Master
     * - not Matrix Bearer
     */

    public boolean isSurvivor(
            Player player
    ) {

        if (player == null) {
            return false;
        }

        if (isStoryMaster(
                player
        )) {

            return false;
        }

        if (isMatrixBearer(
                player
        )) {

            return false;
        }

        return true;
    }

    /*
     * ========================================
     * ONLINE SURVIVORS
     * ========================================
     */

    public List<Player> getOnlineSurvivors() {

        List<Player> survivors =
                new ArrayList<>();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (isSurvivor(
                    player
            )) {

                survivors.add(
                        player
                );
            }
        }

        return survivors;
    }

    /*
     * ========================================
     * ALL STORY PARTICIPANTS
     * ========================================
     *
     * Matrix Bearer + Survivors.
     *
     * Story Master is excluded.
     */

    public List<Player> getOnlineParticipants() {

        List<Player> participants =
                new ArrayList<>();

        Player bearer =
                getOnlineMatrixBearer();

        if (bearer != null
                &&
                bearer.isOnline()) {

            participants.add(
                    bearer
            );
        }

        for (Player survivor :
                getOnlineSurvivors()) {

            if (!participants.contains(
                    survivor
            )) {

                participants.add(
                        survivor
                );
            }
        }

        return participants;
    }

    /*
     * ========================================
     * ROLE DATA
     * ========================================
     */

    public Map<UUID, ShifterRole> getRoles() {

        return Collections.unmodifiableMap(
                roles
        );
    }

    public String getPlayerName(
            UUID playerId
    ) {

        Player online =
                Bukkit.getPlayer(
                        playerId
                );

        if (online != null) {
            return online.getName();
        }

        OfflinePlayer offline =
                Bukkit.getOfflinePlayer(
                        playerId
                );

        if (offline.getName()
                != null) {

            return offline.getName();
        }

        return playerId.toString();
    }

    /*
     * ========================================
     * LOAD
     * ========================================
     */

    private void load() {

        roles.clear();

        ConfigurationSection section =
                plugin.getConfig()
                        .getConfigurationSection(
                                CONFIG_PATH
                        );

        if (section == null) {
            return;
        }

        for (String uuidText :
                section.getKeys(
                        false
                )) {

            try {

                UUID uuid =
                        UUID.fromString(
                                uuidText
                        );

                String roleText =
                        section.getString(
                                uuidText
                        );

                if (roleText == null) {
                    continue;
                }

                ShifterRole role =
                        ShifterRole.valueOf(
                                roleText
                        );

                roles.put(
                        uuid,
                        role
                );

            } catch (IllegalArgumentException exception) {

                plugin.getLogger()
                        .warning(
                                "Invalid Shifter story role entry: "
                                        +
                                        uuidText
                        );
            }
        }
    }

    /*
     * ========================================
     * SAVE
     * ========================================
     */

    public void save() {

        plugin.getConfig()
                .set(
                        CONFIG_PATH,
                        null
                );

        for (Map.Entry<UUID, ShifterRole> entry :
                roles.entrySet()) {

            String path =
                    CONFIG_PATH
                            +
                            "."
                            +
                            entry.getKey();

            plugin.getConfig()
                    .set(
                            path,
                            entry.getValue()
                                    .name()
                    );
        }

        plugin.saveConfig();
    }
}