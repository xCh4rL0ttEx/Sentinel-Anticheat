package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import java.io.File;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ReleaseFeaturesTest {

    @Test
    void newerReleasesAreSpotted() {
        assertTrue(UpdateChecker.isNewer("v0.19.1", "0.19.0"));
        assertTrue(UpdateChecker.isNewer("v1.0.0", "0.19.0"));
        assertFalse(UpdateChecker.isNewer("v0.19.0", "0.19.0"));
        assertFalse(UpdateChecker.isNewer("v0.18.0", "0.19.0"));
        assertFalse(UpdateChecker.isNewer("v0.9.0", "0.19.0"));
    }

    @Test
    void setbacksOnlyForMovement() {
        assertTrue(Setbacks.appliesTo(Check.FLY));
        assertTrue(Setbacks.appliesTo(Check.SPEED));
        assertFalse(Setbacks.appliesTo(Check.REACH));
        assertFalse(Setbacks.appliesTo(Check.SPAM));
    }

    @Test
    void replayFileNamesReadBack() {
        Replays.Entry entry = Replays.entry(new File("20261221-203512~XExc4l1burX~Boat_fly" + Replays.EXTENSION));
        assertNotNull(entry);
        assertEquals("XExc4l1burX", entry.name());
        assertEquals("Boat fly", entry.check());
        assertNull(Replays.entry(new File("junk" + Replays.EXTENSION)));
    }
}
