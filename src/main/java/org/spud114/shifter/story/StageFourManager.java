package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StageFourManager implements Listener {

    private static final String CONFIG_BASE =
            "story.shrine4.lift-destination";

    private final Shifter plugin;
    private final NamespacedKey setterKey;

    private boolean triggered;
    private boolean drifterDefeated;

    public StageFourManager(
            Shifter plugin
    ) {
        this.plugin = plugin;
        this.setterKey =
                new NamespacedKey(
                        plugin,
                        "stage4_shrine_lift_setter"
                );
    }

    public ItemStack createLiftSetter() {

        ItemStack item =
                new ItemStack(Material.STICK);

        ItemMeta meta = item.getItemMeta();

        if (meta == null) {
            return item;
        }

        meta.setDisplayName(
                "§6§lShrine 4 Lift Destination Setter"
        );

        meta.setLore(
                List.of(
                        "§7Right-click the block where",
                        "§7the Stage-4 players should be lifted."
                )
        );

        meta.getPersistentDataContainer()
                .set(
                        setterKey,
                        PersistentDataType.BYTE,
                        (byte) 1
                );

        item.setItemMeta(meta);

        return item;
    }

    public void giveLiftSetter(
            Player player
    ) {
        if (player == null) {
            return;
        }
        player.getInventory()
                .addItem(createLiftSetter());
    }

    private boolean isSetter(
            ItemStack item
    ) {
        if (item == null
                || item.getType() != Material.STICK) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }

        Byte marker =
                meta.getPersistentDataContainer()
                        .get(
                                setterKey,
                                PersistentDataType.BYTE
                        );

        return marker != null
                && marker == (byte) 1;
    }

    @EventHandler
    public void onSetterUse(
            PlayerInteractEvent event
    ) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        if (!isSetter(event.getItem())) {
            return;
        }
        if (event.getClickedBlock() == null) {
            return;
        }

        event.setCancelled(true);

        Player player = event.getPlayer();
        if (!player.isOp()) {
            return;
        }

        Location destination =
                event.getClickedBlock()
                        .getLocation()
                        .add(0.5, 1.0, 0.5);

        destination.setYaw(
                player.getLocation().getYaw()
        );
        destination.setPitch(
                player.getLocation().getPitch()
        );

        saveDestination(destination);

        player.sendMessage(
                "§aShrine 4 lift destination saved at "
                        + String.format(
                        "%.1f, %.1f, %.1f",
                        destination.getX(),
                        destination.getY(),
                        destination.getZ()
                )
        );

        if (event.getItem() != null) {
            event.getItem().setAmount(0);
        }
    }

    private void saveDestination(
            Location location
    ) {
        plugin.getConfig().set(
                CONFIG_BASE + ".world",
                location.getWorld().getName()
        );
        plugin.getConfig().set(
                CONFIG_BASE + ".x",
                location.getX()
        );
        plugin.getConfig().set(
                CONFIG_BASE + ".y",
                location.getY()
        );
        plugin.getConfig().set(
                CONFIG_BASE + ".z",
                location.getZ()
        );
        plugin.getConfig().set(
                CONFIG_BASE + ".yaw",
                location.getYaw()
        );
        plugin.getConfig().set(
                CONFIG_BASE + ".pitch",
                location.getPitch()
        );
        plugin.saveConfig();
    }

    public Location getDestination() {

        String worldName =
                plugin.getConfig()
                        .getString(CONFIG_BASE + ".world");

        if (worldName == null) {
            return null;
        }

        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            return null;
        }

        if (!plugin.getConfig()
                .contains(CONFIG_BASE + ".x")) {
            return null;
        }

        return new Location(
                world,
                plugin.getConfig().getDouble(CONFIG_BASE + ".x"),
                plugin.getConfig().getDouble(CONFIG_BASE + ".y"),
                plugin.getConfig().getDouble(CONFIG_BASE + ".z"),
                (float) plugin.getConfig().getDouble(CONFIG_BASE + ".yaw"),
                (float) plugin.getConfig().getDouble(CONFIG_BASE + ".pitch")
        );
    }

    public boolean handleStageFourShrineHit(
            ShrineManager.ShrineInstance shrine,
            Player attacker
    ) {
        if (!plugin.getStoryArcManager().isArcOne()) return false;
        if (shrine == null
                || shrine.getStage() != 4) {
            return false;
        }

        if (drifterDefeated) {
            return false;
        }

        if (triggered) {
            attacker.sendMessage(
                    "§cThe fourth shrine is protected while the Drifter lives."
            );
            return true;
        }

        Location destination = getDestination();
        if (destination == null) {
            attacker.sendMessage(
                    "§cShrine 4 lift destination is not configured."
            );
            attacker.sendMessage(
                    "§eUse /shift item setshrine first."
            );
            return true;
        }

        triggered = true;

        beginLiftSequence(
                shrine.getCenter(),
                destination,
                attacker
        );

        return true;
    }

    private void beginLiftSequence(
            Location shrine,
            Location destination,
            Player attacker
    ) {
        List<Player> players = new ArrayList<>();

        for (Player player :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {

            if (player.getWorld() == shrine.getWorld()) {
                players.add(player);
            }
        }

        /*
         * The player who actually triggers Shrine 4 is
         * always included in the lift, even when that
         * player is the Story Master testing the encounter.
         */
        if (attacker != null
                && attacker.isOnline()
                && attacker.getWorld() == shrine.getWorld()
                && !players.contains(attacker)) {

            players.add(attacker);
        }

        if (players.isEmpty()) {
            plugin.getDrifterManager()
                    .spawnStageFourDrifter(
                            destination.clone().add(0, 4, 0)
                    );
            return;
        }

        Map<UUID, Location> starts = new HashMap<>();
        Map<UUID, Location> ends = new HashMap<>();

        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            plugin.getArcTasks().beginTravel(player);
            starts.put(
                    player.getUniqueId(),
                    player.getLocation().clone()
            );

            double angle =
                    players.size() == 1
                            ? 0.0
                            : Math.PI * 2.0 * i / players.size();

            Location end =
                    destination.clone()
                            .add(
                                    Math.cos(angle) * 3.0,
                                    0,
                                    Math.sin(angle) * 3.0
                            );

            ends.put(player.getUniqueId(), end);

            player.sendTitle(
                    "§5§lTHE FOURTH SHRINE AWAKENS",
                    "§7Something pulls you away...",
                    5,
                    50,
                    10
            );
            player.playSound(
                    player.getLocation(),
                    Sound.ENTITY_WARDEN_HEARTBEAT,
                    2.0f,
                    0.6f
            );
        }

        plugin.getArcTasks().track(new BukkitRunnable() {
            private int tick;
            private static final int DURATION = 60;

            @Override
            public void run() {
                tick++;

                double t = Math.min(1.0, tick / (double) DURATION);
                double eased = t * t * (3.0 - 2.0 * t);

                for (Player player : players) {
                    if (!player.isOnline()) {
                        continue;
                    }

                    Location start = starts.get(player.getUniqueId());
                    Location end = ends.get(player.getUniqueId());
                    if (start == null || end == null) {
                        continue;
                    }

                    double x = start.getX() + (end.getX() - start.getX()) * eased;
                    double y = start.getY() + (end.getY() - start.getY()) * eased
                            + Math.sin(Math.PI * t) * 10.0;
                    double z = start.getZ() + (end.getZ() - start.getZ()) * eased;

                    Location next =
                            new Location(
                                    end.getWorld(),
                                    x,
                                    y,
                                    z,
                                    end.getYaw(),
                                    end.getPitch()
                            );

                    // Teleporting intentionally phases through blocks.
                    player.teleport(next);
                    player.setFallDistance(0);

                    player.getWorld().spawnParticle(
                            Particle.SCULK_SOUL,
                            player.getLocation().clone().add(0, 1, 0),
                            4,
                            0.5,
                            0.8,
                            0.5,
                            0.02
                    );
                }

                if (tick < DURATION) {
                    return;
                }

                cancel();

                for (Player player : players) {
                    plugin.getArcTasks().release(player);
                    if (!player.isOnline()) {
                        continue;
                    }
                    Location end = ends.get(player.getUniqueId());
                    if (end != null) {
                        player.teleport(end);
                        player.setFallDistance(0);
                    }
                }

                destination.getWorld().playSound(
                        destination,
                        Sound.ENTITY_ELDER_GUARDIAN_CURSE,
                        3.0f,
                        0.65f
                );

                plugin.getDrifterManager()
                        .spawnStageFourDrifter(
                                destination.clone().add(0, 4, 0)
                        );
            }
        }.runTaskTimer(plugin, 1L, 1L));
    }

    /*
     * ========================================
     * NEW / RESET SHRINE
     * ========================================
     *
     * Called whenever /shift item setcompass 4 places
     * Shrine 4 again. The saved setshrine destination is
     * intentionally preserved.
     */
    public void onStageFourShrinePlaced() {

        triggered = false;

        drifterDefeated = false;

        plugin.getDrifterManager()
                .removeStageFour();
    }

    /*
     * ========================================
     * SHRINE 4 FINALLY DESTROYED
     * ========================================
     *
     * Stage 4 uses the Drifter boss INSTEAD of the
     * ordinary zombie/wither-skeleton guardian wave.
     */
    public void onStageFourShrineDestroyed(
            Location center
    ) {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        triggered = false;

        for (Player player :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {

            player.sendTitle(
                    "§6§lTHE FOURTH SHRINE HAS FALLEN",
                    "§4A fifth signal wakes beneath the world.",
                    10,
                    55,
                    15
            );

            player.playSound(
                    player.getLocation(),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    2.0f,
                    1.0f
            );
        }

        /*
         * No second Matrix instruction.
         *
         * Story Compass 5 now points to the configured
         * Crawler lair entrance.
         */
        if (plugin.getCompassManager() != null) {

            plugin.getCompassManager()
                    .issueStoryCompass(
                            5
                    );
        }
    }

    public void onStageFourDrifterDefeated() {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        drifterDefeated = true;

        if (plugin.getRewardManager() != null) {

            plugin.getRewardManager()
                    .rewardAfterStageFourDrifter();
        }

        for (Player player :
                plugin.getStoryManager()
                        .getOnlineParticipants()) {
            player.sendMessage(
                    "§6§lTHE FOURTH DRIFTER HAS FALLEN."
            );
            player.sendMessage(
                    "§7The shrine can be attacked again."
            );
            player.playSound(
                    player.getLocation(),
                    Sound.UI_TOAST_CHALLENGE_COMPLETE,
                    2.0f,
                    1.0f
            );
        }
    }

    public void resetRuntime() {
        triggered = false;
        drifterDefeated = false;
        plugin.getDrifterManager().removeStageFour();
    }
}
