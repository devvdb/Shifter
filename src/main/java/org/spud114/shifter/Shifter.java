package org.spud114.shifter;

import org.bukkit.plugin.java.JavaPlugin;
import org.spud114.shifter.listener.ShiftDisconnectListener;
import org.spud114.shifter.listener.UnshiftListener;
import org.spud114.shifter.listener.WalkerInputListener;
import org.spud114.shifter.story.ShifterStoryManager;
import org.spud114.shifter.listener.TeleportationMatrixListener;
import org.spud114.shifter.story.TeleportationMatrixManager;
import org.spud114.shifter.walker.combat.WalkerHitListener;

public final class Shifter
        extends JavaPlugin {

    private ShiftManager shiftManager;
    private ShifterStoryManager storyManager;
    private TeleportationMatrixManager matrixManager;

    @Override
    public void onEnable() {

        getLogger().info(
                "Shifter has been enabled!"
        );

        /*
         * ========================================
         * MANAGER
         * ========================================
         */

        shiftManager =
                new ShiftManager(
                        this
                );

        storyManager =
                new ShifterStoryManager(
                        this
                );

        matrixManager =
                new TeleportationMatrixManager(
                        this,
                        storyManager
                );

        /*
         * ========================================
         * COMMAND
         * ========================================
         */

        if (getCommand(
                "shift"
        ) != null) {

            getCommand(
                    "shift"
            ).setExecutor(
                    new ShiftCommand(
                            this,
                            shiftManager,
                            storyManager
                    )
            );

            getCommand("shift")
                    .setTabCompleter(
                            new ShiftTabCompleter()
                    );
        } else {

            getLogger().severe(
                    "The /shift command is missing from plugin.yml!"
            );
        }


        getServer()
                .getPluginManager()
                .registerEvents(
                        new UnshiftListener(
                                shiftManager
                        ),
                        this
                );

        getServer().getPluginManager().registerEvents(
                new ShiftDisconnectListener(shiftManager),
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
                        new WalkerHitListener(),
                        this
                );


        getServer()
                .getScheduler()
                .runTaskTimer(
                        this,
                        shiftManager::tick,
                        1L,
                        1L
                );
    }

    @Override
    public void onDisable() {

        if (shiftManager != null) {

            shiftManager.shutdown();
        }

        getLogger().info(
                "Shifter has been disabled!"
        );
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
}