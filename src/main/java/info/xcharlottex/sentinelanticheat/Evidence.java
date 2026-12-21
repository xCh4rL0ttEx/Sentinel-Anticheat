package info.xcharlottex.sentinelanticheat;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Keeps the last few detections for each player, so a ban can be sent with proof. */
final class Evidence {

    static final int MAX_ENTRIES = 60;
    static final long MAX_AGE_MILLIS = 30 * 60 * 1000;

    /** One detection. flag is true when it was enough strikes to count as a flag. */
    record Entry(long time, Check check, String details, boolean flag, int ping, double tps,
                 String world, String gameMode) {
    }

    /** Everything sent with a report. */
    record Snapshot(List<Entry> entries, String clientBrand, int ping, double tps, Map<Check, Integer> totals,
                    Bedrock.Info bedrock) {
    }

    private final SentinelAnticheat plugin;
    private final Map<UUID, Deque<Entry>> log = new ConcurrentHashMap<>();

    Evidence(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    void add(Player player, Check check, String details, boolean flag) {
        Entry entry = new Entry(System.currentTimeMillis(), check, details, flag, (int) plugin.lag().ping(player), tps(),
                player.getWorld().getName(), player.getGameMode().name().toLowerCase());
        Deque<Entry> entries = log.computeIfAbsent(player.getUniqueId(), id -> new ArrayDeque<>());
        synchronized (entries) {
            entries.addLast(entry);
            while (entries.size() > MAX_ENTRIES) entries.removeFirst();
        }
    }

    /** The player's recent detections, oldest first. Call it before kicking them. */
    Snapshot take(Player player) {
        List<Entry> recent = new ArrayList<>(recent(player.getUniqueId()));
        Map<Check, Integer> totals = new java.util.EnumMap<>(Check.class);
        for (Check check : Check.values()) {
            int total = Flags.total(plugin, player.getPersistentDataContainer(), check);
            if (total > 0) totals.put(check, total);
        }
        String brand = player.getClientBrandName();
        return new Snapshot(recent, brand == null ? "unknown" : brand, (int) plugin.lag().ping(player), tps(), totals,
                plugin.bedrock().info(player));
    }

    List<Entry> recent(UUID id) {
        Deque<Entry> entries = log.get(id);
        if (entries == null) return List.of();
        long cutoff = System.currentTimeMillis() - MAX_AGE_MILLIS;
        synchronized (entries) {
            return entries.stream().filter(e -> e.time() >= cutoff).toList();
        }
    }

    void forget(UUID id) {
        log.remove(id);
    }

    private static double tps() {
        return Math.min(20.0, Math.round(Bukkit.getTPS()[0] * 10) / 10.0);
    }
}
