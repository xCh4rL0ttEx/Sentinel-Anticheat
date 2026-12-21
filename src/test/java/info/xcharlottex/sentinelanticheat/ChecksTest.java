package info.xcharlottex.sentinelanticheat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ChecksTest {

    private static final ChatHistory.Limits LIMITS = new ChatHistory.Limits(5, 5000, 3, 20000);
    private final UUID player = UUID.randomUUID();

    @Test
    void measuresToTheEdgeOfTheHitbox() {
        BoundingBox box = new BoundingBox(4, 0, -0.5, 5, 2, 0.5);
        assertEquals(4, Checks.distanceToHitbox(new Vector(0, 1, 0), box), 0.001);
        assertEquals(0, Checks.distanceToHitbox(new Vector(4.5, 1, 0), box), 0.001);
        assertEquals(5, Checks.distanceToHitbox(new Vector(0, 5, 0), box), 0.001);
    }

    @Test
    void forgetsOldTimes() {
        RecentTimes<String> times = new RecentTimes<>();
        assertEquals(1, times.add("a", 0, 1000));
        assertEquals(2, times.add("a", 999, 1000));
        assertEquals(1, times.add("b", 999, 1000));
        assertEquals(2, times.add("a", 1000, 1000));
        times.clear("a");
        assertEquals(1, times.add("a", 1001, 1000));
    }

    @Test
    void normalChatIsFine() {
        ChatHistory chat = new ChatHistory();
        for (int i = 0; i < 20; i++) assertNull(chat.add(player, "message " + i, i * 2000L, LIMITS));
    }

    @Test
    void spotsFlooding() {
        ChatHistory chat = new ChatHistory();
        for (int i = 0; i < 5; i++) assertNull(chat.add(player, "message " + i, i * 100L, LIMITS));
        assertEquals("6 messages in 5 seconds", chat.add(player, "one more", 600, LIMITS));
    }

    @Test
    void spotsRepeats() {
        ChatHistory chat = new ChatHistory();
        for (int i = 0; i < 3; i++) assertNull(chat.add(player, "join my server", i * 6000L, LIMITS));
        assertEquals("repeating the same message", chat.add(player, " JOIN my server ", 18000, LIMITS));
    }

    @Test
    void defaultConfigLoads() throws Exception {
        try (var file = new InputStreamReader(getClass().getResourceAsStream("/config.yml"), StandardCharsets.UTF_8)) {
            Settings settings = Settings.from(YamlConfiguration.loadConfiguration(file));
            assertEquals(List.of("Reach", "Fast break", "Chat spam", "Fly", "Speed", "Killaura", "Criticals",
                    "Boat fly", "No fall", "Jesus", "Step", "No slow", "Fast place", "Auto clicker", "Invalid movement"), settings.running());
            assertEquals(0.2, settings.critMinHeight());
            assertEquals(30, settings.boatAirTicks());
            assertEquals(20, settings.maxCps());
            assertEquals(3, settings.punishments().banAt());
            assertEquals(Punishments.Action.BAN, settings.rules().get(Check.FLY).action());
            assertEquals(Punishments.Action.ALERT, settings.rules().get(Check.INVALID_MOVEMENT).action());
            assertEquals(java.time.Duration.ofDays(7), settings.punishments().banLength());
            assertEquals(20, settings.maxAirTicks());
            assertEquals(4, settings.speedMultiplier());
            assertEquals(2, settings.maxTargets());
            assertEquals(100, settings.maxSnap());
            assertEquals(90, settings.maxAngle());
            assertEquals(4.5, settings.maxDistance());
            assertEquals(30, settings.maxPerSecond());
            assertEquals(LIMITS, settings.chat());
            assertEquals(new Settings.Rule(true, 3, 30000, Punishments.Action.KICK), settings.rules().get(Check.REACH));
            assertEquals(0x577BFF, settings.highlight().value());
        }
    }
}
