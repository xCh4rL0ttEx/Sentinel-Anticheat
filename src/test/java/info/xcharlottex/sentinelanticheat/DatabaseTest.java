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
        assertTrue(new Database.Options(true, "sdb_abc", "", true, true, 1, false, "", "", true, 1).ready());
        assertFalse(new Database.Options(true, "", "", true, true, 1, false, "", "", true, 1).ready());
        assertFalse(new Database.Options(false, "sdb_abc", "", true, true, 1, false, "", "", true, 1).ready());
    }

    @Test
    void proofGoesInTheReport() {
        var entry = new Evidence.Entry(0, Check.REACH, "4.80 blocks", true, 40, 20.0, "world", "survival");
        var proof = new Evidence.Snapshot(List.of(entry), "fabric", 40, 20.0, java.util.Map.of(Check.REACH, 3), null);
        var body = new com.google.gson.JsonObject();
        Database.addProof(body, proof);
        assertEquals("fabric", body.get("client_brand").getAsString());
        assertEquals(3, body.getAsJsonObject("totals").get("Reach").getAsInt());
        var row = body.getAsJsonArray("evidence").get(0).getAsJsonObject();
        assertEquals("4.80 blocks", row.get("details").getAsString());
        assertTrue(row.get("flag").getAsBoolean());
        assertFalse(row.has("x"));
        assertFalse(body.has("edition"));
    }

    @Test
    void bedrockPlayersAreMarked() {
        var info = new Bedrock.Info("Steve Gamer", "2535400000000000", "Android", "TOUCH");
        var proof = new Evidence.Snapshot(List.of(), "Geyser", 80, 20.0, java.util.Map.of(), info);
        var body = new com.google.gson.JsonObject();
        Database.addProof(body, proof);
        assertEquals("bedrock", body.get("edition").getAsString());
        assertEquals("Steve Gamer", body.get("gamertag").getAsString());
        assertEquals("2535400000000000", body.get("xuid").getAsString());
        assertEquals("Bedrock, Android, Touch", info.describe());
    }

    @Test
    void knownCheatersAreBlocked() {
        var on = new Database.Options(true, "sdb_abc", "", true, true, 1, false, "", "", true, 1);
        var off = new Database.Options(true, "sdb_abc", "", true, true, 1, false, "", "", false, 1);
        var reported = new Database.Lookup(1, 0, 0, "moderate", List.of(), "", false);
        var flaggedOnly = new Database.Lookup(0, 0, 0, "high", List.of(), "", true);
        var pendingOnly = new Database.Lookup(0, 0, 3, "low", List.of(), "", false);
        assertTrue(Database.shouldBlock(reported, on));
        assertTrue(Database.shouldBlock(flaggedOnly, on));
        assertFalse(Database.shouldBlock(pendingOnly, on));
        assertFalse(Database.shouldBlock(reported, off));
    }

    @Test
    void categoriesReadNicely() {
        assertEquals(List.of("Auto clicking", "Killaura"), Database.pretty(List.of("auto_clicking", "killaura")));
    }
}
