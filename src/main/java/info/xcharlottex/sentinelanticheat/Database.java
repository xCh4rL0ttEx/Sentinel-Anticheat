package info.xcharlottex.sentinelanticheat;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Talks to Sentinel-Database: checks players when they join and reports automatic bans. */
final class Database {

    /** The database settings from config.yml. */
    record Options(boolean enabled, String apiKey, String url, boolean reportBans,
                   boolean checkOnJoin, int alertAt, boolean alertPending, String serverName, String serverAddress,
                   boolean blockKnown, int blockAt) {

        boolean ready() {
            return enabled && hasKey();
        }

        boolean hasKey() {
            return apiKey != null && apiKey.trim().startsWith("sdb_");
        }
    }

    static final String DEFAULT_URL = "https://sentinel-database.org/functions/sentinelServer";
    private static final long CACHE_MILLIS = 2 * 60 * 1000;

    /** What Sentinel-Database knows about a player. */
    record Lookup(int confirmed, int escalated, int pending, String threat, List<String> categories, String profileUrl,
                  boolean flagged) {

        int counted() {
            return confirmed + escalated;
        }
    }

    private record Cached(Lookup lookup, long at) { }

    private final SentinelAnticheat plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final Map<UUID, Cached> cache = new ConcurrentHashMap<>();
    private volatile boolean registering;

