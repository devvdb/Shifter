package org.spud114.shifter;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.logging.Level;

final class EtherCinematicsAdapter implements CutsceneAdapter {
    private static final String PROVIDER = "EtherCinematics";
    private static final String COMMAND = "ecine";
    private static final String CONFIG = "ethercinematics.";
    private static final int START_LIMIT = 40;
    private static final int EARLY_TOLERANCE = 10;
    private static final int END_GRACE = 100;
    private static final int RESTORED_TICKS = 3;

    private final Shifter plugin;
    private Session active;
    private String lastResult = "IDLE";

    EtherCinematicsAdapter(Shifter plugin) {
        this.plugin = plugin;
    }

    private record TestScene(String id, int ticks) {}

    private TestScene configuredScene() {
        var config = plugin.getConfig();
        if (!config.getBoolean(CONFIG + "enabled", false)) return null;
        if (!config.isString(CONFIG + "test-scene") || !config.isInt(CONFIG + "expected-ticks")) return null;
        String id = config.getString(CONFIG + "test-scene", "");
        int ticks = config.getInt(CONFIG + "expected-ticks", 0);
        if (!id.matches("[A-Za-z0-9_-]{1,64}") || ticks < 20 || ticks > 12000) return null;
        return new TestScene(id, ticks);
    }

    private Plugin lookupProvider() {
        return plugin.getServer().getPluginManager().getPlugin(PROVIDER);
    }

    private Plugin packetEvents() {
        return plugin.getServer().getPluginManager().getPlugin("packetevents");
    }

    private String problem(Plugin provider, Player player) {
        if (provider == null) return "provider missing";
        if (!provider.isEnabled()) return "provider disabled";
        if (!"1.1.0".equals(provider.getDescription().getVersion())) return "untested provider version";
        Plugin packets = packetEvents();
        if (packets == null || !packets.isEnabled()) return "PacketEvents missing or disabled";
        PluginCommand command = plugin.getServer().getPluginCommand(COMMAND);
        if (command == null || command.getPlugin() != provider || !COMMAND.equalsIgnoreCase(command.getName())) {
            return "command missing or owned by another plugin";
        }
        if (!command.testPermissionSilent(player)) return "player lacks command permission";
        return null;
    }

    @Override public String status(Player player) {
        Plugin provider = lookupProvider();
        String problem = problem(provider, player);
        TestScene scene = configuredScene();
        Plugin packets = packetEvents();
        String settings = !plugin.getConfig().getBoolean(CONFIG + "enabled", false) ? "disabled"
                : scene == null ? "invalid test-scene or expected-ticks" : scene.id + " (" + scene.ticks + " ticks)";
        return "EtherCinematics integration: " + settings + "; provider: " + (problem == null ? "command available" : problem)
                + (provider == null ? "" : "; reported version: " + provider.getDescription().getVersion())
                + "; PacketEvents: " + (packets == null ? "missing" : packets.getDescription().getVersion()
                + (packets.isEnabled() ? " enabled" : " disabled"))
                + "; server: " + plugin.getServer().getName();
    }

    @Override public String state(Player player) {
        if (active == null) return "EtherCinematics last result: " + lastResult;
        if (active.player != player) return "EtherCinematics diagnostic in use by another player.";
        return "EtherCinematics " + active.phase + " " + active.scene.id + " " + active.elapsed + "/" + active.scene.ticks
                + " playback ticks, startup=" + active.waited + ", mode=" + player.getGameMode()
                + ", walk speed=" + player.getWalkSpeed() + ", restored ticks=" + active.stable;
    }

    @Override public void play(Player player) {
        if (!player.isOp()) return;
        if (active != null) {
            player.sendMessage("EtherCinematics diagnostic already in use.");
            return;
        }
        TestScene scene = configuredScene();
        if (scene == null) {
            player.sendMessage("EtherCinematics disabled or invalid configuration. Check /shift scene ecine status.");
            return;
        }
        Plugin provider = lookupProvider();
        String problem = problem(provider, player);
        if (problem != null) {
            player.sendMessage("EtherCinematics cannot start: " + problem);
            return;
        }
        if (!player.isOnline() || player.isDead() || player.isInsideVehicle() || player.getWalkSpeed() == 0f
                || player.getGameMode() == GameMode.SPECTATOR || player.getSpectatorTarget() != null
                || plugin.getShiftManager().isShifted(player) || plugin.getWalkerRideManager().isRiding(player)) {
            player.sendMessage("EtherCinematics requires a living, unmounted, unshifted player with movement enabled outside spectator mode.");
            return;
        }
        Session session = new Session(player, provider, scene);
        active = session;
        try {
            boolean dispatched = plugin.getServer().dispatchCommand(player, COMMAND + " play " + scene.id + " @p");
            if (active != session) return;
            if (!dispatched) {
                session.finish("FAILED_START (dispatch rejected)");
                return;
            }
            // Scene loading is asynchronous. A successful dispatch also occurs for missing names.
            session.monitor = plugin.getServer().getScheduler().runTaskTimer(plugin, session::observe, 1L, 1L);
            player.sendMessage(state(player));
        } catch (RuntimeException | LinkageError error) {
            plugin.getLogger().log(Level.SEVERE, "EtherCinematics startup failed", error);
            session.finish("FAILED_START (see server log)");
        }
    }

