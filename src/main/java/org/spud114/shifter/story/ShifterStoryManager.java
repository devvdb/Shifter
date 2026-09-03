package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class ShifterStoryManager {

    private static final String CONFIG_PATH =
            "story.roles";

    private static final String STORY_MASTER_NAME =
            "mrSpud114_";

    private final JavaPlugin plugin;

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

    public String getStoryMasterName() {

        return STORY_MASTER_NAME;
    }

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
     * GENERIC ROLE
     * ========================================
     */

    private void setUniqueRole(
            UUID playerId,
            ShifterRole role
    ) {

        if (playerId == null
                ||
                role == null
                ||
                isStoryMaster(
                        playerId
                )) {

            return;
        }

        /*
         * Only one player may hold each special role.
         */
        roles.entrySet()
                .removeIf(
                        entry ->
                                entry.getValue()
                                        ==
                                        role
                );

        /*
         * A player only holds ONE special role.
         */
        roles.remove(
                playerId
        );

        roles.put(
                playerId,
                role
        );

        save();
    }

    /*
     * ========================================
     * MATRIX BEARER
     * ========================================
     */

    public void setMatrixBearer(
            UUID playerId
    ) {

        setUniqueRole(
                playerId,
                ShifterRole.MATRIX_BEARER
        );
    }

    public boolean isMatrixBearer(
            Player player
    ) {

        return player != null
                &&
                isMatrixBearer(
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

        return findRoleHolder(
                ShifterRole.MATRIX_BEARER
        );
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
     * SNIPER
     * ========================================
     */

    public void setSniper(
            UUID playerId
    ) {

        setUniqueRole(
                playerId,
                ShifterRole.SNIPER
        );
    }

    public boolean isSniper(
            Player player
    ) {

        return player != null
                &&
                getRole(
                        player.getUniqueId()
                )
                        ==
                        ShifterRole.SNIPER;
    }

    public UUID getSniperId() {

        return findRoleHolder(
                ShifterRole.SNIPER
        );
    }

    public Player getOnlineSniper() {

        UUID id =
                getSniperId();

        return id == null
                ?
                null
                :
                Bukkit.getPlayer(
                        id
                );
    }

    /*
     * ========================================
     * TECHNICIAN
     * ========================================
     */

    public void setTechnician(
            UUID playerId
    ) {

        setUniqueRole(
                playerId,
                ShifterRole.TECHNICIAN
        );
    }

    public boolean isTechnician(
            Player player
    ) {

        return player != null
                &&
                getRole(
                        player.getUniqueId()
                )
                        ==
                        ShifterRole.TECHNICIAN;
    }

    public UUID getTechnicianId() {

        return findRoleHolder(
                ShifterRole.TECHNICIAN
        );
    }

    public Player getOnlineTechnician() {

        UUID id =
                getTechnicianId();

        return id == null
                ?
                null
                :
                Bukkit.getPlayer(
                        id
                );
    }

    private UUID findRoleHolder(
            ShifterRole role
    ) {

        for (Map.Entry<UUID, ShifterRole> entry :
                roles.entrySet()) {

            if (entry.getValue()
                    ==
                    role) {

                return entry.getKey();
            }
        }

        return null;
    }

    /*
     * ========================================
     * REMOVE
     * ========================================
     */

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

    public void clearAllRoles() {

        roles.clear();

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

    /*
     * ========================================
     * SURVIVOR
     * ========================================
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

        /*
         * Any stored special role means this player
         * is NOT a regular Survivor.
         */
        return getRole(
                player.getUniqueId()
        )
                ==
                null;
    }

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
     * ALL PARTICIPANTS EXCEPT STORY MASTER
     * ========================================
     */

    public List<Player> getOnlineParticipants() {

        List<Player> participants =
                new ArrayList<>();

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (!isStoryMaster(
                    player
            )) {

                participants.add(
                        player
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
                !=
                null) {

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

            plugin.getConfig()
                    .set(
                            CONFIG_PATH
                                    +
                                    "."
                                    +
                                    entry.getKey(),
                            entry.getValue()
                                    .name()
                    );
        }

        plugin.saveConfig();
    }
}