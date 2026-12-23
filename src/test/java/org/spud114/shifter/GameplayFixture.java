package org.spud114.shifter;

import org.bukkit.*;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.scheduler.BukkitScheduler;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.junit.After;
import org.junit.Before;
import org.mockito.MockedStatic;
import org.spud114.shifter.story.StoryArcManager;

import java.util.UUID;

import static org.mockito.Mockito.*;

/** Real Spigot value types and in-memory YAML, with no filesystem or running Minecraft server. */
abstract class GameplayFixture {
    final Shifter plugin = mock(Shifter.class);
    final YamlConfiguration config = new YamlConfiguration();
    final Player player = mock(Player.class);
    final World world = mock(World.class);
    final PlayerInventory inventory = mock(PlayerInventory.class);
    final UUID id = UUID.randomUUID();
    final BukkitScheduler scheduler = mock(BukkitScheduler.class);
    final BossBar bar = mock(BossBar.class);
    MockedStatic<Bukkit> bukkit;
    StoryArcManager arcs;

    @Before public void setUpGameplay() throws Exception {
        bukkit = mockStatic(Bukkit.class);
        // Spigot resolves Sound, Attribute and PotionEffectType constants at class initialization.
        bukkit.when(() -> Bukkit.getRegistry(any())).thenAnswer(call -> {
            Class<?> type = call.getArgument(0);
            return mock(Registry.class, lookup -> {
                if (lookup.getMethod().getName().startsWith("get")) return mock(type);
                return RETURNS_DEFAULTS.answer(lookup);
            });
        });
        Class.forName("org.bukkit.Registry");
        bukkit.when(Bukkit::getScheduler).thenReturn(scheduler);
        bukkit.when(() -> Bukkit.getPlayer(id)).thenReturn(player);
        bukkit.when(() -> Bukkit.getWorld("arena")).thenReturn(world);
        bukkit.when(() -> Bukkit.createBossBar(anyString(), any(), any())).thenReturn(bar);
        when(scheduler.runTaskLater(any(), any(Runnable.class), anyLong())).thenAnswer(c -> mock(BukkitTask.class));
        when(scheduler.runTaskTimer(any(), any(Runnable.class), anyLong(), anyLong())).thenAnswer(c -> mock(BukkitTask.class));
        when(plugin.getName()).thenReturn("Shifter");
        Server server = mock(Server.class);
        when(plugin.getServer()).thenReturn(server);
        when(server.getScheduler()).thenReturn(scheduler);
        when(plugin.getConfig()).thenReturn(config);
        config.set("story.arc.current", 2);
        arcs = new StoryArcManager(plugin);
        when(plugin.getStoryArcManager()).thenReturn(arcs);
        when(plugin.getArcTasks()).thenReturn(new ArcTasks(plugin));
        when(world.getName()).thenReturn("arena");
        when(player.getUniqueId()).thenReturn(id);
        when(player.getWorld()).thenReturn(world);
        when(player.getLocation()).thenAnswer(c -> new Location(world, 4, 65, 8));
        when(player.getEyeLocation()).thenAnswer(c -> new Location(world, 4, 66, 8));
        when(player.getVelocity()).thenAnswer(c -> new Vector());
        when(player.isOnline()).thenReturn(true);
        when(player.getInventory()).thenReturn(inventory);
    }

    @After public void closeBukkit() {
        bukkit.close();
    }
}
