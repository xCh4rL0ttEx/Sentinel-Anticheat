package info.xcharlottex.sentinelanticheat;

import io.netty.channel.Channel;
import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelHandlerContext;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.BoundingBox;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Lag compensation: times ping packets so the checks know each player's real delay. */
final class Lag implements Listener {

    // our ping ids, picked so they don't clash with other plugins
    private static final int ID_BASE = 0x5EAC0000;
    private static final int ID_MASK = 0xFFFF;
    private static final String HANDLER = "sentinel_ac_lag";
    private static final long PING_EVERY_TICKS = 5;
    private static final long HISTORY_MILLIS = 1500;
    private static final long SETTLE_MILLIS = 750;
    private static final long STALL_MILLIS = 1000;
    private static final long RECOVER_MILLIS = 1000;
    // a cheat could stop answering to dodge the checks, so these are capped
    private static final long MAX_PENDING_MILLIS = 4000;
    private static final long MAX_STALL_MILLIS = 3000;

    /** One player's connection. Pongs arrive on the network thread, so everything here is thread safe. */
    static final class Link {
        final Map<Integer, Long> waiting = new ConcurrentHashMap<>();
        volatile long rtt = -1;
        volatile long smoothed = -1;
        volatile int changeId;
        volatile boolean changeSent;
        volatile boolean changePending;
        volatile long changeAt;
        volatile long settledAt;
        volatile long stallStartedAt;
        volatile long stallEndedAt;
        volatile boolean stalled;
        volatile boolean answered;
        Channel channel;
    }

    // loaded when first needed, the effect list only exists on a running server
    private static final class Effects {
        static final java.util.Set<PotionEffectType> MOVEMENT = java.util.Set.of(
                PotionEffectType.SPEED, PotionEffectType.SLOWNESS, PotionEffectType.JUMP_BOOST, PotionEffectType.LEVITATION,
                PotionEffectType.SLOW_FALLING, PotionEffectType.DOLPHINS_GRACE);
    }

    record Spot(long time, BoundingBox box) {
    }

    private final SentinelAnticheat plugin;
    private final Map<UUID, Link> links = new ConcurrentHashMap<>();
    private final Map<UUID, Deque<Spot>> history = new HashMap<>();
    private int counter;
    private boolean packets;

    // found once, the first time a player joins
    private Method getHandle;
    private Field listenerField;
    private Method send;
    private Constructor<?> pingPacket;
    private Field connectionField;
    private Field channelField;
    private boolean lookedUp;

    Lag(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        for (Player player : Bukkit.getOnlinePlayers()) join(player);
    }

    void stop() {
        for (Player player : Bukkit.getOnlinePlayers()) leave(player.getUniqueId());
    }

    boolean usingPackets() {
        return packets;
    }

    // ---- what the checks ask ----

    /** The player's delay in milliseconds, measured if we can, Minecraft's number if not. */
    long ping(Player player) {
        Link link = links.get(player.getUniqueId());
        if (live(link) && link.smoothed >= 0) return link.smoothed;
        return Math.max(0, player.getPing());
    }

    /** Whether this player answers our pings. Players who never do get estimates instead. */
    private boolean live(Link link) {
        return packets && link != null && link.answered;
    }

    /** True while the player's game is still catching up with knockback, a teleport or an effect change. */
    boolean settling(Player player) {
        Link link = links.get(player.getUniqueId());
        if (link == null) return false;
        long now = System.currentTimeMillis();
        boolean pending = link.changePending && now - link.changeAt < MAX_PENDING_MILLIS;
        return pending || now < link.settledAt;
    }

    /** True from knockback being sent until the player's game says it has it. Capped, and false without pings. */
    boolean waiting(Player player) {
        Link link = links.get(player.getUniqueId());
        if (!live(link)) return false;
        return link.changePending && System.currentTimeMillis() - link.changeAt < MAX_PENDING_MILLIS;
    }

    /** True while the player's connection has frozen, and for a moment after it catches up. */
    boolean stalled(Player player) {
        Link link = links.get(player.getUniqueId());
        if (!live(link)) return false;
        long now = System.currentTimeMillis();
        if (link.stalled) return now - link.stallStartedAt < MAX_STALL_MILLIS;
        return now - link.stallEndedAt < RECOVER_MILLIS;
    }

