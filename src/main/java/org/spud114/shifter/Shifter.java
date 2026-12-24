package org.spud114.shifter;

import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;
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

import java.util.List;

public final class Shifter
        extends JavaPlugin {

    private ArcTasks arcTasks;
    private CutsceneAdapter cutscenes;
    private CinematicCameraPrototype prototype;
    private List<Listener> arcOneListeners = List.of();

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
        arcTasks = new ArcTasks(this);
        cutscenes = new EtherCinematicsAdapter(this);
        prototype = new CinematicCameraPrototype(this);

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

        if (storyArcManager.isArcOne()) {
            int purged = drifterManager.purgeStaleEntities();
            getLogger().info("Purged " + purged + " stale Drifter entities.");
        }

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

        arcOneListeners = List.of(storyLifeManager, storyIntroManager, matrixManager,
                new TeleportationMatrixListener(matrixManager), compassManager, finaleManager,
                shrineManager, new ShrineHitListener(this), stageFourManager, crawlerPuzzleManager,
                rallyManager, sniperSpoilerGuard);

        register(List.of(arcTasks, cutscenes, prototype, new UnshiftListener(shiftManager),
                new WalkerInputListener(shiftManager), relicLifecycleManager, walkerRideManager,
                relicWeaponManager, sniperWeaponManager, drifterManager, rewardManager, crawlerManager,
                lavaCrawlerBossManager, netherBossGatewayManager, netherTitanBossManager,
                new WalkerHitListener()));
        DuneDimensionManager.initialize(this);

        getServer().getScheduler().runTaskTimer(this, this::tick, 1L, 1L);
        startArc();
    }

    private void register(List<Listener> listeners) {
        for (Listener listener : listeners) {
            getServer().getPluginManager().registerEvents(listener, this);
        }
    }

    private void tick() {
        shiftManager.tick();
        if (storyArcManager.isArcOne()) {
            finaleManager.tick();
            shrineManager.tick();
            compassManager.tick();
        }
        walkerRideManager.tick();
        drifterManager.tick();
        crawlerManager.tick();
        if (storyArcManager.isArcOne()) crawlerPuzzleManager.tick();
        lavaCrawlerBossManager.tick();
        netherTitanBossManager.tick();
        if (storyArcManager.isArcOne()) {
            rallyManager.tick();
            sniperSpoilerGuard.tick();
            storyIntroManager.tick();
            matrixManager.tickCountdown();
        }
    }

    private void startArc() {
        if (storyArcManager.isArcOne()) {
            register(arcOneListeners);
            shrineManager.loadConfiguredShrines();
            arcTasks.later(drifterManager::loadStageThreeFromCompassTarget, 20L);
        }
        arcTasks.track(getServer().getScheduler().runTaskLater(
                this, crawlerManager::loadConfiguredVisuals, 25L));
    }

    // Called synchronously after the persisted arc crosses the Arc 1 boundary.
    public void onArcBoundary() {
        arcOneListeners.forEach(HandlerList::unregisterAll);
        arcTasks.stop();
        storyLifeManager.clearRuntime();
        if (!storyArcManager.isArcOne()) {
            storyIntroManager.shutdown();
            finaleManager.shutdown();
            compassManager.stopGlow();
            shrineManager.shutdown();
            stageFourManager.resetRuntime();
            drifterManager.removeTetheredStageThree();
            netherBossGatewayManager.stopTransitions();
        }
        drifterManager.removeAllDebugDrifters();
        shiftManager.endIncompatibleWalkers();
        crawlerManager.resetRuntime();
        lavaCrawlerBossManager.shutdown();
        netherTitanBossManager.shutdown();
        startArc();
    }

    public ArcTasks getArcTasks() {
        return arcTasks;
    }

    public CinematicCameraPrototype getCinematicCameraPrototype() { return prototype; }

    public CutsceneAdapter getCutsceneAdapter() {
        return cutscenes;
    }

    @Override
    public void onDisable() {
        if (prototype != null) prototype.cancel();
        if (cutscenes != null) cutscenes.cancel();
        if (arcTasks != null) arcTasks.stop();
        if (compassManager != null && storyArcManager.isArcOne()) compassManager.stopGlow();

        if (storyIntroManager != null && storyArcManager.isArcOne()) {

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

        if (shrineManager != null && storyArcManager.isArcOne()) {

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
