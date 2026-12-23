package org.spud114.shifter;

import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.event.player.*;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffectType;
import org.junit.Test;
import org.spud114.shifter.listener.*;
import org.spud114.shifter.walker.*;
import org.spud114.shifter.walker.combat.WalkerCombat;
import org.spud114.shifter.walker.combat.WalkerSegment;

import java.util.Map;
import java.util.UUID;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class WalkerRegressionTest extends GameplayFixture {
    private final ShiftManager shifts = new ShiftManager(plugin);
    private final ShiftCommand commands = new ShiftCommand(plugin, shifts, null);

    @SuppressWarnings("unchecked")
    private Map<UUID, Long> timer(String name) throws ReflectiveOperationException {
        var field = ShiftManager.class.getDeclaredField(name);
        field.setAccessible(true);
        return (Map<UUID, Long>) field.get(shifts);
    }

    private void run(String... args) {
        assertTrue(commands.onCommand(player, null, "shift", args));
    }

    @Test public void movementAndFootfallsRespectModeAndScale() {
        try (var plugins = mockStatic(JavaPlugin.class);
             var legs = mockConstruction(WalkerLeg.class);
             var models = mockConstruction(WalkerModel.class)) {
            plugins.when(() -> JavaPlugin.getPlugin(Shifter.class)).thenReturn(plugin);
            when(player.getWalkSpeed()).thenReturn(0.2f);
            when(world.getHighestBlockAt(anyInt(), anyInt())).thenReturn(mock(Block.class));
            for (int arc : new int[]{1, 2, 3}) {
                config.set("story.arc.current", arc);
                clearInvocations(world, player, bar);
                run("shift");
                Walker walker = shifts.getWalker(player);
                assertEquals(arc != 1, walker.isUtilityMode());
                assertEquals(arc == 1 ? 1.0 : 0.8, walker.getModelScale(), 0.0);
                verify(world, times(30)).strikeLightningEffect(any());
                if (arc == 1) verify(bar).setTitle(contains("LEGS"));
                else verify(bar).removeAll();
                var core = mock(WalkerSegment.class);
                when(core.getType()).thenReturn(WalkerSegment.Type.CORE);
                walker.getCombat().damageSegment(core, 5.0, player);
                if (arc == 1) verify(player).sendMessage(contains("protected by its legs"));
                else verifyNoInteractions(core);

                Input keys = mock(Input.class);
                when(keys.isForward()).thenReturn(true);
                PlayerInputEvent event = mock(PlayerInputEvent.class);
                when(event.getPlayer()).thenReturn(player);
                when(event.getInput()).thenReturn(keys);
                new WalkerInputListener(shifts).onPlayerInput(event);
                double z = walker.getRootLocation().getZ();
                if (arc != 1) {
                    Location foot = player.getLocation();
                    when(walker.getLegA().getCurrentFoot()).thenReturn(foot);
                    when(walker.getLegA().getLandingSerial()).thenReturn(1L);
                }
                shifts.tick();
                assertEquals(z + 1000.0 / 60 / 20, walker.getRootLocation().getZ(), 0.00001);
                if (arc != 1) {
                    verify(world).getNearbyEntities(any(Location.class), anyDouble(), anyDouble(), anyDouble());
                    verify(world, never()).getBlockAt(anyInt(), anyInt(), anyInt());
                }
                shifts.shutdown();
                verify(models.constructed().getLast()).remove();
                verify(player).setWalkSpeed(0.2f);
                verify(player).setGravity(true);
                verify(player).removePotionEffect(PotionEffectType.INVISIBILITY);
                assertFalse(shifts.isShifted(player));
            }
        }
    }

    @Test public void explicitAndOffhandUnshiftShareRecovery() throws Exception {
        try (var walkers = mockConstruction(Walker.class, (w, ctx) -> {
            when(w.getPlayer()).thenReturn(player);
            when(w.getCombat()).thenReturn(mock(WalkerCombat.class));
        })) {
            for (boolean swap : new boolean[]{false, true}) {
                run("shift");
                run();
                run("shift");
                assertTrue(shifts.isShifted(player));
                if (swap) {
                    PlayerSwapHandItemsEvent event = mock(PlayerSwapHandItemsEvent.class);
                    when(event.getPlayer()).thenReturn(player);
                    new UnshiftListener(shifts).onSwapHands(event);
                    verify(event).setCancelled(true);
                } else run("unshift");
                verify(walkers.constructed().getLast()).remove();
                assertFalse(shifts.isShifted(player));
                assertEquals(6000L, (long) timer("remainingExhaustionTicks").get(id));
                long remaining = timer("cooldownEnds").get(id) - System.currentTimeMillis();
                assertTrue(remaining > 1495000 && remaining <= 1500000);
                assertFalse(shifts.canShift(player));
                timer("remainingExhaustionTicks").put(id, 1L);
                shifts.tick();
                assertFalse(shifts.canShift(player));
                timer("cooldownEnds").put(id, System.currentTimeMillis() - 1);
                assertTrue(shifts.canShift(player));
            }
        }
    }

    @Test public void energyExpiresExactlyOnLastTick() throws Exception {
        try (var walkers = mockConstruction(Walker.class, (w, ctx) -> {
            when(w.getPlayer()).thenReturn(player);
            when(w.getCombat()).thenReturn(mock(WalkerCombat.class));
        })) {
            run("shift");
            assertEquals(24000L, (long) timer("remainingShiftTicks").get(id));
            timer("remainingShiftTicks").put(id, 2L);
            shifts.tick();
            assertTrue(shifts.isShifted(player));
            shifts.tick();
            assertFalse(shifts.isShifted(player));
            verify(walkers.constructed().getFirst()).remove();
        }
    }

    @Test public void disconnectCleansOnceAndCannotBypassRecovery() {
        try (var walkers = mockConstruction(Walker.class, (w, ctx) -> when(w.getPlayer()).thenReturn(player))) {
            run("shift");
            PlayerQuitEvent event = mock(PlayerQuitEvent.class);
            when(event.getPlayer()).thenReturn(player);
            var listener = new UnshiftListener(shifts);
            listener.onQuit(event);
            listener.onQuit(event);
            assertFalse(shifts.isShifted(player));
            assertFalse(shifts.canShift(player));
            verify(walkers.constructed().getFirst()).remove();
            verify(player).removePotionEffect(PotionEffectType.INVISIBILITY);
            verify(bar).removeAll();
        }
    }

    @Test public void boundaryEndsOnlyIncompatibleWalkerWithoutExhaustion() {
        try (var walkers = mockConstruction(Walker.class, (w, ctx) -> {
            when(w.getPlayer()).thenReturn(player);
            doReturn(arcs.isPostArcOne()).when(w).isUtilityMode();
        })) {
            for (int arc : new int[]{1, 2, 3, 1}) {
                config.set("story.arc.current", arc);
                shifts.endIncompatibleWalkers();
                assertEquals(arc == 3, shifts.isShifted(player));
                if (!shifts.isShifted(player)) run("shift");
                assertTrue(shifts.isShifted(player));
            }
            assertEquals(3, walkers.constructed().size());
            shifts.shutdown();
            for (Walker walker : walkers.constructed()) verify(walker).remove();
        }
    }

    @Test public void onlyUtilityWalkersCarryRidersAndSneakReleasesThem() {
        var rides = new WalkerRideManager(plugin);
        Player rider = mock(Player.class);
        UUID riderId = UUID.randomUUID();
        when(rider.getUniqueId()).thenReturn(riderId);
        when(rider.isOnline()).thenReturn(true);
        when(rider.getLocation()).thenReturn(new Location(world, 0, 65, 0, 45, 15));
        bukkit.when(() -> org.bukkit.Bukkit.getPlayer(riderId)).thenReturn(rider);
        Walker walker = mock(Walker.class);
        when(walker.getPlayer()).thenReturn(player);
        when(walker.getRideLocation()).thenReturn(new Location(world, 4, 150, 8));
        doReturn(player.getLocation()).when(walker).getSafeGroundLocation();
        Block ground = mock(Block.class);
        when(world.getHighestBlockAt(4, 8)).thenReturn(ground);
        when(ground.getY()).thenReturn(64);
        ShiftManager manager = mock(ShiftManager.class);
        when(plugin.getShiftManager()).thenReturn(manager);
        when(manager.getWalker(player)).thenReturn(walker);
        Interaction hitbox = mock(Interaction.class);
        UUID hitboxId = UUID.randomUUID();
        when(hitbox.getUniqueId()).thenReturn(hitboxId);
        var event = new PlayerInteractEntityEvent(rider, hitbox);
        try (var combat = mockStatic(WalkerCombat.class)) {
            combat.when(() -> WalkerCombat.findWalkerForHitbox(hitboxId)).thenReturn(walker);
            rides.onInteract(event);
            assertFalse(event.isCancelled());
            when(walker.isUtilityMode()).thenReturn(true);
            rides.onInteract(event);
            assertTrue(event.isCancelled());
            rides.tick();
            verify(rider, times(2)).teleport(new Location(world, 4, 150, 8, 45, 15));
            rides.onSneak(new PlayerToggleSneakEvent(rider, true));
            rides.tick();
            verify(rider).teleport(new Location(world, 4.5, 65, 8.5));
            rides.onInteract(event);
            rides.releaseRiders(walker);
            verify(rider).teleport(player.getLocation());
        }
    }
}
