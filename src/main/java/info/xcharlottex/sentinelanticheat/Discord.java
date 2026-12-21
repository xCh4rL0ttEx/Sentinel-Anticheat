package info.xcharlottex.sentinelanticheat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Sends alerts to a Discord channel through a webhook. */
final class Discord {

    /** The discord settings from config.yml. */
    record Options(boolean enabled, String webhookUrl, boolean flags, boolean kicks, boolean bans,
                   String username, String avatarUrl, boolean playerHeads) {

        boolean ready() {
            return enabled && validUrl(webhookUrl);
        }
    }

    static final int BLUE = 0x577BFF;
    static final int ORANGE = 0xF0A030;
    static final int RED = 0xE04848;
    static final int GREEN = 0x3BA55C;

    private static final Pattern WEBHOOK = Pattern.compile(
            "https://(?:(?:ptb|canary)\\.)?discord(?:app)?\\.com/api/webhooks/\\d+/[\\w-]+");
    private static final Pattern RETRY = Pattern.compile("\"retry_after\"\\s*:\\s*([\\d.]+)");

    private final SentinelAnticheat plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    // one at a time, so messages arrive in order and Discord's limits are easy to follow
    private final ExecutorService queue = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "Sentinel-AC Discord");
        thread.setDaemon(true);
        return thread;
    });

    Discord(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    static boolean validUrl(String url) {
        return url != null && WEBHOOK.matcher(url.trim()).matches();
    }

    void flag(String player, UUID id, String check, String details, int total) {
        Options options = plugin.settings().discord();
        if (!options.ready() || !options.flags()) return;
        send(options, embed(options, "Flagged for " + check, details, BLUE, player, id,
                field("Player", player) + "," + field("Check", check) + "," + field("Total flags", String.valueOf(total))));
    }

    void kick(String player, UUID id, String by) {
        Options options = plugin.settings().discord();
        if (!options.ready() || !options.kicks()) return;
        send(options, embed(options, player + " was kicked", "Kicked by " + by + ".", ORANGE, player, id,
                field("Player", player)));
    }

    void ban(String player, UUID id, String by, String length) {
        Options options = plugin.settings().discord();
        if (!options.ready() || !options.bans()) return;
        send(options, embed(options, player + " was banned", "Banned " + length + " by " + by + ".", RED, player, id,
                field("Player", player) + "," + field("Length", length)));
    }

    void known(String player, UUID id, Database.Lookup lookup) {
        Options options = plugin.settings().discord();
        if (!options.ready() || !options.flags()) return;
        String categories = lookup.categories().isEmpty() ? "Not listed" : String.join(", ", Database.pretty(lookup.categories()));
        send(options, embed(options, player + " has Sentinel-Database reports",
                "[View their profile](" + lookup.profileUrl() + ")", ORANGE, player, id,
                field("Player", player) + "," + field("Confirmed reports", String.valueOf(lookup.counted()))
                        + (lookup.flagged() ? "," + field("Flagged Players list", "Yes") : "")
                        + "," + field("Threat", lookup.threat()) + "," + field("Categories", categories)));
    }

    void frozenLeft(String player, UUID id, String by) {
        Options options = plugin.settings().discord();
        if (!options.ready() || !options.flags()) return;
        send(options, embed(options, player + " logged out while frozen", "Frozen by " + by + ".", ORANGE, player, id,
                field("Player", player) + "," + field("Frozen by", by)));
    }

    /** Sends a test message. Returns false if there's no webhook set. */
    boolean test(String by) {
        Options options = plugin.settings().discord();
        if (!validUrl(options.webhookUrl())) return false;
        send(options, embed(options, "Sentinel-AC is connected", "Test message sent by " + by + ". Alerts will show up here.",
                GREEN, null, null, ""));
        return true;
    }

    void shutdown() {
        queue.shutdownNow();
    }

    /** One Discord embed, wrapped in a webhook message. */
    static String embed(Options options, String title, String description, int colour, String player, UUID id, String fields) {
        StringBuilder json = new StringBuilder("{");
        if (!options.username().isBlank()) json.append("\"username\":").append(quote(options.username())).append(',');
        if (!options.avatarUrl().isBlank()) json.append("\"avatar_url\":").append(quote(options.avatarUrl())).append(',');
        // stops player names pinging anyone
        json.append("\"allowed_mentions\":{\"parse\":[]},");
        json.append("\"embeds\":[{")
                .append("\"title\":").append(quote(title)).append(',')
                .append("\"description\":").append(quote(description)).append(',')
                .append("\"color\":").append(colour).append(',');
        if (!fields.isEmpty()) json.append("\"fields\":[").append(fields).append("],");
        if (options.playerHeads() && id != null) {
            json.append("\"thumbnail\":{\"url\":").append(quote("https://mc-heads.net/avatar/" + id + "/64")).append("},");
        }
        json.append("\"footer\":{\"text\":\"Sentinel-AC\"},")
                .append("\"timestamp\":").append(quote(Instant.now().toString()))
                .append("}]}");
        return json.toString();
    }

    static String field(String name, String value) {
        return "{\"name\":" + quote(name) + ",\"value\":" + quote(value) + ",\"inline\":true}";
    }

    static String quote(String text) {
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }

    private void send(Options options, String body) {
        String url = options.webhookUrl().trim();
        queue.execute(() -> post(url, body, true));
    }

    private void post(String url, String body, boolean retry) {
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body))
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            int status = response.statusCode();
            if (status == 429 && retry) {
                // too many messages, wait as long as Discord asks and try once more
                Matcher wait = RETRY.matcher(response.body());
                long millis = wait.find() ? (long) (Double.parseDouble(wait.group(1)) * 1000) + 100 : 2000;
                Thread.sleep(Math.min(millis, 30_000));
                post(url, body, false);
            } else if (status >= 300) {
                plugin.getLogger().warning("Discord webhook said " + status + ". Check discord.webhook-url in config.yml.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Couldn't send a Discord alert: " + e.getMessage());
        }
    }
}
