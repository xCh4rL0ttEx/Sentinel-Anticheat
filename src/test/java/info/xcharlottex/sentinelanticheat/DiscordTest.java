package info.xcharlottex.sentinelanticheat;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DiscordTest {

    @Test
    void onlyRealWebhooks() {
        assertTrue(Discord.validUrl("https://discord.com/api/webhooks/123456789/abc-DEF_123"));
        assertTrue(Discord.validUrl("https://canary.discord.com/api/webhooks/1/x"));
        assertTrue(Discord.validUrl("https://discordapp.com/api/webhooks/1/x"));
        assertFalse(Discord.validUrl(""));
        assertFalse(Discord.validUrl(null));
        assertFalse(Discord.validUrl("http://discord.com/api/webhooks/1/x"));
        assertFalse(Discord.validUrl("https://example.com/api/webhooks/1/x"));
    }

    @Test
    void escapesText() {
        assertEquals("\"say \\\"hi\\\"\\n\\\\o/\"", Discord.quote("say \"hi\"\n\\o/"));
    }

    @Test
    void buildsAnEmbed() {
        Discord.Options options = new Discord.Options(true, "https://discord.com/api/webhooks/1/x",
                true, true, true, "Sentinel-AC", "", true);
        UUID id = UUID.randomUUID();
        String json = Discord.embed(options, "Flagged for Reach", "hit from 5.2 blocks", Discord.BLUE, "Steve", id,
                Discord.field("Player", "Steve"));
        assertTrue(json.contains("\"username\":\"Sentinel-AC\""));
        assertTrue(json.contains("\"title\":\"Flagged for Reach\""));
        assertTrue(json.contains("\"color\":" + 0x577BFF));
        assertTrue(json.contains("mc-heads.net/avatar/" + id));
        assertTrue(json.contains("\"allowed_mentions\":{\"parse\":[]}"));
        assertFalse(json.contains("avatar_url"));
    }
}
