package org.spud114.shifter;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Arc 2.1C: one-player, main-thread camera experiment. Not a story director. */
public final class CinematicCameraPrototype implements Listener {
    private static final String ROOT = "cinematic-prototype.";
    private final Shifter plugin;
    private StoryDirector director;
    public StoryDirector director() {
        if (director == null) director = new StoryDirector(plugin, this);
        return director;
    }
    boolean legacyRunning() { return session != null; }

    private Session session;
    // OP-only particle previews are private to the requesting player.
    private final Map<UUID, BukkitTask> previews = new HashMap<>();
    private final Map<UUID, Snapshot> pendingRecovery = new HashMap<>();
    private String lastState = "IDLE";

    CinematicCameraPrototype(Shifter plugin) { this.plugin = plugin; }

    String state() {
        return session == null ? lastState
                : "PLAYING tick=" + session.tick + "/" + session.duration + ", target=" + session.targetName;
    }

    void play(Player player) { play(player, null); }

    void listScenes(Player player) {
        if (!player.isOp()) return;
        org.bukkit.configuration.ConfigurationSection section =
                plugin.getConfig().getConfigurationSection(ROOT + "scenes");
        if (section == null || section.getKeys(false).isEmpty()) {
            player.sendMessage("§7No named cutscenes configured. Original prototype is still available.");
            return;
        }
        player.sendMessage("§bNamed cutscenes: " + String.join(", ", section.getKeys(false)));
    }

    void play(Player player, String sceneId) {
        if (director != null && director.cameraActive()) {
            player.sendMessage("§cAn authored cinematic is running.");
            return;
        }
        if (!player.isOp()) return;
        if (!plugin.getConfig().getBoolean(ROOT + "enabled", false)) {
            player.sendMessage("Â§cCamera prototype disabled. Enable cinematic-prototype.enabled in test config.");
            return;
        }
        if (session != null || !player.isOnline() || player.isDead()
                || player.getGameMode() == GameMode.SPECTATOR || player.getSpectatorTarget() != null
                || player.isInsideVehicle() || plugin.getShiftManager().isShifted(player)
                || plugin.getWalkerRideManager().isRiding(player)) {
            player.sendMessage("Â§cCamera unavailable: another session or incompatible player state.");
            return;
        }
        String prefix;
        try {
            prefix = scenePrefix(sceneId);
        } catch (IllegalArgumentException ex) {
            player.sendMessage("§c" + ex.getMessage());
            return;
        }
        int duration = plugin.getConfig().getInt(prefix + "duration-ticks", 120);
        if (duration < 40 || duration > 12000) {
            player.sendMessage("Â§cCamera duration must be between 40 and 12000 ticks.");
            return;
        }
        Snapshot before = new Snapshot(player);
        try {
            List<CameraPath.Pose> keys = readKeyframes(prefix, sceneId != null);
            List<CameraEvent> events = readEvents(prefix, duration);
            Session next = new Session(player, before, keys, duration, sceneId, prefix, events);
            session = next;
            next.begin();
            lastState = "PLAYING";
        } catch (RuntimeException error) {
            plugin.getLogger().warning("Camera prototype start failed: " + error);
            if (session != null) finish("FAILED_START");
            else before.restore(player);
            player.sendMessage("Â§cCamera prototype failed to start; see server log.");
        }
    }

    private String scenePrefix(String sceneId) {
        if (sceneId == null) return ROOT;
        if (!sceneId.matches("[a-z0-9_-]{1,40}"))
            throw new IllegalArgumentException("Scene id must contain only lowercase letters, digits, _ or -.");
        String prefix = ROOT + "scenes." + sceneId + ".";
        if (!plugin.getConfig().isConfigurationSection(ROOT + "scenes." + sceneId))
            throw new IllegalArgumentException("Unknown camera scene: " + sceneId);
        return prefix;
    }