    @Override public void stop(Player player) {
        if (!player.isOp()) return;
        if (active == null || active.player != player) {
            player.sendMessage("No Shifter camera test owned by you.");
            return;
        }
        active.finish("MONITOR_STOPPED");
    }

    @Override public void cancel() {
        if (active != null) active.finish("CANCELLED");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        // 1.1.0 snapshots the player immediately before the first teleport, after async loading.
        // Observe the origin at that point, not at dispatch. Later scene cuts must not replace it.
        if (active != null && active.phase == Phase.STARTING && active.player == event.getPlayer()
                && event.getCause() == PlayerTeleportEvent.TeleportCause.PLUGIN
                && active.player.getGameMode() == active.originalMode) {
            active.origin = event.getFrom().clone();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (active != null && active.player == event.getPlayer()) active.finish("INTERRUPTED (quit)");
    }

    @EventHandler public void onDisable(PluginDisableEvent event) {
        if (active != null && (active.provider == event.getPlugin() || active.packets == event.getPlugin())) {
            active.finish("INTERRUPTED (dependency disabled)");
        }
    }

    private enum Phase { STARTING, PLAYING, RESTORING }

    private final class Session {
        final Player player;
        final Plugin provider;
        final Plugin packets = packetEvents();
        final TestScene scene;
        final GameMode originalMode;
        final float originalSpeed;
        final boolean wasFlying;
        Location origin;
        Phase phase = Phase.STARTING;
        BukkitTask monitor;
        int waited;
        int elapsed;
        int stable;

        Session(Player player, Plugin provider, TestScene scene) {
            this.player = player;
            this.provider = provider;
            this.scene = scene;
            originalMode = player.getGameMode();
            originalSpeed = player.getWalkSpeed();
            wasFlying = player.isFlying();
        }

        boolean watching() {
            return player.getGameMode() == GameMode.SPECTATOR && player.getWalkSpeed() == 0f
                    && player.getSpectatorTarget() == null;
        }

        boolean restored() {
            return player.getGameMode() == originalMode && player.getWalkSpeed() == originalSpeed
                    && (originalMode != GameMode.CREATIVE || player.isFlying() == wasFlying)
                    && player.getSpectatorTarget() == null && player.getWorld() == origin.getWorld()
                    && player.getLocation().distanceSquared(origin) <= 1.0;
        }

        void observe() {
            if (active != this) return;
            try {
                tick();
            } catch (RuntimeException | LinkageError error) {
                plugin.getLogger().log(Level.SEVERE, "EtherCinematics observation failed", error);
                finish("INTERRUPTED (observation error)");
            }
        }

        void tick() {
            if (!player.isOnline() || player.isDead() || provider != lookupProvider() || !provider.isEnabled()
                    || packets != packetEvents() || !packets.isEnabled()) {
                finish("INTERRUPTED (player or dependency unavailable)");
                return;
            }
            if (phase == Phase.STARTING) {
                waited++;
                if (origin != null && watching()) {
                    phase = Phase.PLAYING;
                } else if (player.getGameMode() != originalMode || player.getWalkSpeed() != originalSpeed
                        || player.getSpectatorTarget() != null) {
                    finish("FAILED_START (unexpected player state)");
                } else if (waited >= START_LIMIT) {
                    finish("FAILED_START (no playback observed)");
                } else {
                    // Preparation teleports and switches mode in one synchronous call.
                    origin = null;
                }
                return;
            }
            elapsed++;
            if (elapsed >= scene.ticks + END_GRACE) {
                finish("TIMEOUT");
            } else if (phase == Phase.PLAYING && watching()) {
                // A cut may teleport to another world without ending playback.
                return;
            } else if (player.getSpectatorTarget() != null || elapsed < scene.ticks - EARLY_TOLERANCE
                    || (phase == Phase.RESTORING && watching())) {
                finish("INTERRUPTED (early release or changed camera)");
            } else {
                phase = Phase.RESTORING;
                stable = restored() ? stable + 1 : 0;
                if (stable >= RESTORED_TICKS) finish("COMPLETED (observed)");
            }
        }

        void finish(String result) {
            if (active != this) return;
            active = null;
            if (monitor != null) monitor.cancel();
            // No session handle exists. Native stop prioritizes recording over playback.
            lastResult = result + " " + scene.id + " after " + elapsed + " playback ticks";
            if (player.isOnline()) {
                player.sendMessage("EtherCinematics " + lastResult);
                if (!result.startsWith("COMPLETED")) {
                    player.sendMessage("Monitoring ended. Playback may continue or start late. "
                            + "Only use /ecine stop if you are watching your test and not recording.");
                }
            }
        }
    }
}
