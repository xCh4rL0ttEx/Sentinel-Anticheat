package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class PunishmentsTest {

    @Test
    void checkDecidesUntilTooManyFlags() {
        assertEquals(Punishments.Action.KICK, Punishments.decide(Punishments.Action.KICK, 1, 3));
        assertEquals(Punishments.Action.ALERT, Punishments.decide(Punishments.Action.ALERT, 2, 3));
        assertEquals(Punishments.Action.BAN, Punishments.decide(Punishments.Action.BAN, 1, 3));
        assertEquals(Punishments.Action.BAN, Punishments.decide(Punishments.Action.KICK, 3, 3));
        assertEquals(Punishments.Action.BAN, Punishments.decide(Punishments.Action.ALERT, 4, 3));
    }

    @Test
    void zeroTurnsRepeatBansOff() {
        assertEquals(Punishments.Action.KICK, Punishments.decide(Punishments.Action.KICK, 10, 0));
    }

    @Test
    void actionsFromConfig() {
        assertEquals(Punishments.Action.BAN, Punishments.Action.from(" Ban ", Punishments.Action.KICK));
        assertEquals(Punishments.Action.KICK, Punishments.Action.from("explode", Punishments.Action.KICK));
        assertEquals(Punishments.Action.ALERT, Punishments.Action.BAN.next());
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
        assertEquals("14 days", Punishments.describe(Duration.ofDays(14)));
        assertEquals("1 hour", Punishments.describe(Duration.ofHours(1)));
        assertEquals("30 minutes", Punishments.describe(Duration.ofMinutes(30)));
        assertEquals("forever", Punishments.describe(null));
    }
}
