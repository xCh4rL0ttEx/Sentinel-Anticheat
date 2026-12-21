package info.xcharlottex.sentinelanticheat;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Checks GitHub for a newer release and tells staff when they join. */
final class UpdateChecker implements Listener {

    private static final String LATEST = "https://api.github.com/repos/xCh4rL0ttEx/Sentinel-Anticheat/releases/latest";
    private static final long EVERY_TICKS = 20L * 60 * 60 * 6;

    private final SentinelAnticheat plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private volatile String newer;
    private volatile String link;

    UpdateChecker(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    void start() {
        Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, this::check, 20L * 30, EVERY_TICKS);
    }

    private void check() {
        if (!plugin.settings().updateChecker()) return;
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(LATEST))
                    .timeout(Duration.ofSeconds(15))
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "Sentinel-AC/" + plugin.getPluginMeta().getVersion())
                    .GET().build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200) return;
            JsonObject release = JsonParser.parseString(response.body()).getAsJsonObject();
            String tag = release.get("tag_name").getAsString();
            if (isNewer(tag, plugin.getPluginMeta().getVersion())) {
                boolean first = newer == null || !newer.equals(tag);
                newer = tag;
                link = release.get("html_url").getAsString();
                if (first) plugin.getLogger().info("Sentinel-AC " + tag + " is out: " + link);
            }
        } catch (Exception ignored) {
            // no internet or GitHub is down, try again later
        }
    }

    /** True if the release tag is a later version than the one running. */
    static boolean isNewer(String tag, String running) {
        int[] a = parse(tag);
        int[] b = parse(running);
        for (int i = 0; i < 3; i++) {
            if (a[i] != b[i]) return a[i] > b[i];
        }
        return false;
    }

    private static int[] parse(String version) {
        String[] parts = version.replaceFirst("^[vV]", "").split("[.\\-+]");
        int[] numbers = new int[3];
        for (int i = 0; i < 3 && i < parts.length; i++) {
            try {
                numbers[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException e) {
                numbers[i] = 0;
            }
        }
        return numbers;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        if (newer == null || !plugin.isStaff(player)) return;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline()) return;
            plugin.tell(player, Component.textOfChildren(
                    Component.text("Sentinel-AC " + newer + " is out, this server has " + plugin.getPluginMeta().getVersion() + ". "),
                    Component.text("[Download]", plugin.settings().highlight()).clickEvent(ClickEvent.openUrl(link))));
        }, 60L);
    }
}
