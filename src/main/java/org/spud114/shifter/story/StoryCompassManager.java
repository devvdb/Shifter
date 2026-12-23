package org.spud114.shifter.story;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.spud114.shifter.Shifter;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

public class StoryCompassManager implements Listener {

    private static final String CONFIG_UNLOCKED_STAGE =
            "story.compass.unlocked-stage";
    private static final String CONFIG_PENDING_STAGE =
            "story.compass.pending-stage";
    private static final String CONFIG_CURRENT_HOLDER =
            "story.compass.current-holder";

    private final Shifter plugin;
    private final ShifterStoryManager storyManager;
    private final ShrineManager shrineManager;
    private final DrifterManager drifterManager;
    private final CrawlerManager crawlerManager;
    private final NamespacedKey stageKey;

    private int glowTick;
    private UUID glowingPlayer;

    public StoryCompassManager(
            Shifter plugin,
            ShifterStoryManager storyManager,
            ShrineManager shrineManager,
            DrifterManager drifterManager,
            CrawlerManager crawlerManager
    ) {
        this.plugin = plugin;
        this.storyManager = storyManager;
        this.shrineManager = shrineManager;
        this.drifterManager = drifterManager;
        this.crawlerManager = crawlerManager;
        this.stageKey = new NamespacedKey(plugin, "story_compass_stage");
    }

    public ItemStack createCompass(int stage) {
        int safeStage = Math.max(1, Math.min(6, stage));

        ItemStack item = new ItemStack(Material.COMPASS);
        ItemMeta raw = item.getItemMeta();

        if (!(raw instanceof CompassMeta meta)) return item;

        meta.setDisplayName(
                ChatColor.GOLD.toString()
                        + ChatColor.BOLD
                        + "Story Compass "
                        + safeStage
        );

        meta.getPersistentDataContainer().set(
                stageKey,
                PersistentDataType.INTEGER,
                safeStage
        );

        applyStageTargetAndLore(meta, safeStage);
        item.setItemMeta(meta);
        return item;
    }

    private void applyStageTargetAndLore(CompassMeta meta, int stage) {
        List<String> lore = new ArrayList<>();
        Location target = getTarget(stage);

        if (stage <= 4) {

            lore.add(
                    ChatColor.GRAY
                            +
                            "Points toward Shrine "
                            +
                            stage
                            +
                            "."
            );

        } else if (stage == 5) {

            lore.add(
                    ChatColor.DARK_RED
                            +
                            "Points toward the Crawler lair entrance."
            );

        } else {

            /*
             * The old Compass-5 Story-Master behavior has
             * moved intact to Story Compass 6.
             */
            lore.add(
                    ChatColor.LIGHT_PURPLE
                            +
                            "Points toward the Story Master."
            );
        }

        if (target != null) {

            applyTarget(
                    meta,
                    target
            );

            /*
             * Shrines / Crawler lair display their fixed
             * destination coordinates.
             *
             * Compass 6 restores the OLD dynamic Story-Master
             * behavior exactly: it points to the moving Story
             * Master but does not expose their coordinates.
             */
            if (stage != 6) {

                lore.add(
                        ChatColor.YELLOW
                                +
                                "Target: "
                                +
                                target.getBlockX()
                                +
                                ", "
                                +
                                target.getBlockY()
                                +
                                ", "
                                +
                                target.getBlockZ()
                );
            }

        } else {

            if (stage == 6) {

                lore.add(
                        ChatColor.RED
                                +
                                "The Story Master cannot currently be located."
                );

            } else {

                lore.add(
                        ChatColor.RED
                                +
                                "Target not configured yet."
                );
            }
        }

        lore.add(ChatColor.DARK_GRAY + "Right-click to refresh.");
        meta.setLore(lore);
    }

    public boolean isStoryCompass(ItemStack item) {
        return getStage(item) > 0;
    }

    public int getStage(ItemStack item) {
        if (item == null || item.getType() != Material.COMPASS) return 0;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return 0;

        Integer stage = meta.getPersistentDataContainer().get(
                stageKey,
                PersistentDataType.INTEGER
        );

        return stage == null ? 0 : stage;
    }

