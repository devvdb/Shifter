package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.spud114.shifter.story.FinaleManager;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.combat.WalkerPhase;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class ShiftManager {

    /*
     * 20-minute Shift.
     */
    private static final long SHIFT_DURATION_TICKS =
            20L * 60L * 20L;

    /*
     * 5-minute exhaustion.
     */
    private static final long EXHAUSTION_DURATION_TICKS =
            20L * 60L * 5L;

    /*
     * Slow Falling after leaving Shift.
     */
    private static final int SLOW_FALL_DURATION_TICKS =
            20 * 30;

    /*
     * 20 additional minutes after exhaustion.
     */
    private static final long COOLDOWN_AFTER_EXHAUSTION_MILLIS =
            20L * 60L * 1000L;

    private final Shifter plugin;

    private FinaleManager finaleManager;

    private final Map<UUID, Walker> walkers =
            new HashMap<>();

    private final Map<UUID, Long> remainingShiftTicks =
            new HashMap<>();

    private final Map<UUID, BossBar> energyBars =
            new HashMap<>();

    private final Map<UUID, BossBar> exhaustionBars =
            new HashMap<>();

    private final Map<UUID, Long> remainingExhaustionTicks =
            new HashMap<>();

    private final Map<UUID, Long> cooldownEnds =
            new HashMap<>();

    public ShiftManager(
            Shifter plugin
    ) {

        this.plugin =
                plugin;
    }

    public void setFinaleManager(
            FinaleManager finaleManager
    ) {

        this.finaleManager =
                finaleManager;
    }

    /*
     * ========================================
     * START SHIFT
     * ========================================
     */

    public void shift(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        if (isShifted(player)) {

            player.sendMessage(
                    "§cYou are already shifted."
            );

            return;
        }

        if (!canShift(
                player
        )) {

            return;
        }

        playShiftLightning(player);

        removeExhaustionBar(
                uuid
        );

        remainingExhaustionTicks.remove(
                uuid
        );

        /*
         * Create the walker.
         */
        Walker walker =
                new Walker(
                        player,
                        () -> beginFinale(
                                player
                        )
                );

        walkers.put(
                uuid,
                walker
        );

        /*
         * ========================================
         * FIRST STORY-MASTER SHIFT
         * ========================================
         */

        if (plugin.getStoryArcManager().isArcOne() && plugin.getStoryManager() != null
                &&
                plugin.getStoryManager()
                        .isStoryMaster(
                                player
                        )
                &&
                plugin.getMatrixManager() != null) {

            plugin.getMatrixManager()
                    .onStoryMasterFirstShift();
        }

        remainingShiftTicks.put(
                uuid,
                SHIFT_DURATION_TICKS
        );

        /*
         * ========================================
         * RESTORED INVISIBILITY
         * ========================================
         *
         * This was accidentally lost from the newer
         * ShiftManager.
         */
        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.INVISIBILITY,
                        (int) SHIFT_DURATION_TICKS,
                        0,
                        false,
                        false,
                        false
                )
        );

        createEnergyBar(
                player
        );

        player.setFallDistance(
                0
        );

        player.sendMessage(
                "§5§lSHIFTED."
        );
    }

    /*
     * ========================================
     * MASTER TICK
     * ========================================
     */

    public void tick() {

        Walker[] activeWalkers =
                walkers.values()
                        .toArray(
                                new Walker[0]
                        );

        for (Walker walker :
                activeWalkers) {

            Player player =
                    walker.getPlayer();

            UUID uuid =
                    player.getUniqueId();

            if (!player.isOnline()) {

                handleQuit(
                        player
                );

                continue;
            }

            walker.tick();

            /*
             * The defeat cinematic can finish inside
             * walker.tick(), which removes the Walker from
             * normal Shift state and starts the finale.
             */
            if (!walkers.containsKey(
                    uuid
            )) {

                continue;
            }

            WalkerPhase combatPhase =
                    walker.getCombat()
                            .getPhase();

            /*
             * Phase 2 has NO Shift-energy timeout.
             */
            if (combatPhase == WalkerPhase.PHASE_TWO_CORE
                    ||
                    combatPhase == WalkerPhase.DEFEAT_CINEMATIC) {

                remainingShiftTicks.remove(
                        uuid
                );

                removeEnergyBar(
                        uuid
                );

                continue;
            }

            long remaining =
                    remainingShiftTicks.getOrDefault(
                            uuid,
                            SHIFT_DURATION_TICKS
                    );

            remaining--;

            if (remaining <= 0) {

                remainingShiftTicks.put(
                        uuid,
                        0L
                );

                updateEnergyBar(
                        player,
                        0
                );

                player.sendMessage(
                        "§e§lSHIFTER EXHAUSTED."
                );

                unshift(
                        player
                );

                continue;
            }

            remainingShiftTicks.put(
                    uuid,
                    remaining
            );

            updateEnergyBar(
                    player,
                    remaining
            );
        }

        tickExhaustionBars();
    }

    /*
     * ========================================
     * SHIFT ENERGY BAR
     * ========================================
     */

    private void createEnergyBar(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        removeEnergyBar(
                uuid
        );

        BossBar bar =
                Bukkit.createBossBar(
                        "SHIFTER ENERGY — 20:00",
                        BarColor.YELLOW,
                        BarStyle.SOLID
                );

        bar.addPlayer(
                player
        );

        bar.setProgress(
                1.0
        );

        bar.setVisible(
                true
        );

        energyBars.put(
                uuid,
                bar
        );
    }

    private void updateEnergyBar(
            Player player,
            long remainingTicks
    ) {

        BossBar bar =
                energyBars.get(
                        player.getUniqueId()
                );

        if (bar == null) {
            return;
        }

        long totalSeconds =
                Math.max(
                        0,
                        (remainingTicks + 19)
                                / 20
                );

        long minutes =
                totalSeconds / 60;

        long seconds =
                totalSeconds % 60;

        bar.setTitle(
                String.format(
                        "SHIFTER ENERGY — %02d:%02d",
                        minutes,
                        seconds
                )
        );

        bar.setProgress(
                clampProgress(
                        remainingTicks
                                /
                                (double)
                                        SHIFT_DURATION_TICKS
                )
        );
    }

    private void removeEnergyBar(
            UUID uuid
    ) {

        BossBar bar =
                energyBars.remove(
                        uuid
                );

        if (bar == null) {
            return;
        }

        bar.removeAll();

        bar.setVisible(
                false
        );
    }

    /*
     * ========================================
     * EXHAUSTION BAR
     * ========================================
     */

    private void startExhaustionBar(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        removeExhaustionBar(
                uuid
        );

        remainingExhaustionTicks.put(
                uuid,
                EXHAUSTION_DURATION_TICKS
        );

        BossBar bar =
                Bukkit.createBossBar(
                        "EXHAUSTION — 05:00",
                        BarColor.YELLOW,
                        BarStyle.SOLID
                );

        bar.addPlayer(
                player
        );

        bar.setProgress(
                1.0
        );

        bar.setVisible(
                true
        );

        exhaustionBars.put(
                uuid,
                bar
        );
    }

    private void tickExhaustionBars() {

        UUID[] ids =
                remainingExhaustionTicks
                        .keySet()
                        .toArray(
                                new UUID[0]
                        );

        for (UUID uuid :
                ids) {

            long remaining =
                    remainingExhaustionTicks
                            .getOrDefault(
                                    uuid,
                                    0L
                            );

            remaining--;

            if (remaining <= 0) {

                remainingExhaustionTicks.remove(
                        uuid
                );

                removeExhaustionBar(
                        uuid
                );

                Player player =
                        Bukkit.getPlayer(
                                uuid
                        );

                if (player != null
                        &&
                        player.isOnline()) {

                    player.sendMessage(
                            "§aYou are no longer exhausted."
                    );
                }

                continue;
            }

            remainingExhaustionTicks.put(
                    uuid,
                    remaining
            );

            Player player =
                    Bukkit.getPlayer(
                            uuid
                    );

            if (player == null
                    ||
                    !player.isOnline()) {

                continue;
            }

            updateExhaustionBar(
                    player,
                    remaining
            );
        }
    }

    private void updateExhaustionBar(
            Player player,
            long remainingTicks
    ) {

        BossBar bar =
                exhaustionBars.get(
                        player.getUniqueId()
                );

        if (bar == null) {

            bar =
                    Bukkit.createBossBar(
                            "EXHAUSTION",
                            BarColor.YELLOW,
                            BarStyle.SOLID
                    );

            bar.addPlayer(
                    player
            );

            bar.setVisible(
                    true
            );

            exhaustionBars.put(
                    player.getUniqueId(),
                    bar
            );
        }

        if (!bar.getPlayers()
                .contains(
                        player
                )) {

            bar.addPlayer(
                    player
            );
        }

        long totalSeconds =
                Math.max(
                        0,
                        (remainingTicks + 19)
                                / 20
                );

        long minutes =
                totalSeconds / 60;

        long seconds =
                totalSeconds % 60;

        bar.setTitle(
                String.format(
                        "EXHAUSTION — %02d:%02d",
                        minutes,
                        seconds
                )
        );

        bar.setProgress(
                clampProgress(
                        remainingTicks
                                /
                                (double)
                                        EXHAUSTION_DURATION_TICKS
                )
        );
    }

    private void removeExhaustionBar(
            UUID uuid
    ) {

        BossBar bar =
                exhaustionBars.remove(
                        uuid
                );

        if (bar == null) {
            return;
        }

        bar.removeAll();

        bar.setVisible(
                false
        );
    }

    /*
     * ========================================
     * UNSHIFT
     * ========================================
     */

    public void unshift(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        Walker walker =
                walkers.remove(
                        uuid
                );

        if (walker == null) {
            return;
        }

        if (walker.getCombat()
                .getPhase()
                ==
                WalkerPhase.DEFEAT_CINEMATIC) {

            player.sendMessage(
                    "§cThe Shifter is already collapsing."
            );

            walkers.put(
                    uuid,
                    walker
            );

            return;
        }

        remainingShiftTicks.remove(
                uuid
        );

        removeEnergyBar(
                uuid
        );

        walker.remove();

        /*
         * End invisibility immediately when F is pressed
         * or energy reaches zero.
         */
        player.removePotionEffect(
                PotionEffectType.INVISIBILITY
        );

        player.setGravity(
                true
        );

        if (player.getGameMode()
                != GameMode.CREATIVE
                &&
                player.getGameMode()
                        != GameMode.SPECTATOR) {

            player.setFlying(
                    false
            );
        }

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        SLOW_FALL_DURATION_TICKS,
                        0,
                        false,
                        false,
                        true
                )
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOWNESS,
                        (int) EXHAUSTION_DURATION_TICKS,
                        1,
                        false,
                        false,
                        true
                )
        );

        startExhaustionBar(
                player
        );

        Vector velocity =
                player.getVelocity();

        velocity.setY(
                -0.20
        );

        player.setVelocity(
                velocity
        );

        player.setFallDistance(
                0
        );

        long fullRecoveryMillis =
                (
                        EXHAUSTION_DURATION_TICKS / 20L
                )
                        * 1000L
                        +
                        COOLDOWN_AFTER_EXHAUSTION_MILLIS;

        cooldownEnds.put(
                uuid,
                System.currentTimeMillis()
                        +
                        fullRecoveryMillis
        );

        player.sendMessage(
                "§7The Shift ends."
        );

        player.sendMessage(
                "§eYou are exhausted for 5 minutes."
        );
    }

    /*
     * ========================================
     * SHIFTER DEFEAT -> HEROBRINE FINALE
     * ========================================
     */

    private void beginFinale(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        Walker walker =
                walkers.remove(
                        uuid
                );

        if (walker == null) {
            return;
        }

        if (!plugin.getStoryArcManager().isArcOne()) {
            removeWithoutFinale(walker);
            return;
        }

        float originalWalkSpeed =
                walker.getOriginalWalkSpeed();

        remainingShiftTicks.remove(
                uuid
        );

        removeEnergyBar(
                uuid
        );

        /*
         * Clean the Walker without restoring normal player
         * movement. FinaleManager owns that transition.
         */
        walker.finishForFinale();

        player.removePotionEffect(
                PotionEffectType.INVISIBILITY
        );

        player.setWalkSpeed(
                0.0f
        );

        player.setGravity(
                true
        );

        player.addPotionEffect(
                new PotionEffect(
                        PotionEffectType.SLOW_FALLING,
                        20 * 60 * 10,
                        0,
                        false,
                        false,
                        true
                )
        );

        Vector velocity =
                player.getVelocity();

        velocity.setX(
                0.0
        );

        velocity.setY(
                -0.08
        );

        velocity.setZ(
                0.0
        );

        player.setVelocity(
                velocity
        );

        player.setFallDistance(
                0
        );

        if (finaleManager != null) {

            finaleManager.startFinale(
                    player,
                    originalWalkSpeed
            );

        } else {

            /*
             * Failsafe: never leave the player permanently
             * locked if FinaleManager was not installed.
             */
            player.removePotionEffect(
                    PotionEffectType.SLOW_FALLING
            );

            player.setWalkSpeed(
                    originalWalkSpeed
            );
        }
    }

    boolean canShift(
            Player player
    ) {

        UUID uuid =
                player.getUniqueId();

        if (finaleManager != null
                &&
                finaleManager.isLocked(
                        player
                )) {

            player.sendMessage(
                    "§cYou cannot Shift during the finale."
            );

            return false;
        }

        long exhaustionTicks =
                remainingExhaustionTicks
                        .getOrDefault(
                                uuid,
                                0L
                        );

        if (exhaustionTicks > 0) {

            long seconds =
                    (exhaustionTicks + 19)
                            / 20;

            player.sendMessage(
                    "§eYou are exhausted for another "
                            +
                            formatTime(
                                    seconds
                            )
                            +
                            "."
            );

            return false;
        }

        long now =
                System.currentTimeMillis();

        long cooldownUntil =
                cooldownEnds.getOrDefault(
                        uuid,
                        0L
                );

        if (now <
                cooldownUntil) {

            long seconds =
                    (
                            cooldownUntil
                                    -
                                    now
                                    +
                                    999
                    )
                            / 1000;

            player.sendMessage(
                    "§cShifter cooldown: "
                            +
                            formatTime(
                                    seconds
                            )
            );

            return false;
        }

        cooldownEnds.remove(
                uuid
        );

        return true;
    }

    public boolean isShifted(
            Player player
    ) {

        return walkers.containsKey(
                player.getUniqueId()
        );
    }

    public Walker getWalker(
            Player player
    ) {

        return walkers.get(
                player.getUniqueId()
        );
    }

    public void handleQuit(
            Player player
    ) {

        if (finaleManager != null) {

            finaleManager.handleQuit(
                    player
            );
        }

        UUID uuid =
                player.getUniqueId();

        Walker walker =
                walkers.remove(
                        uuid
                );

        if (walker != null) {

            remainingShiftTicks.remove(
                    uuid
            );

            removeEnergyBar(
                    uuid
            );

            walker.remove();

            remainingExhaustionTicks.put(
                    uuid,
                    EXHAUSTION_DURATION_TICKS
            );

            long fullRecoveryMillis =
                    (
                            EXHAUSTION_DURATION_TICKS
                                    /
                                    20L
                    )
                            * 1000L
                            +
                            COOLDOWN_AFTER_EXHAUSTION_MILLIS;

            cooldownEnds.put(
                    uuid,
                    System.currentTimeMillis()
                            +
                            fullRecoveryMillis
            );
        }

        removeEnergyBar(
                uuid
        );

        removeExhaustionBar(
                uuid
        );
    }

    // A Walker's scale and combat mode are immutable for its lifetime.
    public void endIncompatibleWalkers() {
        for (Walker walker : walkers.values().toArray(new Walker[0])) {
            if (walker.isUtilityMode() == plugin.getStoryArcManager().isPostArcOne()) continue;
            walkers.remove(walker.getPlayer().getUniqueId());
            removeWithoutFinale(walker);
        }
    }

    private void removeWithoutFinale(Walker walker) {
        Player player = walker.getPlayer();
        UUID id = player.getUniqueId();
        remainingShiftTicks.remove(id);
        removeEnergyBar(id);
        Location ground = walker.getSafeGroundLocation();
        walker.remove();
        player.removePotionEffect(PotionEffectType.INVISIBILITY);
        if (player.isOnline() && ground != null) {
            player.teleport(ground);
            player.setFallDistance(0);
        }
    }

    public void shutdown() {

        Walker[] active =
                walkers.values()
                        .toArray(
                                new Walker[0]
                        );

        for (Walker walker :
                active) {

            try {

                walker.remove();

            } catch (Exception exception) {

                plugin.getLogger()
                        .warning(
                                "Could not cleanly remove a Shifter walker: "
                                        +
                                        exception.getMessage()
                        );
            }
        }

        walkers.clear();

        remainingShiftTicks.clear();

        for (BossBar bar :
                energyBars.values()) {

            bar.removeAll();
        }

        energyBars.clear();

        for (BossBar bar :
                exhaustionBars.values()) {

            bar.removeAll();
        }

        exhaustionBars.clear();

        remainingExhaustionTicks.clear();
    }

    private double clampProgress(
            double value
    ) {

        return Math.max(
                0.0,
                Math.min(
                        1.0,
                        value
                )
        );
    }

    private String formatTime(
            long seconds
    ) {

        return String.format(
                "%02d:%02d",
                seconds / 60,
                seconds % 60
        );
    }

    private void playShiftLightning(
            Player player
    ) {

        World world =
                player.getWorld();

        Location center =
                player.getLocation();

        /*
         * Inner lightning ring.
         */
        for (int i = 0;
             i < 20;
             i++) {

            double angle =
                    Math.toRadians(
                            i * 18.0
                    );

            double radius =
                    2.5;

            double x =
                    Math.cos(
                            angle
                    )
                            *
                            radius;

            double z =
                    Math.sin(
                            angle
                    )
                            *
                            radius;

            world.strikeLightningEffect(
                    center.clone()
                            .add(
                                    x,
                                    0,
                                    z
                            )
            );
        }

        /*
         * Outer lightning ring.
         */
        for (int i = 0;
             i < 10;
             i++) {

            double angle =
                    Math.toRadians(
                            i * 36.0
                    );

            double x =
                    Math.cos(
                            angle
                    )
                            *
                            20.0;

            double z =
                    Math.sin(
                            angle
                    )
                            *
                            20.0;

            world.strikeLightningEffect(
                    center.clone()
                            .add(
                                    x,
                                    0,
                                    z
                            )
            );
        }
    }
}