    Database(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    /** Which Sentinel-Database report category a check belongs to. */
    static String category(Check check) {
        return switch (check) {
            case REACH -> "reach";
            case KILLAURA -> "killaura";
            case CRITICALS -> "criticals";
            case AUTO_CLICKER -> "auto_clicking";
            case VELOCITY -> "velocity";
            case IMPOSSIBLE_LOOK -> "aimbot";
            case FLY, BOAT_FLY, HORSE_FLY, GLIDE, ELYTRA_FLY, HIGH_JUMP, SPIDER, JESUS -> "fly";
            case SPEED, TIMER, NO_SLOW, STEP, FAST_LADDER -> "speed";
            case SCAFFOLD -> "scaffold";
            case XRAY -> "xray";
            case NUKER, FAST_BREAK -> "nuker";
            case SPAM -> "other";
            default -> "hacked_client";
        };
    }

    /** Files a pending Java report after Sentinel-AC bans someone. */
    void reportBan(UUID id, String name, Check check, int flags, String banLength, Evidence.Snapshot proof, Replays.Replay film) {
        Options options = plugin.settings().database();
        if (!options.ready() || !options.reportBans()) return;
        JsonObject body = base("report");
        body.addProperty("player", name);
        body.addProperty("uuid", id.toString());
        body.addProperty("check", check.label);
        body.addProperty("category", category(check));
        body.addProperty("flags", flags);
        body.addProperty("ban_length", banLength);
        body.addProperty("game_version", Bukkit.getMinecraftVersion());
        String server = serverName(options);
        CompletableFuture<JsonObject> sent = proof == null ? post(options, body) : CompletableFuture.supplyAsync(() -> {
            addProof(body, proof);
            // drawn off the main thread, it takes a moment
            byte[] png = EvidenceImage.draw(new EvidenceImage.Header(name, server, check.label, flags, banLength), proof);
            if (png != null) body.addProperty("evidence_png", java.util.Base64.getEncoder().encodeToString(png));
            byte[] map = film == null ? null : ReplayImage.draw(film);
            if (map != null) body.addProperty("replay_png", java.util.Base64.getEncoder().encodeToString(map));
            return body;
        }).thenCompose(full -> post(options, full));
        sent.thenAccept(reply -> {
            if (reply == null) return;
            if (reply.has("error")) {
                plugin.getLogger().warning("Sentinel-Database didn't take the report for " + name + ": " + reply.get("error").getAsString());
            } else if (!reply.has("duplicate")) {
                plugin.getLogger().info("Reported " + name + " to Sentinel-Database for staff to review.");
            }
        });
    }

    /** Looks up a player who just joined and warns staff if they have reports. */
    void checkJoin(Player player) {
        Options options = plugin.settings().database();
        if (!options.ready() || !options.checkOnJoin()) return;
        UUID id = player.getUniqueId();
        String name = player.getName();
        Cached cached = cache.get(id);
        if (cached != null && System.currentTimeMillis() - cached.at() < CACHE_MILLIS) {
            warnIfNeeded(name, id, cached.lookup(), options);
            return;
        }
        lookup(name, id, lookup -> {
            cache.put(id, new Cached(lookup, System.currentTimeMillis()));
            warnIfNeeded(name, id, lookup, options);
        });
    }

    /** Asks Sentinel-Database about a player. The callback runs on the main thread, and only if it worked. */
    void lookup(String name, UUID id, Consumer<Lookup> done) {
        Player online = Bukkit.getPlayer(id);
        Bedrock.Info info = online == null ? null : plugin.bedrock().info(online);
        ask(name, id, info).thenAccept(lookup -> {
            if (lookup != null) Bukkit.getScheduler().runTask(plugin, () -> done.accept(lookup));
        });
    }

    private CompletableFuture<Lookup> ask(String name, UUID id, Bedrock.Info info) {
        Options options = plugin.settings().database();
        if (!options.hasKey()) return CompletableFuture.completedFuture(null);
        JsonObject body = base("lookup");
        body.addProperty("name", name);
        body.addProperty("uuid", id.toString());
        if (info != null) addBedrock(body, info);
        return post(options, body).thenApply(reply -> reply == null || reply.has("error") ? null : read(reply));
    }

    static Lookup read(JsonObject reply) {
        List<String> categories = new ArrayList<>();
        JsonArray list = reply.has("categories") ? reply.getAsJsonArray("categories") : new JsonArray();
        list.forEach(c -> categories.add(c.getAsString()));
        return new Lookup(
                number(reply, "confirmed"), number(reply, "escalated"), number(reply, "pending"),
                reply.has("threat") ? reply.get("threat").getAsString() : "low",
                categories,
                reply.has("profile_url") ? reply.get("profile_url").getAsString() : "",
                reply.has("flagged") && reply.get("flagged").getAsBoolean());
    }

    /** Whether a lookup is bad enough to keep the player out. */
    static boolean shouldBlock(Lookup lookup, Options options) {
        return options.blockKnown() && (lookup.flagged() || lookup.counted() >= Math.max(1, options.blockAt()));
    }

    /**
     * Checks a player before they finish joining, on the login thread. Gives the screen to kick them with,
     * or null to let them in. If Sentinel-Database can't be reached in time, they're let in.
     */
    Component checkLogin(String name, UUID id) {
        Options options = plugin.settings().database();
        if (!options.ready() || !options.blockKnown()) return null;
        // operators are never kept out, so the owner can't lock themselves out
        if (Bukkit.getOfflinePlayer(id).isOp()) return null;
        Lookup lookup;
        try {
            lookup = ask(name, id, plugin.bedrock().lookUp(id)).get(5, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return null;
        }
        if (lookup == null) return null;
        cache.put(id, new Cached(lookup, System.currentTimeMillis()));
        if (!shouldBlock(lookup, options)) return null;

        String reports = lookup.counted() > 0
                ? lookup.counted() + " confirmed report" + (lookup.counted() == 1 ? "" : "s")
                : "a place on the Flagged Players list";
        Bukkit.getScheduler().runTask(plugin, () -> {
            Component message = Component.textOfChildren(
                    Component.text("Blocked ").color(NamedTextColor.RED),
                    Component.text(name).decorate(TextDecoration.BOLD),
                    Component.text(" from joining: " + reports + " on Sentinel-Database. "),
                    Component.text("[View]", plugin.settings().highlight())
                            .clickEvent(ClickEvent.openUrl(lookup.profileUrl())));
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (plugin.isStaff(online)) plugin.tell(online, message);
            }
            plugin.getLogger().warning("Blocked " + name + " from joining: " + reports + " on Sentinel-Database.");
            plugin.discord().known(name, id, lookup);
        });
        return blockedScreen(lookup);
    }

    private Component blockedScreen(Lookup lookup) {
        List<Component> lines = new ArrayList<>();
        lines.add(plugin.settings().tag());
        lines.add(Component.empty());
        lines.add(Component.text("You can't join this server", NamedTextColor.RED, TextDecoration.BOLD));
        lines.add(Component.empty());
        lines.add(Component.text("You're listed on Sentinel-Database as a known cheater.", NamedTextColor.GRAY));
        String what = lookup.counted() > 0
                ? lookup.counted() + " confirmed report" + (lookup.counted() == 1 ? "" : "s")
                : "On the Flagged Players list";
        lines.add(Component.textOfChildren(Component.text(what, NamedTextColor.WHITE),
                Component.text(", threat: ", NamedTextColor.GRAY),
                Component.text(lookup.threat().toUpperCase(Locale.ROOT), NamedTextColor.RED)));
        lines.add(Component.empty());
        lines.add(Component.textOfChildren(Component.text("Think this is wrong? Appeal at ", NamedTextColor.GRAY),
                Component.text("sentinel-database.org/Appeals", plugin.settings().highlight())));
        return Component.join(net.kyori.adventure.text.JoinConfiguration.newlines(), lines);
    }

    /** Signs the server up the first time the plugin runs, and saves the key it gets back. */
    void connect() {
        Options options = plugin.settings().database();
        if (!options.enabled() || options.hasKey() || registering) return;
        registering = true;
        JsonObject body = base("register");
        body.addProperty("server_name", serverName(options));
        body.addProperty("server_address", options.serverAddress() == null ? "" : options.serverAddress().trim());
        send(options, body, false).thenAccept(reply -> Bukkit.getScheduler().runTask(plugin, () -> {
            registering = false;
            if (reply == null || !reply.has("api_key")) {
                String why = reply != null && reply.has("error") ? reply.get("error").getAsString() : "no reply";
                plugin.getLogger().warning("Couldn't connect to Sentinel-Database (" + why + "). It will try again next restart.");
                return;
            }
            plugin.setOption("database.api-key", reply.get("api_key").getAsString());
            plugin.getLogger().info("Connected to Sentinel-Database as " + reply.get("server_name").getAsString()
                    + ". The key has been saved in config.yml.");
        }));
    }

    /** The name set in config.yml, or the first line of the MOTD. */
    static String serverName(Options options) {
        if (options.serverName() != null && !options.serverName().isBlank()) return options.serverName().trim();
        return PlainTextComponentSerializer.plainText().serialize(Bukkit.motd()).split("\\n")[0].trim();
    }

    /** Checks the key works. The callback gets the server name, or null if it failed. */
    void test(Consumer<String> done) {
        Options options = plugin.settings().database();
        post(options, base("ping")).thenAccept(reply -> {
            String server = reply != null && reply.has("server_name") ? reply.get("server_name").getAsString() : null;
            Bukkit.getScheduler().runTask(plugin, () -> done.accept(server));
        });
    }

    private void warnIfNeeded(String name, UUID id, Lookup lookup, Options options) {
        boolean confirmed = lookup.counted() >= Math.max(1, options.alertAt());
        boolean known = confirmed || lookup.flagged();
        boolean pending = options.alertPending() && lookup.pending() > 0;
        if (!known && !pending) return;

        String reports = confirmed
                ? lookup.counted() + " confirmed report" + (lookup.counted() == 1 ? "" : "s")
                : lookup.flagged() ? "a place on the Flagged Players list"
                : lookup.pending() + " pending report" + (lookup.pending() == 1 ? "" : "s");
        NamedTextColor colour = switch (lookup.threat()) {
            case "severe" -> NamedTextColor.DARK_RED;
            case "high" -> NamedTextColor.RED;
            case "moderate" -> NamedTextColor.GOLD;
            default -> NamedTextColor.YELLOW;
        };
        Component message = Component.textOfChildren(
                Component.text(name).decorate(TextDecoration.BOLD),
                Component.text(" has " + reports + " on Sentinel-Database"),
                lookup.categories().isEmpty() ? Component.empty()
                        : Component.text(" (" + String.join(", ", pretty(lookup.categories())) + ")"),
                Component.text(". Threat: "),
                Component.text(lookup.threat().toUpperCase(Locale.ROOT), colour, TextDecoration.BOLD),
                Component.text(" "),
                Component.text("[View]", plugin.settings().highlight())
                        .clickEvent(ClickEvent.openUrl(lookup.profileUrl()))
                        .hoverEvent(HoverEvent.showText(Component.text("Open their Sentinel-Database profile"))));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.isStaff(online)) plugin.tell(online, message);
        }
        plugin.getLogger().warning(name + " joined with " + reports + " on Sentinel-Database (threat " + lookup.threat() + ")");
        if (known) plugin.discord().known(name, id, lookup);
    }

    /** The flag log and player info that back up a report. */
    static void addProof(JsonObject body, Evidence.Snapshot proof) {
        body.addProperty("client_brand", proof.clientBrand());
        if (proof.bedrock() != null) addBedrock(body, proof.bedrock());
        body.addProperty("ping", proof.ping());
        body.addProperty("tps", proof.tps());
        JsonObject totals = new JsonObject();
        proof.totals().forEach((check, total) -> totals.addProperty(check.label, total));
        body.add("totals", totals);
        JsonArray entries = new JsonArray();
        for (Evidence.Entry e : proof.entries()) {
            JsonObject row = new JsonObject();
            row.addProperty("time", java.time.Instant.ofEpochMilli(e.time()).toString());
            row.addProperty("check", e.check().label);
            row.addProperty("details", e.details());
            row.addProperty("flag", e.flag());
            row.addProperty("ping", e.ping());
            row.addProperty("tps", e.tps());
            row.addProperty("world", e.world());
            row.addProperty("mode", e.gameMode());
            entries.add(row);
        }
        body.add("evidence", entries);
    }

    /** Bedrock players get Bedrock reports, found by their Xbox gamertag and XUID. */
    static void addBedrock(JsonObject body, Bedrock.Info info) {
        body.addProperty("edition", "bedrock");
        if (info.gamertag() != null) body.addProperty("gamertag", info.gamertag());
        if (info.xuid() != null) body.addProperty("xuid", info.xuid());
        if (info.device() != null) body.addProperty("device", info.device());
        if (info.input() != null) body.addProperty("input", info.input());
    }

    static List<String> pretty(List<String> categories) {
        return categories.stream().map(c -> {
            String words = c.replace('_', ' ');
            return words.isEmpty() ? words : Character.toUpperCase(words.charAt(0)) + words.substring(1);
        }).toList();
    }

    private JsonObject base(String action) {
        JsonObject body = new JsonObject();
        body.addProperty("action", action);
        body.addProperty("plugin_version", plugin.getPluginMeta().getVersion());
        return body;
    }

    private static int number(JsonObject reply, String key) {
        return reply.has(key) ? reply.get(key).getAsInt() : 0;
    }

    /** Sends a request off the main thread. Gives null if the site couldn't be reached. */
    private CompletableFuture<JsonObject> post(Options options, JsonObject body) {
        return send(options, body, true);
    }

    private CompletableFuture<JsonObject> send(Options options, JsonObject body, boolean needsKey) {
        if (needsKey && !options.hasKey()) return CompletableFuture.completedFuture(null);
        String url = options.url() == null || options.url().isBlank() ? DEFAULT_URL : options.url().trim();
        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(15))
                    .header("Content-Type", "application/json")
                    .header("User-Agent", "Sentinel-AC/" + plugin.getPluginMeta().getVersion())
                    .header("X-Sentinel-Key", options.hasKey() ? options.apiKey().trim() : "")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("database.url in config.yml isn't a valid address.");
            return CompletableFuture.completedFuture(null);
        }
        return http.sendAsync(request, HttpResponse.BodyHandlers.ofString())
                .thenApply(response -> {
                    if (response.statusCode() == 401 || response.statusCode() == 403) {
                        plugin.getLogger().warning("Sentinel-Database turned down the server key. Check database.api-key in config.yml.");
                    }
                    try {
                        return JsonParser.parseString(response.body()).getAsJsonObject();
                    } catch (RuntimeException e) {
                        return null;
                    }
                })
                .exceptionally(error -> {
                    plugin.getLogger().warning("Couldn't reach Sentinel-Database: " + error.getMessage());
                    return null;
                });
    }
}
