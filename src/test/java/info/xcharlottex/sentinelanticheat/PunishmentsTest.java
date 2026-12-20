package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PunishmentsTest {

    @Test
    void kickThenBan() {
        assertEquals(Punishments.Action.NONE, Punishments.decide(2, 3, 5));
        assertEquals(Punishments.Action.KICK, Punishments.decide(3, 3, 5));
        assertEquals(Punishments.Action.KICK, Punishments.decide(4, 3, 5));
        assertEquals(Punishments.Action.BAN, Punishments.decide(5, 3, 5));
        assertEquals(Punishments.Action.BAN, Punishments.decide(9, 3, 5));
    }

    @Test
    void zeroTurnsAStepOff() {
        assertEquals(Punishments.Action.KICK, Punishments.decide(10, 3, 0));
        assertEquals(Punishments.Action.BAN, Punishments.decide(5, 0, 5));
        assertEquals(Punishments.Action.NONE, Punishments.decide(4, 0, 5));
    }

    @Test
    void banLengths() {
        assertEquals(Duration.ofMinutes(30), Punishments.length("30m"));
        assertEquals(Duration.ofHours(12), Punishments.length("12h"));
        assertEquals(Duration.ofDays(7), Punishments.length("7D"));
        assertEquals(Duration.ofDays(14), Punishments.length("2w"));
        assertNull(Punishments.length("forever"));
        assertNull(Punishments.length("0d"));
        assertNull(Punishments.length(null));
    }

    @Test
    void describesLengths() {
        assertEquals("7 days", Punishments.describe(Duration.ofDays(7)));
        assertEquals("2 weeks", Punishments.describe(Duration.ofDays(14)));
        assertEquals("1 hour", Punishments.describe(Duration.ofHours(1)));
        assertEquals("30 minutes", Punishments.describe(Duration.ofMinutes(30)));
        assertEquals("forever", Punishments.describe(null));
    }
}
