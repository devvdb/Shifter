package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.junit.Before;
import org.junit.Test;
import org.spud114.shifter.CommandCatalog.Category;
import org.spud114.shifter.story.*;

import java.util.List;
import java.util.Set;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class CommandRoutingTest {
    private final Shifter plugin = mock(Shifter.class);
    private final StoryArcManager arcs = mock(StoryArcManager.class);
    private final ShifterStoryManager roles = mock(ShifterStoryManager.class);
    private final ShiftManager shifts = mock(ShiftManager.class);
    private final Player player = mock(Player.class);
    private final ShiftCommand router = new ShiftCommand(plugin, shifts, roles);
    private final ShiftTabCompleter tabs = new ShiftTabCompleter(plugin);

    @Before public void setup() {
        when(plugin.getStoryArcManager()).thenReturn(arcs);
        when(arcs.getCurrentArc()).thenReturn(1);
        when(player.isOp()).thenReturn(true);
    }

    private void run(String... args) {
        assertTrue(router.onCommand(player, null, "shift", args));
    }

    private List<String> complete(String... args) {
        return tabs.onTabComplete(player, null, "shift", args);
    }

    @Test public void legacyActionsResolveOnlyToTheirOriginalCategory() {
        checkActions(Category.DEBUG, Category.BOSS,
                "herobrinekill drifterspawn drifter4spawn drifterremove drifterremoveall drifterfight "
                + "drifterstun drifterpin drifterkill wavestart crawlerboss crawlerclear codepapers "
                + "puzzlestart lavaboss lavakill dividerboss dividerkill boss2complete");
        checkActions(Category.DEBUG, Category.STORY, "resetroles resetstory resetmatrix");
        checkActions(Category.DEBUG, Category.SCENE, "dunes intro");
        checkActions(Category.DEBUG, Category.DEBUG, "status leg phase2 pound core corekill defeat hitboxes");
        checkActions(Category.ITEM, Category.SETUP,
                "setspawn setcodewall setbossdropwall setlavapit setnethergatewall setnetherkeywall "
                + "setnetherbossdest setnetherbossdropwall setnetherbossarena setcrawlerlair "
                + "setcrawlerwall setcrawlerspawner setcrawlerchamber setshrine setmatrix setcompass");
        checkActions(Category.ITEM, Category.ITEM, "matrix sniper magnet compass relic weapon");
        checkActions(Category.ROLE, Category.ROLE, "matrix sniper technician list remove");
    }

    private void checkActions(Category root, Category expected, String actions) {
        for (String name : actions.split(" ")) {
            var action = CommandCatalog.resolve(root, name);
            assertNotNull(name, action);
            assertEquals(name, expected, action.category());
            assertSame(action, CommandCatalog.resolve(expected, name));
            assertTrue(name, complete(root.key(), "").contains(name));
        }
    }

    @Test public void everyAdminPathRejectsNonOperatorsBeforeDispatch() {
        when(player.isOp()).thenReturn(false);
        for (var action : CommandCatalog.ACTIONS) {
            run(action.category().key(), action.name(), "1");
            if (action.alias() != null) run(action.alias().key(), action.name(), "1");
            assertTrue(complete(action.category().key(), "").isEmpty());
            run("help", action.category().key());
        }
        run("story", "2");
        assertEquals(List.of("help", "shift", "unshift"), complete("help", ""));
        verifyNoInteractions(plugin, shifts, roles, arcs);
    }

    @Test public void rootHelpAndInvalidPathsCannotReachGameplay() {
        run();
        run("help");
        for (String root : List.of("debug", "role", "scene", "boss", "item", "setup", "story")) {
            run(root, "shift");
            run(root, "unshift");
        }
        run("item", "resetstory");
        run("debug", "arc", "2");
        run("boss", "dunes");
        run("scene", "dividerkill");
        run("drifterspawn");
        run("ſhift");
        run("unſhift");
        verify(plugin, times(2)).getStoryArcManager();
        verifyNoMoreInteractions(plugin);
        verifyNoInteractions(roles, shifts);
        verify(arcs, never()).setCurrentArc(anyInt());
    }

    @Test public void liveArcChangesDiscoveryWithoutDisablingOldCommands() {
        assertTrue(complete("setup", "").contains("setmatrix"));
        assertTrue(complete("debug", "").contains("intro"));
        run("help", "setup");
        verify(player).sendMessage(contains("setmatrix"));
        clearInvocations(player);
        when(arcs.getCurrentArc()).thenReturn(2);
        assertFalse(complete("setup", "").contains("setmatrix"));
        assertFalse(complete("debug", "").contains("intro"));
        assertTrue(complete("scene", "").contains("dunes"));
        run("help", "setup");
        verify(player, never()).sendMessage(contains("setmatrix"));
        StoryIntroManager intro = mock(StoryIntroManager.class);
        when(plugin.getStoryIntroManager()).thenReturn(intro);
        run("scene", "intro");
        run("debug", "intro");
        verify(intro, times(2)).releaseHeldIntro();
    }

    @Test public void oldAndNewAdminCommandsCallTheSameManagers() {
        CrawlerManager crawler = mock(CrawlerManager.class);
        LavaCrawlerBossManager lava = mock(LavaCrawlerBossManager.class);
        when(plugin.getCrawlerManager()).thenReturn(crawler);
        when(plugin.getLavaCrawlerBossManager()).thenReturn(lava);
        run("BOSS", "WaveStart");
        run("debug", "wavestart");
        verify(crawler, times(2)).debugWaveStart(player);
        run("setup", "setlavapit", "2");
        run("item", "setlavapit", "2");
        verify(lava, times(2)).givePitSetter(player, 2);
        run("story", "arc", "2");
        run("story", "2");
        verify(arcs, times(2)).setCurrentArc(2);
        run("role", "list");
        verify(roles).getOnlineSurvivors();
        run("debug", "status");
        verify(shifts).isShifted(player);
        verifyNoMoreInteractions(shifts);
    }

    @Test public void storyOnlyBossAndSetupRoutesKeepTheirArcGuardsAcrossAliases() {
        var puzzle = mock(CrawlerPuzzleManager.class);
        when(plugin.getCrawlerPuzzleManager()).thenReturn(puzzle);
        for (String root : List.of("boss", "debug")) run(root, "codepapers");
        for (String root : List.of("setup", "item")) run(root, "setcodewall");
        verify(puzzle, times(2)).giveCodePapers(player);
        verify(puzzle, times(2)).giveCodeWallSetter(player);
        clearInvocations(puzzle, player);
        when(arcs.isPostArcOne()).thenReturn(true);
        for (String root : List.of("boss", "debug")) {
            for (String action : List.of("herobrinekill", "codepapers", "puzzlestart", "boss2complete")) {
                run(root, action);
            }
        }
        for (String root : List.of("setup", "item")) {
            for (String action : List.of("setspawn", "setmatrix", "setcompass", "setshrine", "setcodewall", "setbossdropwall")) {
                run(root, action, "1");
            }
        }
        verify(player, times(20)).sendMessage(contains("requires Arc 1"));
        verifyNoInteractions(puzzle);
    }

    @Test public void weaponAndRelicStillGrantTheSameItem() {
        RelicWeaponManager relics = mock(RelicWeaponManager.class);
        when(plugin.getRelicWeaponManager()).thenReturn(relics);
        try (var bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.getPlayerExact("Alice")).thenReturn(player);
            run("item", "weapon", "gale", "Alice");
            run("item", "relic", "gale", "Alice");
            verify(relics, times(2)).giveRelic(player, "gale");
        }
    }

    @Test public void suggestionsFollowCanonicalAndAliasArgumentPositions() {
        assertEquals(Set.of("help", "shift", "unshift", "boss", "setup", "item", "role",
                "story", "scene", "debug"), Set.copyOf(complete("")));
        assertEquals(complete(""), complete("help", ""));
        assertEquals(List.of("1", "2", "3"), complete("story", "arc", ""));
        assertEquals(List.of("gale", "gravetide"), complete("item", "weapon", "G"));
        assertEquals(List.of("1", "2", "3", "4"), complete("setup", "setcrawlerspawner", ""));
        assertEquals(complete("setup", "setlavapit", ""), complete("item", "setlavapit", ""));
        assertEquals(List.of("dividerboss", "dividerkill"), complete("boss", "DIV"));
        assertTrue(complete("shift", "").isEmpty());
    }

    @Test public void consoleCannotReachPlayerOnlyAliases() {
        CommandSender console = mock(CommandSender.class);
        when(console.isOp()).thenReturn(true);
        for (String[] args : List.of(new String[]{"story", "resetstory"}, new String[]{"item", "setshrine"},
                new String[]{"debug", "resetroles"}, new String[]{"scene", "dunes"})) {
            assertTrue(router.onCommand(console, null, "shift", args));
        }
        verifyNoInteractions(plugin, shifts, roles, arcs);
    }
}
