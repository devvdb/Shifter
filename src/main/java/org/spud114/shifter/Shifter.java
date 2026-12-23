package org.spud114.shifter;

import org.bukkit.plugin.java.JavaPlugin;
import org.spud114.shifter.listener.ShiftDisconnectListener;
import org.spud114.shifter.listener.TeleportationMatrixListener;
import org.spud114.shifter.listener.UnshiftListener;
import org.spud114.shifter.listener.WalkerInputListener;
import org.spud114.shifter.story.CrawlerManager;
import org.spud114.shifter.story.CrawlerPuzzleManager;
import org.spud114.shifter.story.LavaCrawlerBossManager;
import org.spud114.shifter.story.NetherBossGatewayManager;
import org.spud114.shifter.story.NetherTitanBossManager;
import org.spud114.shifter.story.SurvivorRallyManager;
import org.spud114.shifter.story.SniperSpoilerGuard;
import org.spud114.shifter.story.DrifterManager;
import org.spud114.shifter.story.DuneDimensionManager;
import org.spud114.shifter.story.FinaleManager;
import org.spud114.shifter.story.ShifterStoryManager;
import org.spud114.shifter.story.ShrineHitListener;
import org.spud114.shifter.story.ShrineManager;
import org.spud114.shifter.story.SniperWeaponManager;
import org.spud114.shifter.story.StageFourManager;
import org.spud114.shifter.story.StoryCompassManager;
import org.spud114.shifter.story.StoryLifeManager;
import org.spud114.shifter.story.StoryRewardManager;
import org.spud114.shifter.story.StoryIntroManager;
import org.spud114.shifter.story.TeleportationMatrixManager;
import org.spud114.shifter.walker.combat.WalkerHitListener;
import org.spud114.shifter.story.RelicWeaponManager;
import org.spud114.shifter.story.RelicLifecycleManager;
import org.spud114.shifter.story.StoryArcManager;
import org.spud114.shifter.walker.WalkerRideManager;

