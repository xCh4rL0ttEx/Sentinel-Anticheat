package info.xcharlottex.sentinelanticheat;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Puts players back where they last stood normally when a movement check catches them. */
final class Setbacks implements Listener {

    // checks where moving the player back actually undoes the cheat
    static final Set<Check> MOVEMENT = EnumSet.of(
            Check.FLY, Check.SPEED, Check.STEP, Check.PHASE, Check.SPIDER, Check.HIGH_JUMP, Check.GLIDE,
            Check.JESUS, Check.ELYTRA_FLY, Check.FAST_LADDER, Check.TIMER, Check.NO_SLOW);

    // after a setback, the player has to stand normally for a moment before a new safe spot is saved
    private static final long SETTLE_MILLIS = 1000;
    private static final long COOLDOWN_MILLIS = 250;
    // checks need a few moves to be sure, so go back to where they stood this long before
    private static final long LOOK_BACK_MILLIS = 1000;
    private static final long HISTORY_MILLIS = 3000;

    private record Spot(Location location, long at) {
    }

    private final SentinelAnticheat plugin;
    private final Map<UUID, java.util.Deque<Spot>> safe = new HashMap<>();
    private final Map<UUID, Long> lastPulled = new HashMap<>();

    Setbacks(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    static boolean appliesTo(Check check) {
        return MOVEMENT.contains(check);
    }

    /** Called on every movement detection. Moves the player back to their last safe spot. */
    void pull(Player player, Check check) {
        if (!plugin.settings().setbacks() || !appliesTo(check)) return;
        long now = System.currentTimeMillis();
        Spot spot = before(player, now - LOOK_BACK_MILLIS);
        if (spot == null || spot.location().getWorld() != player.getWorld()) return;
        Long last = lastPulled.get(player.getUniqueId());
        if (last != null && now - last < COOLDOWN_MILLIS) return;
        lastPulled.put(player.getUniqueId(), now);

        Location back = spot.location().clone();
        back.setYaw(player.getLocation().getYaw());
        back.setPitch(player.getLocation().getPitch());
        if (player.isInsideVehicle()) player.leaveVehicle();
        player.setVelocity(new org.bukkit.util.Vector());
        player.setFallDistance(0);
        player.teleport(back, PlayerTeleportEvent.TeleportCause.PLUGIN);
        // everything after that spot came from the cheat
        java.util.Deque<Spot> spots = safe.get(player.getUniqueId());
        spots.removeIf(s -> s.at() > spot.at());
    }

    /** The newest safe spot from before the given time, or the oldest one there is. */
    private Spot before(Player player, long time) {
        java.util.Deque<Spot> spots = safe.get(player.getUniqueId());
        if (spots == null || spots.isEmpty()) return null;
        Spot best = spots.peekFirst();
        for (Spot spot : spots) {
            if (spot.at() <= time) best = spot;
        }
        return best;
    }

    private void remember(Player player, Location at) {
        long now = System.currentTimeMillis();
        java.util.Deque<Spot> spots = safe.computeIfAbsent(player.getUniqueId(), id -> new java.util.ArrayDeque<>());
        spots.addLast(new Spot(at.clone(), now));
        // keep the oldest one if it's the only spot before the look back time
        while (spots.size() > 2 && now - spots.peekFirst().at() > HISTORY_MILLIS) spots.removeFirst();
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        if (!plugin.settings().setbacks()) return;
        Long last = lastPulled.get(player.getUniqueId());
        if (last != null && System.currentTimeMillis() - last < SETTLE_MILLIS) return;
        // only places a real player could stand count as safe
        if (!Surroundings.onGround(player) || player.isFlying() || player.isGliding() || player.isInsideVehicle()) return;
        if (plugin.lag().settling(player) || plugin.lag().stalled(player)) return;
        remember(player, event.getTo());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        // teleports by other plugins or commands start a fresh safe spot
        if (event.getCause() != PlayerTeleportEvent.TeleportCause.PLUGIN || !isOurs(event)) {
            safe.remove(event.getPlayer().getUniqueId());
            remember(event.getPlayer(), event.getTo());
        }
    }

    private boolean isOurs(PlayerTeleportEvent event) {
        Long last = lastPulled.get(event.getPlayer().getUniqueId());
        return last != null && System.currentTimeMillis() - last < 50;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        safe.remove(event.getPlayer().getUniqueId());
        lastPulled.remove(event.getPlayer().getUniqueId());
    }
}
