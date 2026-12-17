package info.xcharlottex.sentinelanticheat;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Remembers recent messages and spots spam. */
final class ChatHistory {

    record Limits(int maxMessages, long messageWindow, int maxRepeats, long repeatWindow) {
    }

    private record Sent(long time, String text) {
    }

    private final Map<UUID, List<Sent>> history = new HashMap<>();

    /** Adds a message and says what's wrong, or returns null if it's fine. */
    String add(UUID player, String message, long now, Limits limits) {
        String text = message.strip().toLowerCase(Locale.ROOT);
        long keepFor = Math.max(limits.messageWindow(), limits.repeatWindow());
        List<Sent> messages = history.computeIfAbsent(player, id -> new ArrayList<>());
        messages.removeIf(sent -> now - sent.time() >= keepFor);
        messages.add(new Sent(now, text));

        long fast = messages.stream().filter(sent -> now - sent.time() < limits.messageWindow()).count();
        long repeats = messages.stream().filter(sent -> sent.text().equals(text) && now - sent.time() < limits.repeatWindow()).count();
        if (fast <= limits.maxMessages() && repeats <= limits.maxRepeats()) return null;

        history.remove(player);
        return repeats > limits.maxRepeats()
                ? "repeating the same message"
                : fast + " messages in " + limits.messageWindow() / 1000 + " seconds";
    }

    void clear(UUID player) {
        history.remove(player);
    }
}
