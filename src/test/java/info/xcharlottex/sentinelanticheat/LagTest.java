package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LagTest {

    private static final int BASE = 0x5EAC0000;

    @Test
    void laterPingsAreNewer() {
        assertTrue(Lag.newer(BASE | 5, BASE | 4));
        assertFalse(Lag.newer(BASE | 4, BASE | 5));
        assertFalse(Lag.newer(BASE | 4, BASE | 4));
    }

    @Test
    void stillWorksWhenTheCounterWrapsRound() {
        assertTrue(Lag.newer(BASE | 2, BASE | 0xFFFE));
        assertFalse(Lag.newer(BASE | 0xFFFE, BASE | 2));
    }

    @Test
    void onlyOurPingsAreTaken() {
        assertTrue(Lag.ours(BASE | 123));
        assertFalse(Lag.ours(42));
        assertFalse(Lag.ours(-1));
    }
}
