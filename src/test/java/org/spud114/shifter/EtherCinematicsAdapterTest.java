package org.spud114.shifter;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.PluginDescriptionFile;
import org.bukkit.plugin.PluginManager;
import org.bukkit.scheduler.BukkitTask;
import org.junit.Before;
import org.junit.Test;
import org.spud114.shifter.walker.WalkerRideManager;

import java.util.List;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class EtherCinematicsAdapterTest extends GameplayFixture {
    private static final String PLAY = "ecine play arc2_test @p";
    private static final String STOP = "ecine stop";
    private final Plugin provider = mock(Plugin.class);
    private final PluginManager plugins = mock(PluginManager.class);
    private final PluginCommand command = mock(PluginCommand.class);
    private final Plugin packets = mock(Plugin.class);
    private final BukkitTask task = mock(BukkitTask.class);
    private final EtherCinematicsAdapter adapter = new EtherCinematicsAdapter(plugin);
    private final ShiftCommand router = new ShiftCommand(plugin, null, null);
    private Server server;
    private Runnable monitor;

    @Before public void setupProvider() {
        server = plugin.getServer();
        when(server.getPluginManager()).thenReturn(plugins);
        when(plugins.getPlugin("EtherCinematics")).thenReturn(provider);
        when(provider.isEnabled()).thenReturn(true);
        when(provider.getDescription()).thenReturn(new PluginDescriptionFile("EtherCinematics", "1.1.0", "test.Main"));
        when(server.getPluginCommand("ecine")).thenReturn(command);
        when(command.getPlugin()).thenReturn(provider);
        when(command.getName()).thenReturn("ecine");
        when(command.testPermissionSilent(player)).thenReturn(true);
        when(plugin.getShiftManager()).thenReturn(mock(ShiftManager.class));
        when(plugin.getWalkerRideManager()).thenReturn(mock(WalkerRideManager.class));
        when(plugin.getCutsceneAdapter()).thenReturn(adapter);
        when(player.isOp()).thenReturn(true);
        when(plugins.getPlugin("packetevents")).thenReturn(packets);
        when(packets.isEnabled()).thenReturn(true);
        when(packets.getDescription()).thenReturn(new PluginDescriptionFile("packetevents", "2.13.0", "test.Packets"));
        restore();
        config.set("ethercinematics.test-scene", "arc2_test");
        config.set("ethercinematics.expected-ticks", 100);
        when(scheduler.runTaskTimer(eq(plugin), any(Runnable.class), eq(1L), eq(1L))).thenAnswer(call -> {
            monitor = call.getArgument(1);
            return task;
        });
    }

    private void restore() {
        when(player.getWalkSpeed()).thenReturn(0.2f);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getSpectatorTarget()).thenReturn(null);
    }

    private void attach() {
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
        when(player.getWalkSpeed()).thenReturn(0f);
    }

    private void run(String... args) {
        assertTrue(router.onCommand(player, null, "shift", args));
    }

    private void start() {
        config.set("ethercinematics.enabled", true);
        when(server.dispatchCommand(player, PLAY)).thenReturn(true);
        run("scene", "ecine", "play");
        assertNotNull(monitor);
        tick(7);
        assertTrue(adapter.state(player).contains("STARTING"));
        teleport(player.getLocation());
        attach();
        tick(1);
        assertTrue(adapter.state(player).contains("PLAYING"));
    }

    private void teleport(Location from) {
        adapter.onTeleport(new PlayerTeleportEvent(player, from, new Location(world, 1000, 90, 500),
                PlayerTeleportEvent.TeleportCause.PLUGIN));
    }

    private void tick(int count) {
        for (int i = 0; i < count; i++) monitor.run();
    }

    private void ended(String result) {
        assertTrue(adapter.state(player), adapter.state(player).contains(result));
        verify(task).cancel();
    }

    @Test public void disabledByDefaultAndMissingOrDisabledProviderAreSafe() {
        run("scene", "ecine", "status");
        verify(player).sendMessage(contains("reported version: 1.1.0"));
        run("scene", "ecine", "play");
        config.set("ethercinematics.enabled", true);
        when(provider.isEnabled()).thenReturn(false);
        assertTrue(adapter.status(player).contains("provider disabled"));
        adapter.play(player);
        when(plugins.getPlugin("EtherCinematics")).thenReturn(null);
        assertTrue(adapter.status(player).contains("provider missing"));
        adapter.play(player);
        verify(server, never()).dispatchCommand(any(), anyString());
        assertNull(monitor);
    }

    @Test public void onlyAnOpCanRunAnExactConfiguredScene() {
        config.set("ethercinematics.enabled", true);
        when(player.isOp()).thenReturn(false);
        run("scene", "ecine", "play");
        when(player.isOp()).thenReturn(true);
        run("scene", "ecine", "play", "all");
        run("debug", "ecine", "play");
        run("scene", "ecine", "play all");
        assertEquals(List.of("status", "play", "state", "stop"),
                new ShiftTabCompleter(plugin).onTabComplete(player, null, "shift", new String[]{"scene","ecine",""}));
        for (String value : List.of("scene all", "../unsafe", "scene\nstopscene", "scene;op", "")) {
            config.set("ethercinematics.test-scene", value);
            adapter.play(player);
        }
        config.set("ethercinematics.test-scene", "arc2_test");
        config.set("ethercinematics.expected-ticks", -1);
        adapter.play(player);
        verify(server, never()).dispatchCommand(any(), anyString());
        verify(player, never()).setOp(anyBoolean());
    }

    @Test public void respectsCommandPermissionsOwnershipAndExistingCameras() {
        config.set("ethercinematics.enabled", true);
        when(command.testPermissionSilent(player)).thenReturn(false);
        adapter.play(player);
        when(command.testPermissionSilent(player)).thenReturn(true);
        when(command.getPlugin()).thenReturn(mock(Plugin.class));
        adapter.play(player);
        when(command.getPlugin()).thenReturn(provider);
        attach();
        adapter.play(player);
        adapter.stop(player);
        verify(server, never()).dispatchCommand(any(), anyString());
    }

    @Test public void rejectedDispatchAndMissingSceneNeverClaimACamera() {
        config.set("ethercinematics.enabled", true);
        adapter.play(player);
        assertTrue(adapter.state(player).contains("dispatch rejected"));
        assertNull(monitor);
        // EtherCinematics can acknowledge the command while reporting a missing scene to the player.
        when(server.dispatchCommand(player, PLAY)).thenReturn(true);
        adapter.play(player);
        tick(39);
        assertTrue(adapter.state(player).contains("STARTING"));
        tick(1);
        ended("FAILED_START");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void neverAdoptsAnUnrelatedLateCamera() {
        config.set("ethercinematics.enabled", true);
        when(server.dispatchCommand(player, PLAY)).thenReturn(true);
        adapter.play(player);
        attach();
        tick(1);
        ended("FAILED_START");
        adapter.stop(player);
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void lateAsyncPlaybackCannotReviveACancelledMonitor() {
        config.set("ethercinematics.enabled", true);
        when(server.dispatchCommand(player, PLAY)).thenReturn(true);
        adapter.play(player);
        adapter.play(player);
        verify(server).dispatchCommand(player, PLAY);
        adapter.cancel();
        teleport(player.getLocation());
        attach();
        tick(5);
        ended("CANCELLED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void returnPositionIsCapturedWhenLoadingFinishes() {
        config.set("ethercinematics.enabled", true);
        when(server.dispatchCommand(player, PLAY)).thenReturn(true);
        adapter.play(player);
        tick(15);
        Location moved = new Location(world, 18, 67, 40);
        teleport(moved);
        attach();
        tick(101);
        restore();
        when(player.getLocation()).thenReturn(moved);
        tick(3);
        ended("COMPLETED");
    }

    @Test public void completionRequiresReleaseAndStableRestoration() {
        start();
        verify(server).dispatchCommand(player, PLAY);
        run("scene", "ecine", "state");
        tick(101);
        assertTrue(adapter.state(player).contains("PLAYING"));
        restore();
        when(player.getLocation()).thenReturn(new Location(world, 9, 65, 8));
        tick(4);
        assertTrue(adapter.state(player).contains("RESTORING"));
        when(player.getLocation()).thenReturn(new Location(world, 4, 65, 8));
        tick(2);
        verify(task, never()).cancel();
        tick(1);
        ended("COMPLETED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void prematureReleaseIsInterrupted() {
        start();
        tick(20);
        restore();
        tick(1);
        ended("INTERRUPTED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void releaseWithoutOriginalModeTimesOutWithoutStoppingAnotherSession() {
        start();
        tick(100);
        when(player.getWalkSpeed()).thenReturn(0.2f);
        tick(100);
        ended("TIMEOUT");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void packetEventsMustBeAvailableDuringStartupAndPlayback() {
        config.set("ethercinematics.enabled", true);
        when(packets.isEnabled()).thenReturn(false);
        adapter.play(player);
        when(plugins.getPlugin("packetevents")).thenReturn(null);
        adapter.play(player);
        verify(server, never()).dispatchCommand(any(), anyString());
        when(plugins.getPlugin("packetevents")).thenReturn(packets);
        when(packets.isEnabled()).thenReturn(true);
        start();
        adapter.onDisable(new PluginDisableEvent(packets));
        ended("INTERRUPTED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void unsupportedProviderVersionsFailClosed() {
        config.set("ethercinematics.enabled", true);
        when(provider.getDescription()).thenReturn(new PluginDescriptionFile("EtherCinematics", "2.0", "other.Main"));
        adapter.play(player);
        verify(server, never()).dispatchCommand(any(), anyString());
    }

    @Test public void distantCutDoesNotOverwriteReturnPoint() {
        start();
        tick(50);
        teleport(new Location(world, 2000, 100, 3000));
        when(player.getWorld()).thenReturn(mock(org.bukkit.World.class));
        tick(50);
        when(player.getWorld()).thenReturn(world);
        restore();
        tick(3);
        ended("COMPLETED");
    }

    @Test public void creativeFlightAndWalkSpeedMustBothBeRestored() {
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        when(player.isFlying()).thenReturn(true);
        start();
        tick(100);
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        tick(4);
        when(player.isFlying()).thenReturn(false);
        when(player.getWalkSpeed()).thenReturn(0.2f);
        tick(4);
        verify(task, never()).cancel();
        when(player.isFlying()).thenReturn(true);
        tick(3);
        ended("COMPLETED");
    }

    @Test public void timeoutCancelsOnlyTheMonitor() {
        start();
        tick(199);
        verify(task, never()).cancel();
        tick(3);
        ended("TIMEOUT");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void onlyOwnerCanStopAndRepeatStopIsHarmless() {
        start();
        Player other = mock(Player.class);
        when(other.isOp()).thenReturn(true);
        adapter.stop(other);
        verify(task, never()).cancel();
        run("scene", "ecine", "stop");
        run("scene", "ecine", "stop");
        ended("MONITOR_STOPPED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void replacedTargetIsNeverStopped() {
        start();
        when(player.getSpectatorTarget()).thenReturn(mock(ArmorStand.class));
        adapter.stop(player);
        tick(1);
        ended("MONITOR_STOPPED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void replacedCommandIsNeverUsedForCleanup() {
        start();
        when(command.getPlugin()).thenReturn(mock(Plugin.class));
        adapter.cancel();
        ended("CANCELLED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void arcTwoToThreeCancelsEvenWithoutArcOneBoundary() {
        start();
        arcs.setCurrentArc(2);
        verify(task, never()).cancel();
        arcs.setCurrentArc(3);
        ended("CANCELLED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void providerDisableReleasesMonitorWithoutCallingDisabledPlugin() {
        start();
        adapter.onDisable(new PluginDisableEvent(provider));
        ended("INTERRUPTED");
        verify(server, never()).dispatchCommand(player, STOP);
    }

    @Test public void disconnectReleasesMonitorAndDefersToProviderQuitHandling() {
        start();
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(player);
        adapter.onQuit(quit);
        ended("INTERRUPTED");
        verify(server, never()).dispatchCommand(player, STOP);
    }
}
