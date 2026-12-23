package org.spud114.shifter;

import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Only tasks owned by a story/encounter session. Relics and the plugin tick are independent. */
public final class ArcTasks implements Listener {
    private final Shifter plugin;
    private final Set<BukkitTask> timers = new HashSet<>();
    private final Map<Player, Location> travelOrigins = new HashMap<>();
    private final Map<Player, Boolean> protectedPlayers = new HashMap<>();
    private final Set<Entity> debris = new HashSet<>();
    // A queued callback must stay invalid even after 1 -> 2 -> 1.
    private volatile long generation;

    ArcTasks(Shifter plugin) {
        this.plugin = plugin;
    }

    // The puzzle listener can submit from async chat. Register before a boundary can cancel.
    public synchronized void later(Runnable action, long delay) {
        long session = generation;
        encounterLater(() -> {
            if (generation == session && plugin.getStoryArcManager().isArcOne()) {
                action.run();
            }
        }, delay);
    }

    public synchronized void encounterLater(Runnable action, long delay) {
        class Pending implements Runnable {
            BukkitTask task;

            @Override public void run() {
                synchronized (ArcTasks.this) {
                    if (!timers.remove(task)) return;
                }
                action.run();
            }
        }
        Pending pending = new Pending();
        pending.task = plugin.getServer().getScheduler().runTaskLater(plugin, pending, delay);
        timers.add(pending.task);
    }

    public void next(Runnable action) {
        later(action, 1L);
    }

    public synchronized void track(BukkitTask task) {
        timers.removeIf(BukkitTask::isCancelled);
        timers.add(task);
    }

    public void beginTravel(Player player) {
        travelOrigins.putIfAbsent(player, player.getLocation());
    }

    public void protect(Player player) {
        beginTravel(player);
        protectedPlayers.putIfAbsent(player, player.isInvulnerable());
        player.setInvulnerable(true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        restoreTravel(event.getPlayer());
    }

    private void restoreTravel(Player player) {
        Location start = travelOrigins.get(player);
        release(player);
        if (start != null && player.isOnline()) {
            player.teleport(start);
            player.setFallDistance(0);
            player.resetTitle();
        }
    }

    public void release(Player player) {
        travelOrigins.remove(player);
        Boolean previous = protectedPlayers.remove(player);
        if (previous != null) {
            player.setInvulnerable(previous);
            player.setFallDistance(0);
        }
    }

    public void expire(Entity entity, long ticks) {
        debris.add(entity);
        encounterLater(() -> {
            if (debris.remove(entity) && entity.isValid()) entity.remove();
        }, ticks);
    }

    synchronized void stop() {
        generation++;
        timers.forEach(BukkitTask::cancel);
        timers.clear();
        for (Player player : Set.copyOf(travelOrigins.keySet())) restoreTravel(player);
        for (Entity entity : debris) {
            if (entity.isValid()) entity.remove();
        }
        debris.clear();
    }
}