    private List<CameraPath.Pose> readKeyframes(String prefix, boolean required) {
        double[][] defaults = {{0, 3, 0, 0, 0}, {4, 6, 8, -35, 12}, {-4, 8, 16, 25, 20}};
        List<CameraPath.Pose> keys = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            String path = prefix + "keyframes." + i + ".";
            if (required) {
                for (String property : List.of("x", "y", "z", "yaw", "pitch")) {
                    if (!(plugin.getConfig().get(path + property) instanceof Number))
                        throw new IllegalArgumentException("Scene keyframe " + i + " missing number " + property);
                }
            }
            double x = plugin.getConfig().getDouble(path + "x", defaults[i][0]);
            double y = plugin.getConfig().getDouble(path + "y", defaults[i][1]);
            double z = plugin.getConfig().getDouble(path + "z", defaults[i][2]);
            double yaw = plugin.getConfig().getDouble(path + "yaw", defaults[i][3]);
            double pitch = plugin.getConfig().getDouble(path + "pitch", defaults[i][4]);
            if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z)
                    || Math.abs(x)>64 || Math.abs(y)>64 || Math.abs(z)>64
                    || !Double.isFinite(yaw) || !Double.isFinite(pitch)
                    || pitch < -90 || pitch > 90) throw new IllegalArgumentException("bad keyframe " + i);
            keys.add(new CameraPath.Pose(x,y,z,(float)yaw,(float)pitch));
        }
        return keys;
    }

    /** Event data is validated before spectator mode begins. Events are viewer-only. */
    private List<CameraEvent> readEvents(String prefix, int duration) {
        List<CameraEvent> result = new ArrayList<>();
        List<Map<?, ?>> configured = plugin.getConfig().getMapList(prefix + "events");
        if (configured.size() > 128) throw new IllegalArgumentException("Too many cinematic events");
        for (int i = 0; i < configured.size(); i++) {
            Map<?, ?> data = configured.get(i);
            Object tickValue = data.get("tick");
            if (!(tickValue instanceof Number number) || number.doubleValue() != number.intValue()
                    || number.intValue() < 0 || number.intValue() > duration)
                throw new IllegalArgumentException("Invalid event tick at index " + i);
            int tick = number.intValue();
            String type = String.valueOf(data.get("type")).toLowerCase(java.util.Locale.ROOT);
            String text = String.valueOf(data.containsKey("text") ? data.get("text") : "");
            String subtitle = String.valueOf(data.containsKey("subtitle") ? data.get("subtitle") : "");
            if (text.length() > 160 || subtitle.length() > 160)
                throw new IllegalArgumentException("Event title too long at index " + i);
            String value = String.valueOf(data.containsKey("value") ? data.get("value") : "");
            if (value.isBlank() && prefix.equals(ROOT)) {
                if (type.equals("sound")) value = "BLOCK_NOTE_BLOCK_CHIME";
                if (type.equals("particle")) value = "END_ROD";
            }
            if (type.equals("title") && prefix.equals(ROOT) && text.isBlank() && subtitle.isBlank()) {
                text = "&bLUNAR SIGNAL"; subtitle = "&7Something is watching";
            }
            switch (type) {
                case "title" -> result.add(new CameraEvent(tick, type, text, subtitle, null, null, 0));
                case "sound" -> {
                    Sound sound;
                    try { sound = Sound.valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
                    catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Unknown sound: " + value); }
                    result.add(new CameraEvent(tick, type, "", "", sound, null, 0));
                }
                case "particle" -> {
                    Particle particle;
                    try { particle = Particle.valueOf(value.toUpperCase(java.util.Locale.ROOT)); }
                    catch (IllegalArgumentException ex) { throw new IllegalArgumentException("Unknown particle: " + value); }
                    // These particles need no extra data or world changes.
                    if (!List.of(Particle.END_ROD, Particle.FLAME, Particle.CLOUD,
                            Particle.PORTAL, Particle.EXPLOSION).contains(particle))
                        throw new IllegalArgumentException("Unsupported preview particle: " + value);
                    Object countValue = data.get("count");
                    int count = countValue instanceof Number n ? n.intValue() : 20;
                    if (count < 1 || count > 100)
                        throw new IllegalArgumentException("Particle count must be 1..100");
                    result.add(new CameraEvent(tick, type, "", "", null, particle, count));
                }
                default -> throw new IllegalArgumentException("Unknown event type: " + type);
            }
        }
        return List.copyOf(result);
    }

    private record CameraEvent(int tick, String type, String text, String subtitle,
                               Sound sound, Particle particle, int count) {}

    /** Preview the camera path relative to the player's current location and yaw. */
    void preview(Player player) { preview(player, null); }

    void preview(Player player, String sceneId) {
        if (!player.isOp()) return;
        if (!plugin.getConfig().getBoolean(ROOT + "enabled", false)) {
            player.sendMessage("§cCamera prototype disabled in test config.");
            return;
        }
        if (session != null && session.player == player) {
            player.sendMessage("§cStop camera playback before previewing.");
            return;
        }
        hidePreview(player, false);
        final List<CameraPath.Pose> keys;
        try {
            keys = readKeyframes(scenePrefix(sceneId), sceneId != null);
        } catch (RuntimeException ex) {
            player.sendMessage("§cInvalid preview keyframes: " + ex.getMessage());
            return;
        }
        final Location origin = player.getLocation().clone();
        final UUID id = player.getUniqueId();
        final int[] pulses = {0};
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || player.isDead() || pulses[0]++ >= 240) {
                hidePreview(player, false); // Automatically end after two minutes.
                return;
            }
            drawPreview(player, origin, keys);
        }, 0L, 10L);
        previews.put(id, task);
        player.sendMessage("§bCamera preview visible to you for up to 2 minutes. /shift scene camera hide");
        for (int i = 0; i < keys.size(); i++) {
            CameraPath.Pose p = keys.get(i);
            player.sendMessage("§7Key " + (i + 1) + " offset: "
                    + String.format(java.util.Locale.ROOT, "%.1f, %.1f, %.1f", p.x(), p.y(), p.z()));
        }
    }

    void hide(Player player) {
        if (!player.isOp()) return;
        hidePreview(player, true);
    }

    private void hidePreview(Player player, boolean notify) {
        BukkitTask task = previews.remove(player.getUniqueId());
        if (task != null) task.cancel();
        if (notify) player.sendMessage(task == null ? "§7No preview active." : "§7Camera preview hidden.");
    }

    private void drawPreview(Player viewer, Location origin, List<CameraPath.Pose> keys) {
        // Use the same CameraPath.sample() as playback: visualization follows the real curve.
        for (int i = 0; i <= 60; i++) {
            double t = i / 60.0;
            CameraPath.Pose pose = CameraPath.sample(keys.get(0), keys.get(1), keys.get(2), t);
            Location point = origin.clone().add(pose.x(), pose.y(), pose.z());
            viewer.spawnParticle(Particle.END_ROD, point, 1, 0, 0, 0, 0);
            if (i % 10 == 0) {
                // Blue tick marks show progression along the path.
                viewer.spawnParticle(Particle.DUST, point, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.AQUA, 1.4f));
            }
        }
        for (CameraPath.Pose pose : keys) {
            Location point = origin.clone().add(pose.x(), pose.y(), pose.z());
            viewer.spawnParticle(Particle.DUST, point, 4, 0.12, 0.12, 0.12, 0,
                    new Particle.DustOptions(Color.RED, 1.8f));
            // Facing direction uses yaw relative to the playback start, as playback does.
            Location facing = point.clone();
            facing.setYaw(origin.getYaw() + pose.yaw());
            facing.setPitch(pose.pitch());
            org.bukkit.util.Vector direction = facing.getDirection();
            for (int i = 1; i <= 5; i++) {
                Location ray = point.clone().add(direction.clone().multiply(i * 0.4));
                viewer.spawnParticle(Particle.DUST, ray, 1, 0, 0, 0, 0,
                        new Particle.DustOptions(Color.BLUE, 1.1f));
            }
        }
    }

    void stop(Player caller) {
        if (!caller.isOp()) return;
        if (session == null || session.player != caller) {
            caller.sendMessage("Â§eNo camera prototype owned by you.");
            return;
        }
        finish("STOPPED");
    }

    public void cancel() {
        if (director != null) director.cancel();
        for (BukkitTask task : previews.values()) task.cancel();
        previews.clear();
        finish("CANCELLED");
    }

    private void finish(String reason) {
        Session ended = session;
        if (ended == null) return;
        session = null;
        lastState = reason + " at tick " + ended.tick;
        if (ended.task != null) ended.task.cancel();
        // Restore the spectator target before removing the camera; never touch an unrelated target.
        Player player = ended.player;
        if (player.isOnline() && player.getSpectatorTarget() == ended.camera) {
            player.setSpectatorTarget(null);
        }
        if (ended.camera != null && ended.camera.isValid()) ended.camera.remove();
        pendingRecovery.put(player.getUniqueId(), ended.snapshot);
        if (player.isOnline()) {
            ended.snapshot.restore(player);
            pendingRecovery.remove(player.getUniqueId());
            player.sendMessage("Â§7Shifter camera: " + lastState);
        }
    }

    @EventHandler public void onQuit(PlayerQuitEvent event) {
        hidePreview(event.getPlayer(), false);
        if (session != null && session.player == event.getPlayer()) finish("QUIT");
    }
    @EventHandler public void onDeath(PlayerDeathEvent event) {
        hidePreview(event.getEntity(), false);
        if (session != null && session.player == event.getEntity()) finish("DEATH");
    }
    @EventHandler public void onJoin(PlayerJoinEvent event) {
        Snapshot snapshot = pendingRecovery.remove(event.getPlayer().getUniqueId());
        if (snapshot != null) Bukkit.getScheduler().runTask(plugin, () -> {
            if (event.getPlayer().isOnline()) snapshot.restore(event.getPlayer());
        });
    }

    private final class Session {
        final Player player;
        final Snapshot snapshot;
        final List<CameraPath.Pose> keys;
        final int duration;
        final String targetName;
        final UUID targetUuid;
        final Set<Integer> fired = new HashSet<>();
        final List<CameraEvent> events;
        final String sceneId;
        Entity camera;
        BukkitTask task;
        int tick;
        float smoothYaw, smoothPitch;
        // Experimental cadence: 1 preserves Arc 2.1F, 2 batches entity teleports
        // so the display entity has two ticks to interpolate each movement.
        final int rotationUpdateTicks = Math.max(1, Math.min(2,
                plugin.getConfig().getInt(ROOT + "rotation-update-ticks", 1)));

        Session(Player player, Snapshot snapshot, List<CameraPath.Pose> keys, int duration,
                String sceneId, String prefix, List<CameraEvent> events) {
            this.player=player; this.snapshot=snapshot; this.keys=keys; this.duration=duration;
            this.sceneId=sceneId == null ? "prototype" : sceneId;
            this.events=events;
            this.targetName=plugin.getConfig().getString(prefix+"target-player", "");
            UUID parsed = null;
            try {
                String raw = plugin.getConfig().getString(prefix+"target-uuid", "");
                if (!raw.isBlank()) parsed=UUID.fromString(raw);
            } catch (IllegalArgumentException ignored) {}
            this.targetUuid=parsed;
        }

        void begin() {
            Location loc = position(0);
            if (!loc.getChunk().isLoaded()) throw new IllegalStateException("camera chunk not loaded");
            // Choose the camera entity without changing path/timeline playback or cleanup.
            // The legacy ArmorStand remains available for A/B comparison and rollback.
            String backend = plugin.getConfig().getString(ROOT + "camera-backend", "armor_stand");
            if ("item_display".equalsIgnoreCase(backend)) {
                camera = loc.getWorld().spawn(loc, ItemDisplay.class, display -> {
                    // An empty ItemDisplay has no visible item model.
                    display.setPersistent(false);
                    display.setInvulnerable(true);
                    display.setSilent(true);
                    display.setGravity(false);
                    // The client interpolates the camera entity between tick teleports.
                    display.setTeleportDuration(rotationUpdateTicks);
                });
            } else if ("armor_stand".equalsIgnoreCase(backend)) {
                camera = loc.getWorld().spawn(loc, ArmorStand.class, stand -> {
                    stand.setInvisible(true);
                    stand.setMarker(true);
                    stand.setGravity(false);
                    stand.setSilent(true);
                    stand.setInvulnerable(true);
                    stand.setPersistent(false);
                });
            } else {
                throw new IllegalArgumentException("Unsupported cinematic camera-backend: " + backend);
            }
            player.setGameMode(GameMode.SPECTATOR);
            player.setSpectatorTarget(camera);
            smoothYaw=loc.getYaw(); smoothPitch=loc.getPitch();
            task=Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (session != this) return;
                if (!player.isOnline() || player.isDead() || !camera.isValid()
                        || player.getGameMode()!=GameMode.SPECTATOR
                        || player.getSpectatorTarget()!=camera) { finish("INTERRUPTED"); return; }
                try {
                    // Keep timed events and cutscene progression at 20 TPS.
                    // In experimental 2-tick mode, only teleport the camera at
                    // cadence boundaries and look ahead by that cadence to provide
                    // the client a destination for the intervening rendered frames.
                    if (!(camera instanceof ItemDisplay) || rotationUpdateTicks == 1
                            || tick % rotationUpdateTicks == 0) {
                        double cameraTick = (camera instanceof ItemDisplay && rotationUpdateTicks > 1)
                                ? Math.min(duration, tick + rotationUpdateTicks) : tick;
                        camera.teleport(position(cameraTick / duration));
                    }
                    fireEvents();
                    if (++tick>duration) finish("COMPLETED");
                } catch (RuntimeException e) {
                    plugin.getLogger().warning("Camera tick failed: " + e);
                    finish("ERROR");
                }
            }, 1L, 1L);
        }

        Location position(double progress) {
            CameraPath.Pose p=CameraPath.sample(keys.get(0),keys.get(1),keys.get(2),progress);
            Location start=snapshot.location;
            Location loc=start.clone().add(p.x(),p.y(),p.z());
            float yaw=(float)(start.getYaw()+p.yaw());
            float pitch=p.pitch();
            Entity target=targetUuid==null
                    ? (targetName.isBlank()?null:Bukkit.getPlayerExact(targetName))
                    : Bukkit.getEntity(targetUuid);
            if (target!=null && target.isValid() && target.getWorld()==loc.getWorld()) {
                Location eye=target instanceof Player targetPlayer ? targetPlayer.getEyeLocation() : target.getLocation();
                float[] look=CameraPath.lookAt(loc.getX(),loc.getY(),loc.getZ(),eye.getX(),eye.getY(),eye.getZ());
                yaw=(float)CameraPath.angle(smoothYaw,look[0],0.3);
                pitch=smoothPitch+(look[1]-smoothPitch)*0.3f;
            }
            smoothYaw=yaw; smoothPitch=pitch;
            loc.setYaw(yaw); loc.setPitch(pitch);
            return loc;
        }

        void fireEvents() {
            for (int i = 0; i < events.size(); i++) {
                CameraEvent event = events.get(i);
                if (event.tick() != tick || !fired.add(i)) continue;
                switch (event.type()) {
                    case "sound" -> player.playSound(camera.getLocation(), event.sound(), 1f, 1f);
                    case "particle" -> player.spawnParticle(event.particle(), camera.getLocation(),
                            event.count(), 0.5, 0.5, 0.5, 0.01);
                    case "title" -> player.sendTitle(
                            ChatColor.translateAlternateColorCodes('&', event.text()),
                            ChatColor.translateAlternateColorCodes('&', event.subtitle()), 5, 30, 10);
                    default -> throw new IllegalStateException("Unexpected camera event: " + event.type());
                }
            }
        }
    }

    private static final class Snapshot {
        final Location location;
        final GameMode mode;
        final float walkSpeed, flySpeed;
        final boolean allowFlight, flying, gravity, invulnerable;
        Snapshot(Player player) {
            location=player.getLocation().clone(); mode=player.getGameMode();
            walkSpeed=player.getWalkSpeed(); flySpeed=player.getFlySpeed();
            allowFlight=player.getAllowFlight(); flying=player.isFlying();
            gravity=player.hasGravity(); invulnerable=player.isInvulnerable();
        }
        void restore(Player player) {
            player.setSpectatorTarget(null);
            player.setGameMode(mode);
            player.setWalkSpeed(walkSpeed); player.setFlySpeed(flySpeed);
            player.setAllowFlight(allowFlight);
            player.setFlying(allowFlight && flying);
            player.setGravity(gravity); player.setInvulnerable(invulnerable);
            if (location.getWorld()!=null) player.teleport(location);
            player.setFallDistance(0f);
        }
    }
}

