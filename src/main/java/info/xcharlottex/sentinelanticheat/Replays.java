package info.xcharlottex.sentinelanticheat;

import com.google.gson.Gson;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/** Records the last 30 seconds of every player, and saves a replay whenever someone is flagged. */
final class Replays implements Listener {

    static final long KEEP_MILLIS = 30_000;
    private static final long CAPTURE_COOLDOWN = 20_000;
    private static final double NEARBY = 48;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneId.systemDefault());
    static final String EXTENSION = ".replay.gz";

    /** One tick of a player. flags: 1 sneaking, 2 sprinting, 4 swimming, 8 gliding, 16 on the ground. */
    record Frame(long t, double x, double y, double z, float yaw, float pitch, int flags) {
    }

    /** Something that happened: hit, break, place, detect or flag. The position is where it happened. */
    record Mark(long t, UUID actor, String kind, String text, double x, double y, double z) {
    }

    /** A player or mob in the replay. type is the mob's entity type, or null for players. */
    record Actor(UUID id, String name, boolean suspect, List<Frame> frames, String type) {
    }

    record Replay(String id, UUID player, String name, String check, String details, String world,
                  long start, long end, List<Actor> actors, List<Mark> marks) {

        Actor suspect() {
            return actors.stream().filter(Actor::suspect).findFirst().orElse(actors.get(0));
        }
    }

    /** A saved replay, read from its file name so the list loads quickly. */
    record Entry(String id, String name, String check, long time, File file) {
    }

    private static final class Track {
        final Deque<Frame> frames = new ArrayDeque<>();
        final Deque<Mark> marks = new ArrayDeque<>();
        String world;
        String type;
        String name;
    }

    private final SentinelAnticheat plugin;
    private final Gson gson = new Gson();
    private final Map<UUID, Track> tracks = new HashMap<>();
    private final Map<UUID, Long> lastCapture = new HashMap<>();
    // mobs someone hit recently, recorded so replays show what was being attacked
    private final Map<UUID, Long> watched = new HashMap<>();
    private final File folder;

    Replays(SentinelAnticheat plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "replays");
    }

    void start() {
        folder.mkdirs();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, this::cleanUp);
    }

    private void tick() {
        if (!plugin.settings().replays().enabled()) return;
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            Track track = tracks.computeIfAbsent(player.getUniqueId(), id -> new Track());
            Location at = player.getLocation();
            String world = at.getWorld().getName();
            if (!world.equals(track.world)) {
                track.frames.clear();
                track.marks.clear();
                track.world = world;
            }
            int flags = (player.isSneaking() ? 1 : 0) | (player.isSprinting() ? 2 : 0) | (player.isSwimming() ? 4 : 0)
                    | (player.isGliding() ? 8 : 0) | (Surroundings.onGround(player) ? 16 : 0);
            track.frames.addLast(new Frame(now, at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch(), flags));
            trim(track, now);
        }
        var it = watched.entrySet().iterator();
        while (it.hasNext()) {
            var entry = it.next();
            Track track = tracks.get(entry.getKey());
            if (now > entry.getValue()) {
                it.remove();
                tracks.remove(entry.getKey());
                continue;
            }
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity == null || entity.isDead() || track == null) continue;
            Location at = entity.getLocation();
            track.frames.addLast(new Frame(now, at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch(), 0));
            trim(track, now);
        }
    }

    private static void trim(Track track, long now) {
        while (!track.frames.isEmpty() && now - track.frames.peekFirst().t() > KEEP_MILLIS) track.frames.removeFirst();
        while (!track.marks.isEmpty() && now - track.marks.peekFirst().t() > KEEP_MILLIS) track.marks.removeFirst();
    }

    private void mark(Player player, String kind, String text, Location at) {
        if (!plugin.settings().replays().enabled()) return;
        Track track = tracks.get(player.getUniqueId());
        if (track == null) return;
        track.marks.addLast(new Mark(System.currentTimeMillis(), player.getUniqueId(), kind, text, at.getX(), at.getY(), at.getZ()));
    }

    /** Called on every detection, so replays show when each one happened. */
    void detected(Player player, Check check, String details, boolean flag) {
        mark(player, flag ? "flag" : "detect", check.label + ": " + details, player.getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player player)) return;
        Entity target = event.getEntity();
        if (!(target instanceof Player)) watch(target);
        double distance = player.getEyeLocation().distance(target.getLocation().add(0, target.getHeight() / 2, 0));
        mark(player, "hit", String.format(Locale.ROOT, "hit %s from %.1f blocks", target.getName(), distance),
                target.getLocation().add(0, target.getHeight() / 2, 0));
    }

    private void watch(Entity target) {
        if (!plugin.settings().replays().enabled()) return;
        watched.put(target.getUniqueId(), System.currentTimeMillis() + KEEP_MILLIS);
        Track track = tracks.computeIfAbsent(target.getUniqueId(), id -> new Track());
        track.type = target.getType().name();
        track.name = target.getName();
        track.world = target.getWorld().getName();
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSwing(org.bukkit.event.player.PlayerAnimationEvent event) {
        if (event.getAnimationType() != org.bukkit.event.player.PlayerAnimationType.ARM_SWING) return;
        mark(event.getPlayer(), "swing", "", event.getPlayer().getLocation());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        mark(event.getPlayer(), "break", "broke " + nice(block.getType().name()), block.getLocation().add(0.5, 0.5, 0.5));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Block block = event.getBlockPlaced();
        mark(event.getPlayer(), "place", "placed " + nice(block.getType().name()), block.getLocation().add(0.5, 0.5, 0.5));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        tracks.remove(event.getPlayer().getUniqueId());
    }

    private static String nice(String material) {
        return material.toLowerCase(Locale.ROOT).replace('_', ' ');
    }

    // ---- capturing ----

    /** The last 30 seconds of this player and everyone near them, without saving it. */
    Replay snapshot(Player player, String check, String details) {
        Track own = tracks.get(player.getUniqueId());
        if (own == null || own.frames.isEmpty()) return null;
        long start = own.frames.peekFirst().t();
        long end = own.frames.peekLast().t();
        List<Actor> actors = new ArrayList<>();
        List<Mark> marks = new ArrayList<>(own.marks);
        actors.add(new Actor(player.getUniqueId(), player.getName(), true, new ArrayList<>(own.frames), null));
        for (Player other : player.getWorld().getPlayers()) {
            if (other == player || other.getLocation().distanceSquared(player.getLocation()) > NEARBY * NEARBY) continue;
            Track track = tracks.get(other.getUniqueId());
            if (track == null) continue;
            List<Frame> frames = track.frames.stream().filter(f -> f.t() >= start && f.t() <= end).toList();
            if (frames.isEmpty()) continue;
            actors.add(new Actor(other.getUniqueId(), other.getName(), false, new ArrayList<>(frames), null));
            track.marks.stream().filter(m -> m.t() >= start && (m.kind().equals("hit") || m.kind().equals("swing"))).forEach(marks::add);
        }
        for (UUID mob : watched.keySet()) {
            Track track = tracks.get(mob);
            if (track == null || !player.getWorld().getName().equals(track.world)) continue;
            List<Frame> frames = track.frames.stream().filter(f -> f.t() >= start && f.t() <= end).toList();
            if (frames.isEmpty()) continue;
            Frame last = frames.get(frames.size() - 1);
            if (player.getLocation().distanceSquared(new Location(player.getWorld(), last.x(), last.y(), last.z())) > NEARBY * NEARBY) continue;
            actors.add(new Actor(mob, track.name, false, new ArrayList<>(frames), track.type));
        }
        marks.sort(Comparator.comparingLong(Mark::t));
        String id = FILE_TIME.format(Instant.ofEpochMilli(end)) + "~" + player.getName() + "~" + check.replace(' ', '_');
        return new Replay(id, player.getUniqueId(), player.getName(), check, details, player.getWorld().getName(),
                start, end, actors, marks);
    }

    /** Saves a replay when a player is flagged, at most once every 20 seconds per player. */
    void capture(Player player, Check check, String details) {
        if (!plugin.settings().replays().enabled()) return;
        long now = System.currentTimeMillis();
        Long last = lastCapture.get(player.getUniqueId());
        if (last != null && now - last < CAPTURE_COOLDOWN) return;
        Replay replay = snapshot(player, check.label, details);
        if (replay == null) return;
        lastCapture.put(player.getUniqueId(), now);
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            save(replay);
            cleanUp();
        });
    }

    // ---- files ----

    private void save(Replay replay) {
        folder.mkdirs();
        File file = new File(folder, replay.id() + EXTENSION);
        try (Writer out = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(file.toPath())), StandardCharsets.UTF_8)) {
            gson.toJson(replay, out);
        } catch (IOException e) {
            plugin.getLogger().warning("Couldn't save a replay: " + e.getMessage());
        }
    }

    Replay load(Entry entry) {
        try (Reader in = new InputStreamReader(new GZIPInputStream(Files.newInputStream(entry.file().toPath())), StandardCharsets.UTF_8)) {
            return gson.fromJson(in, Replay.class);
        } catch (IOException | RuntimeException e) {
            plugin.getLogger().warning("Couldn't open replay " + entry.id() + ": " + e.getMessage());
            return null;
        }
    }

    /** Saved replays, newest first. Pass a name to only get that player's. */
    List<Entry> list(String name) {
        File[] files = folder.listFiles((dir, file) -> file.endsWith(EXTENSION));
        if (files == null) return List.of();
        List<Entry> entries = new ArrayList<>();
        for (File file : files) {
            Entry entry = entry(file);
            if (entry != null && (name == null || entry.name().equalsIgnoreCase(name))) entries.add(entry);
        }
        entries.sort(Comparator.comparingLong(Entry::time).reversed());
        return entries;
    }

    static Entry entry(File file) {
        String id = file.getName().substring(0, file.getName().length() - EXTENSION.length());
        String[] parts = id.split("~");
        if (parts.length != 3) return null;
        try {
            long time = java.time.LocalDateTime.parse(parts[0], FILE_TIME).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            return new Entry(id, parts[1], parts[2].replace('_', ' '), time, file);
        } catch (RuntimeException e) {
            return null;
        }
    }

    boolean delete(Entry entry) {
        return entry.file().delete();
    }

    /** Deletes replays older than the set number of days, and the oldest once there are too many. */
    private void cleanUp() {
        Settings.ReplayOptions options = plugin.settings().replays();
        List<Entry> entries = list(null);
        long cutoff = System.currentTimeMillis() - options.keepDays() * 24L * 60 * 60 * 1000;
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            if (i >= options.maxFiles() || entry.time() < cutoff) entry.file().delete();
        }
    }
}
