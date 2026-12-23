package org.spud114.shifter;

import org.bukkit.*;
import org.bukkit.attribute.*;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;
import org.junit.Test;
import org.spud114.shifter.story.*;

import java.lang.reflect.Field;
import java.util.*;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

public class EncounterRegressionTest extends GameplayFixture {
    // Drive the last combat tick without simulating minutes of entity rendering.
    private static Field field(Class<?> owner, String name) throws Exception {
        Field f = owner.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    private static void invoke(Object target, String name) throws Exception {
        var method = target.getClass().getDeclaredMethod(name);
        method.setAccessible(true);
        method.invoke(target);
    }

    private void location(String path) {
        config.set(path + ".world", "arena");
        config.set(path + ".x", 4);
        config.set(path + ".y", 65);
        config.set(path + ".z", 8);
    }

    @Test public void combatAndReplayValuesRemainAtCheckpoint() throws Exception {
        checkValues(DrifterManager.class, Map.of("SEGMENT_MAX_HEALTH", 139.0, "BOW_DAMAGE", 9.0,
                "CROSSBOW_DAMAGE", 12.0, "RAM_PLAYER_DAMAGE", 7.0, "SLAM_PLAYER_DAMAGE", 10.0,
                "STAGE4_MAX_HEALTH", 1100.0, "STAGE4_RANGED_DAMAGE", 13.0,
                "STAGE4_CROSSBOW_DAMAGE", 17.0, "STAGE4_MACE_DAMAGE", 28.0));
        checkValues(CrawlerManager.class, Map.of("SPAWNER_HP", 60.0, "BOSS_HP", 900.0,
                "BOSS_BOW_DAMAGE", 8.0, "BOSS_CROSSBOW_DAMAGE", 12.0,
                "REPLAY_SUPPLY_CHANCE", 0.35, "REPLAY_RELIC_CHANCE", 0.00005));
        checkValues(LavaCrawlerBossManager.class, Map.of("MAX_HEALTH", 700.0,
                "SUBMERGED_BOW_DAMAGE", 4.0, "SUBMERGED_SNOWBALL_DAMAGE", 10.0,
                "RING_DAMAGE", 8.0, "BOW_DAMAGE", 8.0, "CROSSBOW_DAMAGE", 11.0, "SNOWBALL_DAMAGE", 30.0));
        checkValues(NetherTitanBossManager.class, Map.of("MAX_HEALTH", 1000.0, "SLAM_DAMAGE", 10.0,
                "AXE_DAMAGE", 8.0, "PHASE_TWO_BOW_DAMAGE", 12.0, "PHASE_TWO_CROSSBOW_DAMAGE", 16.0,
                "PHASE_TWO_MACE_DAMAGE", 70.0, "PHASE_TWO_AXE_DAMAGE", 24.0));
    }

    private static void checkValues(Class<?> owner, Map<String, Double> expected) throws Exception {
        for (var entry : expected.entrySet()) {
            assertEquals(owner.getSimpleName() + "." + entry.getKey(), entry.getValue(),
                    field(owner, entry.getKey()).getDouble(null), 0.0);
        }
    }

    @Test public void laterArcBossCommandsKeepTheirIndependentRoutes() {
        var lava = mock(LavaCrawlerBossManager.class);
        var divider = mock(NetherTitanBossManager.class);
        var drifter = mock(DrifterManager.class);
        when(plugin.getLavaCrawlerBossManager()).thenReturn(lava);
        when(plugin.getNetherTitanBossManager()).thenReturn(divider);
        when(plugin.getDrifterManager()).thenReturn(drifter);
        doReturn(new CrawlerManager(plugin)).when(plugin).getCrawlerManager();
        when(player.isOp()).thenReturn(true);
        var commands = new ShiftCommand(plugin, null, null);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            for (String action : List.of("drifterspawn", "drifter4spawn", "crawlerboss", "lavaboss", "dividerboss")) {
                commands.onCommand(player, null, "shift", new String[]{"debug", action});
            }
            verify(drifter).spawnDebugDrifter(any());
            verify(drifter).spawnDebugStageFourDrifter(any());
            verify(lava, times(2)).debugStartBoss(player);
            verify(divider).debugStart(player);
            clearInvocations(drifter, lava, divider);
        }
    }

    @Test public void boundaryCancelsPendingWorkAndLeavesCompletedTasksAlone() {
        var pending = mock(BukkitTask.class);
        var finished = mock(BukkitTask.class);
        var action = mock(Runnable.class);
        var callbacks = org.mockito.ArgumentCaptor.forClass(Runnable.class);
        when(scheduler.runTaskLater(eq(plugin), callbacks.capture(), eq(10L))).thenReturn(finished, pending);
        var tasks = plugin.getArcTasks();
        tasks.encounterLater(action, 10L);
        callbacks.getValue().run();
        tasks.encounterLater(action, 10L);
        tasks.stop();
        callbacks.getValue().run();
        verify(action).run();
        verify(pending).cancel();
        verify(finished, never()).cancel();
    }