    public void giveCompass(Player player, int stage) {
        if (player == null) return;

        ItemStack compass =
                createCompass(
                        stage
                );

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            compass,
                            player,
                            "story_compass_" + stage
                    );
        }

        giveItem(
                player,
                compass
        );
    }

    /*
     * Story progression is intentionally strict.
     *
     * 0 -> 1 -> 2 -> 3 -> 4 -> 5
     *
     * This prevents a stale pending-stage value from giving
     * a brand-new account a future compass.
     */
    public boolean issueStoryCompass(int stage) {
        if (!plugin.getStoryArcManager().isArcOne()) return false;
        if (stage < 1 || stage > 6) return false;

        int unlocked = plugin.getConfig().getInt(
                CONFIG_UNLOCKED_STAGE,
                0
        );

        if (stage != unlocked + 1) {
            if (stage <= unlocked) return false;

            plugin.getLogger().warning(
                    "Blocked out-of-order Story Compass "
                            + stage
                            + "; unlocked stage is "
                            + unlocked
            );
            return false;
        }

        clearCurrentHolderGlow();

        plugin.getConfig().set(CONFIG_UNLOCKED_STAGE, stage);
        plugin.getConfig().set(CONFIG_CURRENT_HOLDER, null);
        plugin.getConfig().set(CONFIG_PENDING_STAGE, null);
        plugin.saveConfig();

        removeStoryCompassesFromOnlinePlayers();

        /*
         * The Stage-3 Drifter calls issueStoryCompass(4)
         * only when its real death sequence completes.
         * That is the Stage-3 reward trigger.
         */
        if (stage == 4 && plugin.getRewardManager() != null) {
            plugin.getRewardManager().rewardAfterStageThreeDrifter();
        }

        List<Player> candidates = new ArrayList<>(
                storyManager.getOnlineSurvivors()
        );

        if (candidates.isEmpty()) {
            plugin.getConfig().set(CONFIG_PENDING_STAGE, stage);
            plugin.saveConfig();
            return true;
        }

        Collections.shuffle(candidates);
        deliverIssuedCompass(candidates.get(0), stage);
        return true;
    }

    private void deliverIssuedCompass(Player player, int stage) {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        giveCompass(player, stage);

        plugin.getConfig().set(CONFIG_PENDING_STAGE, null);
        plugin.getConfig().set(
                CONFIG_CURRENT_HOLDER,
                player.getUniqueId().toString()
        );
        plugin.saveConfig();

        applyCompassGlow(
                player
        );

        player.sendMessage(
                "§6§lYou received Story Compass "
                        +
                        stage
                        +
                        "§6."
        );

        String subtitle;

        if (stage == 5) {

            subtitle =
                    "§4A signal points toward the Crawler lair.";

        } else if (stage == 6) {

            subtitle =
                    "§5The final signal is moving.";

        } else {

            subtitle =
                    "§7The next shrine has been revealed.";
        }

        player.sendTitle(
                "§6§lSTORY COMPASS "
                        +
                        stage,
                subtitle,
                8,
                45,
                12
        );
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();

        plugin.getArcTasks().later(() -> {
            if (!player.isOnline()) return;
            int pending = plugin.getConfig().getInt(CONFIG_PENDING_STAGE, 0);
            int unlocked = plugin.getConfig().getInt(CONFIG_UNLOCKED_STAGE, 0);
            if (pending <= 0 || pending != unlocked) return;
            if (storyManager.getOnlineSurvivors().contains(player)) deliverIssuedCompass(player, pending);
        }, 5L);
    }

    /*
     * Stages 1-4 still use the fixed Shrine setter flow.
     * Stage 5 is configured separately with the Crawler
     * lair entrance stick.
     */
    public void setFixedTarget(int stage, Location location) {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (stage < 1 || stage > 4
                || location == null
                || location.getWorld() == null) {
            return;
        }

        Location target = location.clone();
        saveLocation("story.compass.targets." + stage, target);

        shrineManager.setShrine(stage, target);

        if (stage == 3 && drifterManager != null) {
            drifterManager.setStageThreeAnchor(target);
        }
    }

    @EventHandler
    public void onCompassUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR
                && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = event.getItem();
        int stage = getStage(item);
        if (stage <= 0) return;

        event.setCancelled(true);

        ItemMeta raw = item.getItemMeta();
        if (!(raw instanceof CompassMeta meta)) return;

        Location target = getTarget(stage);

        if (target == null) {

            if (stage == 6) {

                event.getPlayer()
                        .sendMessage(
                                ChatColor.RED
                                        +
                                        "The Story Master cannot currently be located."
                        );

            } else {

                event.getPlayer()
                        .sendMessage(
                                "§cStory Compass "
                                        +
                                        stage
                                        +
                                        " does not have a configured target."
                        );
            }

            return;
        }

        applyStageTargetAndLore(meta, stage);
        item.setItemMeta(meta);

        if (stage == 6) {

            event.getPlayer()
                    .sendMessage(
                            ChatColor.GOLD
                                    +
                                    "The compass needle shifts."
                    );

        } else {

            event.getPlayer()
                    .sendMessage(
                            "§6The compass needle shifts toward §f"
                                    +
                                    target.getBlockX()
                                    +
                                    ", "
                                    +
                                    target.getBlockY()
                                    +
                                    ", "
                                    +
                                    target.getBlockZ()
                    );
        }
    }

    private Location getTarget(
            int stage
    ) {

        if (stage == 5) {

            return crawlerManager == null
                    ?
                    null
                    :
                    crawlerManager.getLairEntrance();
        }

        if (stage == 6) {

            Player storyMaster =
                    Bukkit.getPlayerExact(
                            storyManager.getStoryMasterName()
                    );

            if (storyMaster == null
                    ||
                    !storyMaster.isOnline()) {

                return null;
            }

            return storyMaster.getLocation();
        }

        return loadLocation(
                "story.compass.targets."
                        +
                        stage
        );
    }

    private void applyTarget(CompassMeta meta, Location target) {
        meta.setLodestone(target);
        meta.setLodestoneTracked(false);
    }

    public void resetProgression() {

        clearCurrentHolderGlow();

        plugin.getConfig().set(CONFIG_UNLOCKED_STAGE, null);
        plugin.getConfig().set(CONFIG_PENDING_STAGE, null);
        plugin.getConfig().set(CONFIG_CURRENT_HOLDER, null);
        plugin.saveConfig();

        removeStoryCompassesFromOnlinePlayers();
    }

    private void removeStoryCompassesFromOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {

            boolean removedAny =
                    false;

            for (int slot = 0; slot < player.getInventory().getSize(); slot++) {
                ItemStack item = player.getInventory().getItem(slot);

                if (isStoryCompass(item)) {
                    player.getInventory().setItem(slot, null);
                    removedAny = true;
                }
            }

            if (removedAny) {

                player.removePotionEffect(
                        PotionEffectType.GLOWING
                );
            }
        }
    }

    /**
     * Keeps the actual compass holder glowing even if players deliberately
     * hand the current compass to one another.
     */
    public void tick() {
        if (!plugin.getStoryArcManager().isArcOne()) return;

        glowTick++;

        if (glowTick % 20
                !=
                0) {

            return;
        }

        Player actualHolder =
                null;

        int activeStage =
                plugin.getConfig()
                        .getInt(
                                CONFIG_UNLOCKED_STAGE,
                                0
                        );

        if (activeStage <= 0) {

            clearCurrentHolderGlow();
            return;
        }

        for (Player player :
                Bukkit.getOnlinePlayers()) {

            if (hasCompassStage(
                    player,
                    activeStage
            )) {

                actualHolder =
                        player;

                break;
            }
        }

        String configured =
                plugin.getConfig()
                        .getString(
                                CONFIG_CURRENT_HOLDER
                        );

        UUID configuredId =
                null;

        if (configured != null) {

            try {

                configuredId =
                        UUID.fromString(
                                configured
                        );

            } catch (IllegalArgumentException ignored) {
            }
        }

        if (actualHolder == null) {

            if (configuredId != null) {

                Player old =
                        Bukkit.getPlayer(
                                configuredId
                        );

                if (old != null) {

                    old.removePotionEffect(
                            PotionEffectType.GLOWING
                    );
                }
            }

            return;
        }

        if (configuredId == null
                ||
                !configuredId.equals(
                        actualHolder.getUniqueId()
                )) {

            if (configuredId != null) {

                Player old =
                        Bukkit.getPlayer(
                                configuredId
                        );

                if (old != null) {

                    old.removePotionEffect(
                            PotionEffectType.GLOWING
                    );
                }
            }

            plugin.getConfig()
                    .set(
                            CONFIG_CURRENT_HOLDER,
                            actualHolder.getUniqueId()
                                    .toString()
                    );

            plugin.saveConfig();
        }

        applyCompassGlow(
                actualHolder
        );
    }

    private boolean hasCompassStage(
            Player player,
            int stage
    ) {

        for (ItemStack item :
                player.getInventory()
                        .getContents()) {

            if (getStage(
                    item
            )
                    ==
                    stage) {

                return true;
            }
        }

        return false;
    }

    private void applyCompassGlow(
            Player player
    ) {

        if (player == null
                ||
                !player.isOnline()) {

            return;
        }

        glowingPlayer = player.getUniqueId();
        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.GLOWING,
                        20 * 60 * 60,
                        0,
                        false,
                        false,
                        false
                )
        );
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getUniqueId().equals(glowingPlayer)) stopGlow();
    }

    public void stopGlow() {
        if (glowingPlayer == null) return;
        Player player = Bukkit.getPlayer(glowingPlayer);
        glowingPlayer = null;
        if (player == null) return;
        PotionEffect effect = player.getPotionEffect(PotionEffectType.GLOWING);
        if (effect != null && effect.getAmplifier() == 0 && !effect.hasParticles() && !effect.hasIcon()) {
            player.removePotionEffect(PotionEffectType.GLOWING);
        }
    }

    private void clearCurrentHolderGlow() {

        String value =
                plugin.getConfig()
                        .getString(
                                CONFIG_CURRENT_HOLDER
                        );

        if (value == null) {

            return;
        }

        try {

            UUID id =
                    UUID.fromString(
                            value
                    );

            Player player =
                    Bukkit.getPlayer(
                            id
                    );

            if (player != null) {

                player.removePotionEffect(
                        PotionEffectType.GLOWING
                );
            }

        } catch (IllegalArgumentException ignored) {
        }
    }

    private void giveItem(Player player, ItemStack item) {
        var leftovers = player.getInventory().addItem(item);

        for (ItemStack extra : leftovers.values()) {
            player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    extra
            );
        }
    }

    private void saveLocation(String path, Location location) {
        plugin.getConfig().set(path + ".world", location.getWorld().getName());
        plugin.getConfig().set(path + ".x", location.getX());
        plugin.getConfig().set(path + ".y", location.getY());
        plugin.getConfig().set(path + ".z", location.getZ());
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
                plugin.getConfig().getDouble(path + ".z")
        );
    }
}
