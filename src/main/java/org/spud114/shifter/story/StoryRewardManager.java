package org.spud114.shifter.story;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.spud114.shifter.Shifter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StoryRewardManager implements Listener {

    private static final String CONFIG_STAGE3_REWARDED =
            "story.rewards.stage3-drifter";

    private static final String CONFIG_STAGE4_REWARDED =
            "story.rewards.stage4-drifter";

    private static final int LEVITATION_MATRIX_CHARGES = 3;
    private static final int ANTITOXIN_CHARGES = 3;

    private static final long LEVITATION_COOLDOWN_MILLIS = 25_000L;
    private static final long ANTITOXIN_COOLDOWN_MILLIS = 15_000L;

    private final Shifter plugin;
    private final NamespacedKey rewardTypeKey;
    private final NamespacedKey chargesKey;

    private final Map<UUID, Long> levitationCooldowns = new HashMap<>();
    private final Map<UUID, Long> antitoxinCooldowns = new HashMap<>();

    public StoryRewardManager(Shifter plugin) {
        this.plugin = plugin;
        this.rewardTypeKey = new NamespacedKey(plugin, "story_reward_type");
        this.chargesKey = new NamespacedKey(plugin, "story_reward_charges");
    }

    public void rewardAfterStageThreeDrifter() {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (plugin.getConfig().getBoolean(CONFIG_STAGE3_REWARDED, false)) {
            return;
        }

        plugin.getConfig().set(CONFIG_STAGE3_REWARDED, true);
        plugin.saveConfig();

        for (Player player : plugin.getStoryManager().getOnlineParticipants()) {
            giveItem(player, createLevitationMatrix());

            player.sendTitle(
                    "§d§lDRIFTER REWARD",
                    "§fLevitation Matrix acquired",
                    8, 45, 12
            );

            player.sendMessage(
                    "§dLevitation Matrix: §fright-click while falling to lift yourself and gain Slow Falling."
            );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_AMETHYST_BLOCK_RESONATE,
                    1.6f,
                    1.15f
            );
        }
    }

    public void rewardAfterStageFourDrifter() {
        if (!plugin.getStoryArcManager().isArcOne()) return;
        if (plugin.getConfig().getBoolean(CONFIG_STAGE4_REWARDED, false)) {
            return;
        }

        plugin.getConfig().set(CONFIG_STAGE4_REWARDED, true);
        plugin.saveConfig();

        for (Player player : plugin.getStoryManager().getOnlineParticipants()) {
            giveItem(player, createCrawlerAntitoxin());

            player.sendTitle(
                    "§c§lDRIFTER REWARD",
                    "§fCrawler Antitoxin acquired",
                    8, 45, 12
            );

            player.sendMessage(
                    "§cCrawler Antitoxin: §fremoves Wither/Slowness and briefly grants Resistance."
            );

            player.playSound(
                    player.getLocation(),
                    Sound.BLOCK_BREWING_STAND_BREW,
                    1.4f,
                    1.15f
            );
        }
    }

    public ItemStack createLevitationMatrix() {
        ItemStack item = new ItemStack(Material.AMETHYST_SHARD);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName("§d§lLevitation Matrix");
        meta.getPersistentDataContainer().set(
                rewardTypeKey,
                PersistentDataType.STRING,
                "levitation"
        );
        meta.getPersistentDataContainer().set(
                chargesKey,
                PersistentDataType.INTEGER,
                LEVITATION_MATRIX_CHARGES
        );
        meta.setLore(levitationLore(LEVITATION_MATRIX_CHARGES));
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack createCrawlerAntitoxin() {
        ItemStack item = new ItemStack(Material.FERMENTED_SPIDER_EYE);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;

        meta.setDisplayName("§c§lCrawler Antitoxin");
        meta.getPersistentDataContainer().set(
                rewardTypeKey,
                PersistentDataType.STRING,
                "antitoxin"
        );
        meta.getPersistentDataContainer().set(
                chargesKey,
                PersistentDataType.INTEGER,
                ANTITOXIN_CHARGES
        );
        meta.setLore(antitoxinLore(ANTITOXIN_CHARGES));
        item.setItemMeta(meta);
        return item;
    }

    @EventHandler
    public void onUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;

        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR
                && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        ItemStack item = event.getItem();
        if (item == null) return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null) return;

        String type = meta.getPersistentDataContainer().get(
                rewardTypeKey,
                PersistentDataType.STRING
        );

        if (type == null) return;

        event.setCancelled(true);

        if (type.equals("levitation")) {
            useLevitationMatrix(event.getPlayer(), item);
            return;
        }

        if (type.equals("antitoxin")) {
            useAntitoxin(event.getPlayer(), item);
        }
    }

    private void useLevitationMatrix(Player player, ItemStack item) {
        long now = System.currentTimeMillis();
        long readyAt = levitationCooldowns.getOrDefault(player.getUniqueId(), 0L);

        if (now < readyAt) {
            long seconds = Math.max(1L, (readyAt - now + 999L) / 1000L);
            player.sendMessage("§cLevitation Matrix recharging: " + seconds + "s");
            return;
        }

        if (!consumeCharge(item, "levitation")) {
            player.sendMessage("§cThe Levitation Matrix is empty.");
            return;
        }

        levitationCooldowns.put(
                player.getUniqueId(),
                now + LEVITATION_COOLDOWN_MILLIS
        );

        player.setFallDistance(0);

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.LEVITATION,
                        28,
                        2,
                        false,
                        false,
                        true
                )
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        20 * 12,
                        0,
                        false,
                        false,
                        true
                )
        );

        player.playSound(
                player.getLocation(),
                Sound.BLOCK_BEACON_ACTIVATE,
                1.2f,
                1.5f
        );
    }

    private void useAntitoxin(Player player, ItemStack item) {
        long now = System.currentTimeMillis();
        long readyAt = antitoxinCooldowns.getOrDefault(player.getUniqueId(), 0L);

        if (now < readyAt) {
            long seconds = Math.max(1L, (readyAt - now + 999L) / 1000L);
            player.sendMessage("§cCrawler Antitoxin recharging: " + seconds + "s");
            return;
        }

        if (!consumeCharge(item, "antitoxin")) {
            player.sendMessage("§cThe Crawler Antitoxin is empty.");
            return;
        }

        antitoxinCooldowns.put(
                player.getUniqueId(),
                now + ANTITOXIN_COOLDOWN_MILLIS
        );

        player.removePotionEffect(PotionEffectType.WITHER);
        player.removePotionEffect(PotionEffectType.SLOWNESS);

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.RESISTANCE,
                        20 * 5,
                        1,
                        false,
                        false,
                        true
                )
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.REGENERATION,
                        20 * 4,
                        0,
                        false,
                        false,
                        true
                )
        );

        player.playSound(
                player.getLocation(),
                Sound.ENTITY_PLAYER_LEVELUP,
                1.0f,
                1.45f
        );
    }

    private boolean consumeCharge(ItemStack item, String type) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return false;

        Integer charges = meta.getPersistentDataContainer().get(
                chargesKey,
                PersistentDataType.INTEGER
        );

        if (charges == null || charges <= 0) return false;

        charges--;

        if (charges <= 0) {
            item.setAmount(0);
            return true;
        }

        meta.getPersistentDataContainer().set(
                chargesKey,
                PersistentDataType.INTEGER,
                charges
        );

        meta.setLore(
                type.equals("levitation")
                        ? levitationLore(charges)
                        : antitoxinLore(charges)
        );

        item.setItemMeta(meta);
        return true;
    }

    private List<String> levitationLore(int charges) {
        return List.of(
                "§7Right-click to rise and",
                "§7gain Slow Falling.",
                "",
                "§dCharges: §f" + charges,
                "§8Reward from the Third Drifter"
        );
    }

    private List<String> antitoxinLore(int charges) {
        return List.of(
                "§7Removes Wither and Slowness.",
                "§7Briefly grants Resistance.",
                "",
                "§cCharges: §f" + charges,
                "§8Reward from the Fourth Drifter"
        );
    }

    private void giveItem(Player player, ItemStack item) {

        if (plugin.getRelicLifecycleManager() != null) {

            plugin.getRelicLifecycleManager()
                    .assignOwner(
                            item,
                            player,
                            "story_reward"
                    );
        }

        var leftovers = player.getInventory().addItem(item);

        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(
                    player.getLocation(),
                    leftover
            );
        }
    }

    public void resetStoryRewards() {
        plugin.getConfig().set(CONFIG_STAGE3_REWARDED, null);
        plugin.getConfig().set(CONFIG_STAGE4_REWARDED, null);
        plugin.saveConfig();

        levitationCooldowns.clear();
        antitoxinCooldowns.clear();
    }
}