public final class Shifter
        extends JavaPlugin {

    private ShiftManager shiftManager;

    private StoryArcManager storyArcManager;

    private RelicLifecycleManager relicLifecycleManager;

    private WalkerRideManager walkerRideManager;

    private RelicWeaponManager relicWeaponManager;

    private ShifterStoryManager storyManager;

    private TeleportationMatrixManager matrixManager;

    private StoryCompassManager compassManager;

    private SniperWeaponManager sniperWeaponManager;

    private FinaleManager finaleManager;

    private ShrineManager shrineManager;

    private StoryLifeManager storyLifeManager;

    private StoryIntroManager storyIntroManager;

    private StoryRewardManager rewardManager;

    private CrawlerManager crawlerManager;

    private CrawlerPuzzleManager crawlerPuzzleManager;

    private LavaCrawlerBossManager lavaCrawlerBossManager;

    private NetherBossGatewayManager netherBossGatewayManager;

    private NetherTitanBossManager netherTitanBossManager;

    private SurvivorRallyManager rallyManager;

    private SniperSpoilerGuard sniperSpoilerGuard;

    private DrifterManager drifterManager;

    private StageFourManager stageFourManager;

    @Override
    public void onEnable() {

        getLogger().info(
                "Shifter has been enabled!"
        );

        /*
         * ========================================
         * CORE MANAGERS
         * ========================================
         */

        storyArcManager =
                new StoryArcManager(
                        this
                );

        storyManager =
                new ShifterStoryManager(
                        this
                );

        shiftManager =
                new ShiftManager(
                        this
                );

        matrixManager =
                new TeleportationMatrixManager(
                        this,
                        storyManager
                );

        storyLifeManager =
                new StoryLifeManager(
                        this
                );

        storyIntroManager =
                new StoryIntroManager(
                        this,
                        storyManager
                );

        shrineManager =
                new ShrineManager(
                        this
                );

        relicLifecycleManager =
                new RelicLifecycleManager(
                        this
                );

        walkerRideManager =
                new WalkerRideManager(
                        this
                );

        relicWeaponManager =
                new RelicWeaponManager(
                        this
                );

        /*
         * ========================================
         * DRIFTER
         * ========================================
         */

        drifterManager =
                new DrifterManager(
                        this
                );

        /*
         * This MUST run before we load/spawn the configured
         * Stage-3 Drifter.
         *
         * It removes frozen Drifter displays/hitboxes left
         * behind by older plugin builds.
         */
        int purgedDrifterEntities =
                drifterManager.purgeStaleEntities();

        getLogger().info(
                "Purged "
                        +
                        purgedDrifterEntities
                        +
                        " stale Drifter entities."
        );

        stageFourManager =
                new StageFourManager(
                        this
                );

        rewardManager =
                new StoryRewardManager(
                        this
                );

        crawlerManager =
                new CrawlerManager(
                        this
                );

        crawlerPuzzleManager =
                new CrawlerPuzzleManager(
                        this
                );

        lavaCrawlerBossManager =
                new LavaCrawlerBossManager(
                        this
                );

        netherBossGatewayManager =
                new NetherBossGatewayManager(
                        this
                );

        netherTitanBossManager =
                new NetherTitanBossManager(
                        this
                );

        rallyManager =
                new SurvivorRallyManager(
                        this,
                        storyManager
                );

        sniperSpoilerGuard =
                new SniperSpoilerGuard(
                        this
                );

        compassManager =
                new StoryCompassManager(
                        this,
                        storyManager,
                        shrineManager,
                        drifterManager,
                        crawlerManager
                );

        sniperWeaponManager =
                new SniperWeaponManager(
                        this,
                        storyManager
                );

        finaleManager =
                new FinaleManager(
                        this
                );

        /*
         * ========================================
         * CROSS-MANAGER REFERENCES
         * ========================================
         */

        shiftManager.setFinaleManager(
                finaleManager
        );

        matrixManager.setCompassManager(
                compassManager
        );

        /*
         * ========================================
         * COMMAND
         * ========================================
         */

        if (getCommand(
                "shift"
        )
                !=
                null) {

            getCommand(
                    "shift"
            )
                    .setExecutor(
                            new ShiftCommand(
                                    this,
                                    shiftManager,
                                    storyManager
                            )
                    );

            getCommand(
                    "shift"
            )
                    .setTabCompleter(
                            new ShiftTabCompleter(this)
                    );

        } else {

            getLogger()
                    .severe(
                            "The /shift command is missing from plugin.yml!"
                    );
        }

        /*
         * ========================================
         * LISTENERS
         * ========================================
         */

        getServer()
                .getPluginManager()
                .registerEvents(
                        storyLifeManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        storyIntroManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new UnshiftListener(
                                shiftManager
                        ),
                        this
                );

        /*
         * TeleportationMatrixManager itself contains the
         * Matrix-destination setter PlayerInteractEvent.
         */
        getServer()
                .getPluginManager()
                .registerEvents(
                        matrixManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new ShiftDisconnectListener(
                                shiftManager
                        ),
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new WalkerInputListener(
                                shiftManager
                        ),
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new TeleportationMatrixListener(
                                matrixManager
                        ),
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        compassManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        finaleManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        shrineManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        relicLifecycleManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        walkerRideManager,
                        this
                );

        DuneDimensionManager.initialize(
                this
        );

        getServer()
                .getPluginManager()
                .registerEvents(
                        relicWeaponManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new ShrineHitListener(
                                this
                        ),
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        sniperWeaponManager,
                        this
                );

        /*
         * Required for:
         *
         * - bow/crossbow tagging
         * - Drifter segment hits
         * - Technician Magnet
         */
        getServer()
                .getPluginManager()
                .registerEvents(
                        drifterManager,
                        this
                );

        /*
         * Required for /shift item setshrine stick usage
         * and the Stage-4 lift sequence.
         */
        getServer()
                .getPluginManager()
                .registerEvents(
                        stageFourManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        rewardManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        crawlerManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        crawlerPuzzleManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        lavaCrawlerBossManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        netherBossGatewayManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        netherTitanBossManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        rallyManager,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        sniperSpoilerGuard,
                        this
                );

        getServer()
                .getPluginManager()
                .registerEvents(
                        new WalkerHitListener(),
                        this
                );

        /*
         * ========================================
         * MAIN TICK
         * ========================================
         */

        getServer()
                .getScheduler()
                .runTaskTimer(
                        this,
                        () -> {

                            shiftManager.tick();

                            finaleManager.tick();

                            shrineManager.tick();

                            compassManager.tick();

                            walkerRideManager.tick();

                            drifterManager.tick();

                            crawlerManager.tick();

                            crawlerPuzzleManager.tick();

                            lavaCrawlerBossManager.tick();

                            netherTitanBossManager.tick();

                            rallyManager.tick();

                            sniperSpoilerGuard.tick();

                            storyIntroManager.tick();

                            /*
                             * Keep the Matrix Bearer's real-time countdown
                             * actionbar updated.
                             */
                            matrixManager.tickCountdown();
                        },
                        1L,
                        1L
                );

        /*
         * ========================================
         * PERSISTED STORY OBJECTS
         * ========================================
         *
         * Shrines are persisted story locations and are
         * reconstructed first.
         */

        shrineManager.loadConfiguredShrines();

        /*
         * Drifter is a runtime entity, not a persisted
         * BlockDisplay object.
         *
         * After stale-entity purge and shrine restoration,
         * reconstruct one fresh idle Stage-3 Drifter from
         * the saved Compass-3 location.
         */
        getServer()
                .getScheduler()
                .runTaskLater(
                        this,
                        drifterManager::loadStageThreeFromCompassTarget,
                        20L
                );

        getServer()
                .getScheduler()
                .runTaskLater(
                        this,
                        crawlerManager::loadConfiguredVisuals,
                        25L
                );
    }

    @Override
    public void onDisable() {

        if (storyIntroManager != null) {

            storyIntroManager.shutdown();
        }

        /*
         * Runtime objects are explicitly removed even though
         * Drifter entities are also marked persistent=false.
         */

        if (netherTitanBossManager != null) {

            netherTitanBossManager.shutdown();
        }

        if (lavaCrawlerBossManager != null) {

            lavaCrawlerBossManager.shutdown();
        }

        if (crawlerManager != null) {

            crawlerManager.shutdown();
        }

        if (drifterManager != null) {

            drifterManager.shutdown();
        }

        if (relicWeaponManager != null) {

            relicWeaponManager.shutdown();
        }

        if (finaleManager != null) {

            finaleManager.shutdown();
        }

        if (shiftManager != null) {

            shiftManager.shutdown();
        }

        if (shrineManager != null) {

            shrineManager.shutdown();
        }

        getLogger().info(
                "Shifter has been disabled!"
        );
    }

    /*
     * ========================================
     * GETTERS
     * ========================================
     */

    public StoryArcManager getStoryArcManager() {

        return storyArcManager;
    }

    public RelicLifecycleManager getRelicLifecycleManager() {

        return relicLifecycleManager;
    }

    public WalkerRideManager getWalkerRideManager() {

        return walkerRideManager;
    }

    public ShrineManager getShrineManager() {

        return shrineManager;
    }

    public RelicWeaponManager getRelicWeaponManager() {

        return relicWeaponManager;
    }

    public ShifterStoryManager getStoryManager() {

        return storyManager;
    }

    public ShiftManager getShiftManager() {

        return shiftManager;
    }

    public TeleportationMatrixManager getMatrixManager() {

        return matrixManager;
    }

    public StoryIntroManager getStoryIntroManager() {

        return storyIntroManager;
    }

    public StoryLifeManager getStoryLifeManager() {

        return storyLifeManager;
    }

    public StoryCompassManager getCompassManager() {

        return compassManager;
    }

    public FinaleManager getFinaleManager() {

        return finaleManager;
    }

    public SniperWeaponManager getSniperWeaponManager() {

        return sniperWeaponManager;
    }

    public DrifterManager getDrifterManager() {

        return drifterManager;
    }

    public StoryRewardManager getRewardManager() {

        return rewardManager;
    }

    public CrawlerPuzzleManager getCrawlerPuzzleManager() {

        return crawlerPuzzleManager;
    }

    public LavaCrawlerBossManager getLavaCrawlerBossManager() {

        return lavaCrawlerBossManager;
    }

    public NetherBossGatewayManager getNetherBossGatewayManager() {

        return netherBossGatewayManager;
    }

    public NetherTitanBossManager getNetherTitanBossManager() {

        return netherTitanBossManager;
    }

    public SurvivorRallyManager getRallyManager() {

        return rallyManager;
    }

    public CrawlerManager getCrawlerManager() {

        return crawlerManager;
    }

    public StageFourManager getStageFourManager() {

        return stageFourManager;
    }
}
