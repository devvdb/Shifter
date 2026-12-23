package org.spud114.shifter;

import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Server;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.event.HandlerList;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.plugin.PluginManager;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.spud114.shifter.story.*;
import org.spud114.shifter.walker.Walker;
import org.spud114.shifter.walker.combat.WalkerCombat;

import java.util.UUID;
import java.util.logging.Logger;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ArcLifecycleTest {
    private final YamlConfiguration config = new YamlConfiguration();
    private final Server server = mock(Server.class);
    private final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    private final PluginManager events = mock(PluginManager.class);
    private final Player player = mock(Player.class);
    private final UUID id = UUID.randomUUID();
    private final String lifeKey = "story.lives." + id;
    private MockedStatic<Bukkit> bukkit;
    private MockedStatic<DuneDimensionManager> dunes;

    @Before public void setup() {
        bukkit = mockStatic(Bukkit.class);
        dunes = mockStatic(DuneDimensionManager.class);
        when(server.getScheduler()).thenReturn(scheduler);
        when(server.getPluginManager()).thenReturn(events);
        when(scheduler.runTaskLater(any(), any(Runnable.class), anyLong()))
                .thenAnswer(call -> mock(BukkitTask.class));
        when(player.getUniqueId()).thenReturn(id);
        config.set(lifeKey, 1);
        config.set("story.roles." + id, "TECHNICIAN");
        config.set("story.matrix.first-use-at", 12345L);
        config.set("story.compass.unlocked-stage", 4);
        config.set("story.compass.pending-stage", 4);
        config.set("story.permanent-heart-loss." + id, 2);
        config.set("story.bonus-hearts." + id, 3);
        config.set("story.crawler-puzzle.active", true);
        config.set("story.shrines.2.broken", true);
    }

    @After public void close() {
        dunes.close();
        bukkit.close();
    }

    // Run the real enable and transition paths with an in-memory server and no worlds.
    private Shifter start() {
        Shifter plugin = mock(Shifter.class, CALLS_REAL_METHODS);
        doReturn("Shifter").when(plugin).getName();
        doReturn(server).when(plugin).getServer();
        doReturn(mock(Logger.class)).when(plugin).getLogger();
        doReturn(mock(PluginCommand.class)).when(plugin).getCommand("shift");
        doReturn(config).when(plugin).getConfig();
        doReturn(null).when(plugin).getResource("shrine.snbt");
        doNothing().when(plugin).saveConfig();
        plugin.onEnable();
        return plugin;
    }

    private void death(StoryLifeManager lives) {
        PlayerDeathEvent event = mock(PlayerDeathEvent.class);
        when(event.getEntity()).thenReturn(player);
        lives.markShifterDamage(player);
        lives.onPlayerDeath(event);
    }

    @Test public void arcOneRegistersProgressionAndChargesLives() {
        config.set("story.arc.current", 1);
        Shifter plugin = start();
        verify(events).registerEvents(plugin.getStoryLifeManager(), plugin);
        verify(events).registerEvents(plugin.getStoryIntroManager(), plugin);
        verify(events).registerEvents(plugin.getShrineManager(), plugin);
        verify(scheduler).runTaskLater(eq(plugin), any(Runnable.class), eq(20L));
        config.set(lifeKey, 3);
        death(plugin.getStoryLifeManager());
        assertEquals(2, config.getInt(lifeKey));
        plugin.getMatrixManager().onStoryMasterFirstShift();
        assertTrue(config.getBoolean("story.matrix.unlocked-by-first-shift"));
    }

    @Test public void postArcStartupAndRestartLeaveSavedStateUntouched() {
        for (int arc : new int[]{2, 2, 3}) {
            config.set("story.arc.current", arc);
            String before = config.saveToString();
            Shifter plugin = start();
            verify(events, never()).registerEvents(plugin.getStoryLifeManager(), plugin);
            verify(events, never()).registerEvents(plugin.getStoryIntroManager(), plugin);
            verify(events, never()).registerEvents(plugin.getShrineManager(), plugin);
            verify(events, never()).registerEvents(plugin.getMatrixManager(), plugin);
            verify(events).registerEvents(plugin.getRelicWeaponManager(), plugin);
            verify(events).registerEvents(plugin.getWalkerRideManager(), plugin);
            verify(scheduler, never()).runTaskLater(eq(plugin), any(Runnable.class), eq(20L));
            ArgumentCaptor<Runnable> tick = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTaskTimer(eq(plugin), tick.capture(), eq(1L), eq(1L));
            for (int i = 0; i < 210; i++) tick.getValue().run();
            plugin.getMatrixManager().onStoryMasterFirstShift();
            assertFalse(plugin.getCompassManager().issueStoryCompass(5));
            plugin.getNetherBossGatewayManager().completeSecondBoss();
            plugin.getDrifterManager().beginStageThreeFight();
            plugin.getLavaCrawlerBossManager().applyBonusHearts(player);
            plugin.getStoryLifeManager().markHerobrineDamage(player);
            death(plugin.getStoryLifeManager());
            verify(scheduler, never()).runTaskLater(eq(plugin), any(Runnable.class), eq(1L));
            verify(player, never()).getAttribute(any());
            verify(player, never()).getInventory();
            verify(plugin, never()).saveConfig();
            assertEquals(before, config.saveToString());
            plugin.onDisable();
        }
        bukkit.verify(() -> Bukkit.getBanList(BanList.Type.NAME), never());
    }

    @Test public void queuedEliminationCannotCrossAnArcBoundary() {
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", 1);
            config.set(lifeKey, 1);
            Shifter plugin = start();
            death(plugin.getStoryLifeManager());
            assertEquals(0, config.getInt(lifeKey));
            ArgumentCaptor<Runnable> ban = ArgumentCaptor.forClass(Runnable.class);
            verify(scheduler).runTaskLater(eq(plugin), ban.capture(), eq(1L));
            assertTrue(plugin.getStoryArcManager().setCurrentArc(arc));
            ban.getValue().run();
            assertTrue(plugin.getStoryArcManager().setCurrentArc(1));
            ban.getValue().run();
            verify(events, times(2)).registerEvents(plugin.getStoryLifeManager(), plugin);
        }
        bukkit.verify(() -> Bukkit.getBanList(BanList.Type.NAME), never());
        verify(player, never()).kickPlayer(anyString());
    }

    @Test public void shifterDisableCancelsPendingCinematicMonitor() {
        config.set("story.arc.current", 2);
        config.set("ethercinematics.enabled", true);
        config.set("ethercinematics.test-scene", "test");
        config.set("ethercinematics.expected-ticks", 100);
        Shifter plugin = start();
        var provider = mock(Plugin.class);
        var command = mock(PluginCommand.class);
        when(events.getPlugin("EtherCinematics")).thenReturn(provider);
        when(provider.getDescription()).thenReturn(new PluginDescriptionFile("EtherCinematics", "1.1.0", "test.Main"));
        var packets = mock(Plugin.class);
        when(events.getPlugin("packetevents")).thenReturn(packets);
        when(packets.isEnabled()).thenReturn(true);
        when(provider.isEnabled()).thenReturn(true);
        when(server.getPluginCommand("ecine")).thenReturn(command);
        when(command.getName()).thenReturn("ecine");
        when(command.getPlugin()).thenReturn(provider);
        when(command.testPermissionSilent(player)).thenReturn(true);
        var monitor = mock(BukkitTask.class);
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), eq(1L), eq(1L))).thenReturn(monitor);
        when(player.getWalkSpeed()).thenReturn(0.2f);
        when(player.isOnline()).thenReturn(true);
        when(player.isOp()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getLocation()).thenReturn(new Location(null, 0, 64, 0));
        when(server.dispatchCommand(player, "ecine play test @p")).thenReturn(true);
        plugin.getCutsceneAdapter().play(player);
        plugin.onDisable();
        verify(server, never()).dispatchCommand(player, "ecine stop");
        verify(monitor).cancel();
    }

    @Test public void unshiftListenerStaysRegisteredOnceAcrossLiveArcChanges() {
        config.set("story.arc.current", 1);
        Shifter plugin = start();
        var listener = ArgumentCaptor.forClass(org.spud114.shifter.listener.UnshiftListener.class);
        try (var handlers = mockStatic(HandlerList.class)) {
            for (int arc : new int[]{2, 3, 1}) {
                assertTrue(plugin.getStoryArcManager().setCurrentArc(arc));
            }
            verify(events).registerEvents(listener.capture(), eq(plugin));
            handlers.verify(() -> HandlerList.unregisterAll(listener.getValue()), never());
        }
        plugin.onDisable();
    }

    @Test public void transitionCancelsTimersAndRestoresProtectionWithoutResettingHistory() {
        config.set("story.arc.current", 1);
        Shifter plugin = start();
        String before = config.saveToString();
        BukkitTask task = mock(BukkitTask.class);
        plugin.getArcTasks().track(task);
        Location origin = mock(Location.class);
        when(player.getLocation()).thenReturn(origin);
        when(player.isOnline()).thenReturn(true);
        plugin.getArcTasks().protect(player);
        plugin.getStoryLifeManager().markShifterDamage(player);
        try (var handlers = mockStatic(HandlerList.class)) {
            plugin.getStoryArcManager().setCurrentArc(2);
            handlers.verify(() -> HandlerList.unregisterAll(plugin.getStoryLifeManager()));
            handlers.verify(() -> HandlerList.unregisterAll(plugin.getStoryIntroManager()));
            handlers.verify(() -> HandlerList.unregisterAll(plugin.getShrineManager()));
            handlers.verify(() -> HandlerList.unregisterAll(plugin.getCompassManager()));
        }
        verify(task).cancel();
        verify(player).teleport(origin);
        verify(player).setInvulnerable(false);
        plugin.getStoryArcManager().setCurrentArc(1);
        PlayerDeathEvent event = mock(PlayerDeathEvent.class);
        when(event.getEntity()).thenReturn(player);
        plugin.getStoryLifeManager().onPlayerDeath(event);
        assertEquals(before, config.saveToString());
    }

    @Test public void pendingWorkAndResetAliasesCannotOverwriteLaterArcData() {
        config.set("story.arc.current", 1);
        Shifter plugin = start();
        Runnable pending = mock(Runnable.class);
        plugin.getArcTasks().later(pending, 5L);
        ArgumentCaptor<Runnable> capture = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).runTaskLater(eq(plugin), capture.capture(), eq(5L));
        when(player.isOp()).thenReturn(true);
        ShiftCommand commands = new ShiftCommand(plugin, plugin.getShiftManager(), plugin.getStoryManager());
        for (int arc : new int[]{2, 3}) {
            commands.onCommand(player, null, "shift", new String[]{"story", "arc", Integer.toString(arc)});
            assertEquals(arc, plugin.getStoryArcManager().getCurrentArc());
            String before = config.saveToString();
            capture.getValue().run();
            for (String root : new String[]{"debug", "story"}) {
                for (String reset : new String[]{"resetroles", "resetmatrix", "resetstory"}) {
                    commands.onCommand(player, null, "shift", new String[]{root, reset});
                }
            }
            assertEquals(before, config.saveToString());
        }
        plugin.getStoryArcManager().setCurrentArc(1);
        capture.getValue().run();
        verifyNoInteractions(pending);
    }

    @Test public void utilityWalkerAllowsDiagnosticsButNotDestructiveOverrides() {
        Walker walker = mock(Walker.class);
        WalkerCombat combat = mock(WalkerCombat.class);
        ShiftManager shifts = mock(ShiftManager.class);
        when(shifts.isShifted(player)).thenReturn(true);
        when(shifts.getWalker(player)).thenReturn(walker);
        when(walker.isUtilityMode()).thenReturn(true);
        when(walker.getCombat()).thenReturn(combat);
        when(player.isOp()).thenReturn(true);
        ShiftCommand commands = new ShiftCommand(null, shifts, null);
        for (String action : new String[]{"status", "phase2", "pound", "defeat", "corekill", "leg"}) {
            commands.onCommand(player, null, "shift", new String[]{"debug", action, "1"});
        }
        verify(combat).getDebugStatus();
        verifyNoMoreInteractions(combat);
    }

    @Test public void sameModeSelectionDoesNotInterruptReplayTasks() {
        config.set("story.arc.current", 2);
        Shifter plugin = start();
        BukkitTask replay = mock(BukkitTask.class);
        plugin.getArcTasks().track(replay);
        assertTrue(plugin.getStoryArcManager().setCurrentArc(2));
        assertTrue(plugin.getStoryArcManager().setCurrentArc(3));
        verify(replay, never()).cancel();
        assertTrue(plugin.getStoryArcManager().setCurrentArc(1));
        verify(replay).cancel();
    }

    @Test public void repeatableBossRoutesStayAvailableWithoutStoryFallback() {
        Shifter plugin = mock(Shifter.class);
        DrifterManager drifters = mock(DrifterManager.class);
        CrawlerManager crawlers = mock(CrawlerManager.class);
        when(plugin.getConfig()).thenReturn(config);
        config.set("story.arc.current", 2);
        StoryArcManager arcs = new StoryArcManager(plugin);
        when(plugin.getStoryArcManager()).thenReturn(arcs);
        when(plugin.getDrifterManager()).thenReturn(drifters);
        when(plugin.getCrawlerManager()).thenReturn(crawlers);
        when(player.isOp()).thenReturn(true);
        ShiftCommand command = new ShiftCommand(plugin, null, null);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            for (String action : new String[]{"drifterspawn", "drifterfight", "wavestart", "puzzlestart"}) {
                command.onCommand(player, null, "shift", new String[]{"debug", action});
            }
        }
        verify(drifters, times(2)).spawnDebugDrifter(any());
        verify(crawlers, times(2)).debugWaveStart(player);
        verify(drifters, never()).beginStageThreeFight();
        verify(plugin, never()).getCrawlerPuzzleManager();
    }
}
