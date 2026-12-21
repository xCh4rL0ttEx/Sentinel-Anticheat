package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DatabaseTest {

    // the categories Sentinel-Database accepts for Java reports
    private static final Set<String> SITE = Set.of("reach", "killaura", "criticals", "aimbot", "bow_aimbot",
            "auto_clicking", "velocity", "fly", "speed", "scaffold", "xray", "nuker", "duplicating",
            "hacked_client", "testing", "other");

    @Test
    void everyCheckHasACategoryTheSiteKnows() {
        for (Check check : Check.values()) {
            assertTrue(SITE.contains(Database.category(check)), check.label);
        }
        assertEquals("killaura", Database.category(Check.KILLAURA));
        assertEquals("fly", Database.category(Check.BOAT_FLY));
        assertEquals("auto_clicking", Database.category(Check.AUTO_CLICKER));
    }

    @Test
    void keysNeedThePrefix() {
        assertTrue(new Database.Options(true, "sdb_abc", "", true, true, 1, false, "", "").ready());
        assertFalse(new Database.Options(true, "", "", true, true, 1, false, "", "").ready());
        assertFalse(new Database.Options(false, "sdb_abc", "", true, true, 1, false, "", "").ready());
    }

    @Test
    void categoriesReadNicely() {
        assertEquals(List.of("Auto clicking", "Killaura"), Database.pretty(List.of("auto_clicking", "killaura")));
    }
}