    @Test public void waveCompletionBySwordDoesNotEnterThePuzzle() {
        var sword = mock(ItemStack.class);
        when(sword.getType()).thenReturn(Material.NETHERITE_SWORD);
        when(inventory.getItemInMainHand()).thenReturn(sword);
        when(world.spawn(any(Location.class), eq(BlockDisplay.class))).thenReturn(mock(BlockDisplay.class));
        List<Interaction> targets = new ArrayList<>();
        when(world.spawn(any(Location.class), eq(Interaction.class))).thenAnswer(c -> {
            Interaction target = mock(Interaction.class);
            when(target.getUniqueId()).thenReturn(UUID.randomUUID());
            targets.add(target);
            return target;
        });
        for (int i = 1; i <= 4; i++) location("story.crawler.spawners." + i);
        // Disconnect before the last hit resolves to avoid random loot in this test.
        when(player.isOnline()).thenReturn(false);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            config.set("story.crawler.replay-ready-at", null);
            targets.clear();
            var manager = new CrawlerManager(plugin);
            assertTrue(manager.debugWaveStart(player));
            assertEquals(4, targets.size());
            for (Interaction target : targets) {
                var event = mock(EntityDamageByEntityEvent.class);
                when(event.getEntity()).thenReturn(target);
                when(event.getDamager()).thenReturn(player);
                for (int i = 0; i < 5; i++) manager.onDamage(event);
                verify(event, times(5)).setCancelled(true);
            }
            assertTrue(config.getLong("story.crawler.replay-ready-at") > System.currentTimeMillis());
            assertFalse(config.contains("story.crawler.completed"));
        }
        verify(plugin, never()).getCrawlerPuzzleManager();
    }

    @Test public void yamlRestartKeepsRolesLivesBindingLocationsAndReplayDeadline() throws Exception {
        UUID eliminated = UUID.randomUUID();
        bukkit.when(() -> Bukkit.getOfflinePlayer(id)).thenReturn(player);
        when(player.getName()).thenReturn("Tester");
        new ShifterStoryManager(plugin).setTechnician(id);
        config.set("story.lives." + id, 3);
        config.set("story.lives." + eliminated, 0);
        config.set("story.crawler.completed", true);
        config.set("story.compass.pending-stage", 4);
        config.set("story.rewards.stage3-drifter", true);
        config.set("story.rewards.stage4-drifter", true);
        location("story.crawler.lair-entrance");
        location("story.nether-boss.boss-arena");
        for (int i = 1; i <= 3; i++) location("story.lava-crawler.pits." + i);
        for (int i = 1; i <= 4; i++) location("story.crawler.spawners." + i);
        assertTrue(arcs.bindBeast(7, player));
        long start = System.currentTimeMillis();
        invoke(new CrawlerManager(plugin), "completeReplayEncounter");
        String yaml = config.saveToString();
        var restored = new YamlConfiguration();
        restored.loadFromString(yaml);
        when(plugin.getConfig()).thenReturn(restored);
        var loaded = new StoryArcManager(plugin);
        when(plugin.getStoryArcManager()).thenReturn(loaded);
        assertEquals(id, new ShifterStoryManager(plugin).getTechnicianId());
        assertEquals(3, new StoryLifeManager(plugin).getLives(id));
        assertEquals(0, new StoryLifeManager(plugin).getLives(eliminated));
        assertEquals(id, loaded.getBoundPlayerId(7));
        assertEquals(7, loaded.getBoundBeastFor(id));
        assertTrue(loaded.isBeastDefeated(7));
        var other = mock(Player.class);
        when(other.getUniqueId()).thenReturn(eliminated);
        assertFalse(loaded.bindBeast(7, other));
        assertEquals(player.getLocation(), new NetherBossGatewayManager(plugin).getBossArena());
        var lava = new LavaCrawlerBossManager(plugin);
        var pit = lava.getClass().getDeclaredMethod("getPit", int.class);
        pit.setAccessible(true);
        for (int i = 1; i <= 3; i++) assertEquals(player.getLocation(), pit.invoke(lava, i));
        long ready = restored.getLong("story.crawler.replay-ready-at");
        assertTrue(ready >= start + 1200000 && ready <= System.currentTimeMillis() + 1200000);
        var waves = new CrawlerManager(plugin);
        assertEquals(player.getLocation(), waves.getLairEntrance());
        waves.loadConfiguredVisuals();
        for (int i = 0; i < 40; i++) waves.tick();
        verifyNoInteractions(inventory);
        verify(world, never()).spawn(any(Location.class), eq(Interaction.class));
        assertEquals(yaml, restored.saveToString());
        loaded.setCurrentArc(1);
        var rewards = new StoryRewardManager(plugin);
        rewards.rewardAfterStageThreeDrifter();
        rewards.rewardAfterStageFourDrifter();
        verifyNoInteractions(inventory);
    }

    @Test public void healthRestorationRespectsCustomBasesPenaltiesAndEarnedHearts() throws Exception {
        var health = mock(AttributeInstance.class);
        when(player.getAttribute(Attribute.MAX_HEALTH)).thenReturn(health);
        var lava = new LavaCrawlerBossManager(plugin);
        config.set("story.permanent-heart-loss." + id, 2);
        config.set("story.bonus-hearts." + id, 3);
        when(health.getBaseValue()).thenReturn(20.0);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            lava.applyBonusHearts(player);
        }
        verifyNoInteractions(health);
        config.set("story.arc.current", 1);
        when(health.getBaseValue()).thenReturn(20.0, 22.0, 34.0);
        for (int i = 0; i < 3; i++) lava.applyBonusHearts(player);
        verify(health).setBaseValue(22.0);
        verify(health, times(1)).setBaseValue(anyDouble());
        var award = lava.getClass().getDeclaredMethod("givePermanentBonusHeart", Player.class);
        award.setAccessible(true);
        award.invoke(lava, player);
        verify(health).setBaseValue(36.0);
        assertEquals(4, config.getInt("story.bonus-hearts." + id));
        assertEquals(2, config.getInt("story.permanent-heart-loss." + id));
    }

    @Test public void lavaAndDividerFinishWithoutOpeningStoryGates() throws Exception {
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            String before = config.saveToString();
            var lava = new LavaCrawlerBossManager(plugin);
            var divider = new NetherTitanBossManager(plugin);
            field(lava.getClass(), "bossLocation").set(lava, player.getLocation());
            for (Object boss : List.of(lava, divider)) {
                field(boss.getClass(), "stateTicks").set(boss, 60);
                field(boss.getClass(), "bossBar").set(boss, bar);
                invoke(boss, "tickDying");
                assertEquals("DEAD", field(boss.getClass(), "state").get(boss).toString());
            }
            assertEquals(before, config.saveToString());
        }
        verify(bar, times(4)).removeAll();
        verify(plugin, never()).getNetherBossGatewayManager();
    }

    @Test @SuppressWarnings("unchecked")
    public void bothDriftersCleanUpOnDeathOrInterruptedDeath() throws Exception {
        when(plugin.getStoryManager()).thenReturn(mock(ShifterStoryManager.class));
        when(world.spawnFallingBlock(any(Location.class), nullable(org.bukkit.block.data.BlockData.class)))
                .thenReturn(mock(FallingBlock.class));
        var type = Class.forName(DrifterManager.class.getName() + "$DrifterInstance");
        var create = type.getDeclaredConstructor(Location.class, DrifterManager.DrifterKind.class);
        create.setAccessible(true);
        var finish = DrifterManager.class.getDeclaredMethod("finishDeath", type);
        finish.setAccessible(true);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            for (var kind : DrifterManager.DrifterKind.values()) {
                var manager = new DrifterManager(plugin);
                var instance = create.newInstance(player.getLocation(), kind);
                ((List<Location>) field(type, "segmentPositions").get(instance)).add(player.getLocation());
                field(type, "bossBar").set(instance, bar);
                ((List<Object>) field(DrifterManager.class, "debugDrifters").get(manager)).add(instance);
                finish.invoke(manager, instance);
                manager.tick();
                assertFalse(manager.startNearestDebugFight(player.getLocation()));
                verify(bar, never()).removeAll();
                if (arc == 2) manager.removeAllDebugDrifters();
                else for (int tick = 0; tick < 4; tick++) manager.tick();
                verify(bar).removeAll();
                assertEquals(0, manager.removeAllDebugDrifters());
                clearInvocations(bar);
            }
        }
        verify(plugin, never()).getCompassManager();
        verify(plugin, never()).getStageFourManager();
    }

    @Test public void greatCrawlerUsesItsChamberAndPaysOnceWithoutStoryProgress() throws Exception {
        location("story.crawler.boss-chamber");
        var hitbox = mock(Interaction.class);
        var display = mock(BlockDisplay.class);
        when(world.spawn(any(Location.class), eq(BlockDisplay.class))).thenReturn(display);
        when(world.spawn(any(Location.class), eq(Interaction.class))).thenReturn(hitbox);
        when(hitbox.isValid()).thenReturn(true);
        var air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(world.getBlockAt(any(Location.class))).thenReturn(air);
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        when(player.isOp()).thenReturn(true);
        for (int arc : new int[]{2, 3}) {
            config.set("story.arc.current", arc);
            var manager = new CrawlerManager(plugin);
            when(plugin.getCrawlerManager()).thenReturn(manager);
            var commands = new ShiftCommand(plugin, null, null);
            commands.onCommand(player, null, "shift", new String[]{"debug", "crawlerboss", "great"});
            verify(bar).setTitle(contains("900/900"));
            assertFalse(manager.debugWaveStart(player));
            invoke(manager, "finishBossDeath");
            invoke(manager, "finishBossDeath");
            verify(inventory).addItem(
                    argThat(item -> item.getType() == Material.TOTEM_OF_UNDYING && item.getAmount() == 1),
                    argThat(item -> item.getType() == Material.GOLDEN_APPLE && item.getAmount() == 2));
            verify(bar).removeAll();
            verify(hitbox).remove();
            assertFalse(config.contains("story.crawler.completed"));
            clearInvocations(inventory, bar, hitbox);
        }
    }
}