    /**
     * Where the target could have been on the attacker's screen: its hitboxes from the attacker's delay ago until now.
     * Only players are remembered, other entities just give their current hitbox.
     */
    List<BoundingBox> seenBoxes(Player attacker, Entity target) {
        List<BoundingBox> boxes = new ArrayList<>();
        boxes.add(target.getBoundingBox());
        Deque<Spot> spots = history.get(target.getUniqueId());
        if (spots == null) return boxes;
        long since = System.currentTimeMillis() - ping(attacker) - 150;
        for (Spot spot : spots) {
            if (spot.time() >= since) boxes.add(spot.box());
        }
        return boxes;
    }

    // ---- world changes the client has to catch up with ----

    /** Marks that the player's game has something new to catch up with, and asks it to tell us when it has. */
    void changed(Player player) {
        Link link = links.get(player.getUniqueId());
        if (link == null) return;
        if (!live(link)) {
            // no pings, so guess from Minecraft's ping
            long wait = Math.min(5000, 2L * Math.max(0, player.getPing()) + SETTLE_MILLIS);
            link.settledAt = Math.max(link.settledAt, System.currentTimeMillis() + wait);
            if (!packets) return;
        }
        link.changePending = true;
        link.changeSent = false;
        link.changeAt = System.currentTimeMillis();
        // next tick, so the ping goes out after the knockback or teleport itself
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) return;
            Integer id = sendPing(player, link);
            if (id == null) {
                link.changePending = false;
                link.settledAt = System.currentTimeMillis() + 2000;
            } else {
                link.changeId = id;
                link.changeSent = true;
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVelocity(PlayerVelocityEvent event) {
        changed(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (plugin.replayViewer().watching(event.getPlayer())) return;
        changed(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEffect(EntityPotionEffectEvent event) {
        // only effects that change how a player moves, beacons refresh the rest all the time
        if (event.getEntity() instanceof Player player && Effects.MOVEMENT.contains(event.getModifiedType())) changed(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        changed(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFlight(PlayerToggleFlightEvent event) {
        changed(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        join(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        leave(event.getPlayer().getUniqueId());
        history.remove(event.getPlayer().getUniqueId());
    }

    // ---- every tick ----

    private void tick() {
        long now = System.currentTimeMillis();
        boolean ping = Bukkit.getCurrentTick() % PING_EVERY_TICKS == 0;
        for (Player player : Bukkit.getOnlinePlayers()) {
            Deque<Spot> spots = history.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
            spots.addLast(new Spot(now, player.getBoundingBox()));
            while (!spots.isEmpty() && now - spots.peekFirst().time() > HISTORY_MILLIS) spots.removeFirst();

            Link link = links.get(player.getUniqueId());
            if (link == null || !packets) continue;
            if (ping) sendPing(player, link);
            updateStall(link, now);
        }
    }

    private void updateStall(Link link, long now) {
        long oldest = Long.MAX_VALUE;
        for (long sent : link.waiting.values()) oldest = Math.min(oldest, sent);
        boolean frozen = link.answered && oldest != Long.MAX_VALUE && now - oldest > STALL_MILLIS;
        if (link.stalled && !frozen) link.stallEndedAt = now;
        if (!link.stalled && frozen) link.stallStartedAt = now;
        link.stalled = frozen;
        // a player that never answers isn't worth remembering pings for
        if (link.waiting.size() > 200) link.waiting.clear();
    }

    // ---- pings and pongs ----

    private Integer sendPing(Player player, Link link) {
        if (!packets) return null;
        try {
            int id = ID_BASE | (counter++ & ID_MASK);
            Object listener = listenerField.get(getHandle.invoke(player));
            link.waiting.put(id, System.currentTimeMillis());
            send.invoke(listener, pingPacket.newInstance(id));
            return id;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Called on the network thread when one of our pings comes back. */
    void pong(UUID player, int id) {
        Link link = links.get(player);
        if (link == null) return;
        Long sent = link.waiting.remove(id);
        if (sent == null) return;
        long now = System.currentTimeMillis();
        long rtt = now - sent;
        link.rtt = rtt;
        link.answered = true;
        link.smoothed = link.smoothed < 0 ? rtt : (link.smoothed * 3 + rtt) / 4;
        // pings come back in order, so this one means every older one arrived too
        link.waiting.entrySet().removeIf(e -> newer(id, e.getKey()));
        if (link.changePending && link.changeSent && !newer(link.changeId, id)) {
            link.changePending = false;
            link.settledAt = now + SETTLE_MILLIS;
        }
    }

    /** True if a is a later ping than b, even after the counter wraps round. */
    static boolean newer(int a, int b) {
        return (short) ((a & ID_MASK) - (b & ID_MASK)) > 0;
    }

    static boolean ours(int id) {
        return (id & ~ID_MASK) == ID_BASE;
    }

    // ---- hooking into the connection ----

    private void join(Player player) {
        Link link = new Link();
        links.put(player.getUniqueId(), link);
        if (!lookedUp) lookUp(player);
        if (!packets) return;
        try {
            Object listener = listenerField.get(getHandle.invoke(player));
            Object connection = connectionField.get(listener);
            Channel channel = (Channel) channelField.get(connection);
            link.channel = channel;
            UUID id = player.getUniqueId();
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
                if (channel.pipeline().get("packet_handler") != null) {
                    channel.pipeline().addBefore("packet_handler", HANDLER, new PongReader(this, id));
                } else {
                    channel.pipeline().addLast(HANDLER, new PongReader(this, id));
                }
            });
        } catch (ReflectiveOperationException | RuntimeException e) {
            plugin.getLogger().warning("Couldn't hook into " + player.getName() + "'s connection, using ping estimates for them.");
        }
    }

    private void leave(UUID id) {
        Link link = links.remove(id);
        if (link == null || link.channel == null) return;
        Channel channel = link.channel;
        try {
            channel.eventLoop().execute(() -> {
                if (channel.pipeline().get(HANDLER) != null) channel.pipeline().remove(HANDLER);
            });
        } catch (RuntimeException ignored) {
            // the connection is already gone
        }
    }

    /** Finds the server's own classes the first time, since Paper doesn't have an API for ping packets. */
    private void lookUp(Player player) {
        lookedUp = true;
        try {
            ClassLoader loader = player.getClass().getClassLoader();
            getHandle = player.getClass().getMethod("getHandle");
            Object handle = getHandle.invoke(player);
            listenerField = findField(handle.getClass(), "connection", null);
            Object listener = listenerField.get(handle);

            Class<?> ping = Class.forName("net.minecraft.network.protocol.common.ClientboundPingPacket", true, loader);
            pingPacket = ping.getConstructor(int.class);
            send = findSend(listener.getClass(), ping);
            connectionField = findField(listener.getClass(), null, "net.minecraft.network.Connection");
            channelField = findField(connectionField.getType(), null, "io.netty.channel.Channel");
            packets = true;
            plugin.getLogger().info("Lag compensation is on, using ping packets.");
        } catch (ReflectiveOperationException | RuntimeException e) {
            packets = false;
            plugin.getLogger().info("Lag compensation is using ping estimates on this server.");
        }
    }

    private static Field findField(Class<?> type, String name, String typeName) throws NoSuchFieldException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Field field : c.getDeclaredFields()) {
                boolean nameOk = name == null || field.getName().equals(name);
                boolean typeOk = typeName == null || field.getType().getName().equals(typeName);
                if (nameOk && typeOk) {
                    field.setAccessible(true);
                    return field;
                }
            }
        }
        throw new NoSuchFieldException(name != null ? name : typeName);
    }

    private static Method findSend(Class<?> type, Class<?> packet) throws NoSuchMethodException {
        for (Class<?> c = type; c != null; c = c.getSuperclass()) {
            for (Method method : c.getDeclaredMethods()) {
                if (method.getName().equals("send") && method.getParameterCount() == 1
                        && method.getParameterTypes()[0].isAssignableFrom(packet)) {
                    method.setAccessible(true);
                    return method;
                }
            }
        }
        throw new NoSuchMethodException("send");
    }

    /** Reads our pongs as they come in and keeps them away from the server. */
    static final class PongReader extends ChannelDuplexHandler {

        private static volatile Method idMethod;
        private final Lag lag;
        private final UUID player;

        PongReader(Lag lag, UUID player) {
            this.lag = lag;
            this.player = player;
        }

        @Override
        public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
            if (msg.getClass().getSimpleName().equals("ServerboundPongPacket")) {
                Integer id = readId(msg);
                if (id != null && ours(id)) {
                    lag.pong(player, id);
                    return;
                }
            }
            super.channelRead(ctx, msg);
        }

        private static Integer readId(Object pong) {
            try {
                Method method = idMethod;
                if (method == null) {
                    for (String name : new String[] {"id", "getId"}) {
                        try {
                            method = pong.getClass().getMethod(name);
                            break;
                        } catch (NoSuchMethodException ignored) {
                            // try the next name
                        }
                    }
                    if (method == null) return null;
                    idMethod = method;
                }
                return (Integer) method.invoke(pong);
            } catch (ReflectiveOperationException | RuntimeException e) {
                return null;
            }
        }
    }
}
