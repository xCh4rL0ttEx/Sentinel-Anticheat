package info.xcharlottex.sentinelanticheat;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

/** Counts how often something has happened lately, for each key. */
final class RecentTimes<K> {

    private final Map<K, Deque<Long>> times = new HashMap<>();

    /** Adds one and returns how many there are within the window. */
    int add(K key, long now, long windowMillis) {
        Deque<Long> recent = times.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!recent.isEmpty() && now - recent.peekFirst() >= windowMillis) recent.removeFirst();
        recent.addLast(now);
        return recent.size();
    }

    void clear(K key) {
        times.remove(key);
    }
}
