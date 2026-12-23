package org.spud114.shifter;

import java.util.List;
import java.util.UUID;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.Test;
import org.mockito.ArgumentCaptor;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class ShiftCommandTest {
    private final Player player = mock(Player.class);
    private final ShiftManager manager = mock(ShiftManager.class);
    private final ShiftCommand command = new ShiftCommand(null, manager, null);
    private final ShiftTabCompleter tabs = new ShiftTabCompleter();

    private void run(String... args) {
        assertTrue(command.onCommand(player, null, "shift", args));
    }

    private List<String> messages() {
        ArgumentCaptor<String> lines = ArgumentCaptor.forClass(String.class);
        verify(player, atLeastOnce()).sendMessage(lines.capture());
        return lines.getAllValues();
    }

    @Test public void helpIsIdenticalAndNeverTouchesTransformationState() {
        run();
        List<String> root = messages();
        assertTrue(root.stream().anyMatch(s -> s.contains("/shift unshift")));
        assertFalse(root.stream().anyMatch(s -> s.contains("/shift debug")));
        clearInvocations(player);
        run("help");
        assertEquals(root, messages());
        verifyNoInteractions(manager);
    }

    @Test public void invalidInputNeverTouchesTransformationState() {
        run("unknown");
        run("shift", "extra");
        run("unshift", "extra");
        assertEquals(3, messages().size());
        verifyNoInteractions(manager);
    }

    @Test public void explicitShiftOnlyRequestsActivation() {
        run("SHIFT");
        verify(manager).shift(player);
        verifyNoMoreInteractions(manager);
    }

    @Test public void alreadyShiftedIsRejectedBeforeEffects() {
        ShiftManager real = spy(new ShiftManager(null));
        doReturn(true).when(real).isShifted(player);
        new ShiftCommand(null, real, null).onCommand(player, null, "shift", new String[]{"shift"});
        verify(real, never()).unshift(player);
        verify(player, never()).getWorld();
        verify(player).sendMessage(contains("already shifted"));
    }

    @Test public void recoveryDenialIsCheckedOnceBeforeEffects() {
        ShiftManager real = spy(new ShiftManager(null));
        when(player.getUniqueId()).thenReturn(UUID.randomUUID());
        doReturn(false).when(real).canShift(player);
        new ShiftCommand(null, real, null).onCommand(player, null, "shift", new String[]{"shift"});
        verify(real).canShift(player);
        verify(player, never()).getWorld();
    }

    @Test public void unshiftRequiresActiveWalker() {
        run("unshift");
        verify(manager, never()).unshift(player);
        verify(player).sendMessage(contains("not shifted"));
        when(manager.isShifted(player)).thenReturn(true);
        run("unshift");
        verify(manager).unshift(player);
        verify(manager, never()).shift(player);
    }

    @Test public void administrationRequiresOpForExecutionAndCompletion() {
        assertEquals(List.of("help", "shift", "unshift"),
                tabs.onTabComplete(player, null, "shift", new String[]{""}));
        for (String category : List.of("story", "debug", "role", "item")) {
            run(category);
            assertTrue(tabs.onTabComplete(player, null, "shift", new String[]{category, ""}).isEmpty());
        }
        assertEquals(4, messages().size());
        clearInvocations(player);
        when(player.isOp()).thenReturn(true);
        run("help");
        assertTrue(messages().stream().anyMatch(s -> s.contains("/shift debug")));
        assertTrue(tabs.onTabComplete(player, null, "shift", new String[]{"debug", "leg", ""})
                .contains("1"));
        verifyNoInteractions(manager);
    }

    @Test public void consoleCannotTransform() {
        CommandSender console = mock(CommandSender.class);
        when(console.isOp()).thenReturn(true);
        for (String action : List.of("shift", "unshift")) {
            command.onCommand(console, null, "shift", new String[]{action});
        }
        assertEquals(List.of("help", "role", "item", "story"),
                tabs.onTabComplete(console, null, "shift", new String[]{""}));
        verifyNoInteractions(manager);
    }
}
