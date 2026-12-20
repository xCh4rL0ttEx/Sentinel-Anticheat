package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/** Kicks or bans players who get too many flags in a short time. */
final class Punishments {

    enum Action { NONE, KICK, BAN }

    /** The punishment settings from config.yml. */
    record Rules(boolean enabled, long windowMillis, int kickAt, int banAt, Duration banLength,
                 boolean punishStaff, String kickMessage, String banMessage) {
    }

    private final SentinelAnticheat plugin;
    // kept when players leave, so rejoining doesn't reset the count
    private final RecentTimes<UUID> recent = new RecentTimes<>();

    Punishments(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    /** What to do once someone has this many flags in the window. 0 turns a step off. */
    static Action decide(int flags, int kickAt, int banAt) {
        if (banAt > 0 && flags >= banAt) return Action.BAN;
        if (kickAt > 0 && flags >= kickAt) return Action.KICK;
        return Action.NONE;
    }

    /** Reads lengths like 30m, 12h, 7d or 2w. Anything else, like "forever", means no end. */
    static Duration length(String text) {
        if (text == null) return null;
        String s = text.trim().toLowerCase(Locale.ROOT);
        if (s.length() < 2) return null;
        long amount;
        try {
            amount = Long.parseLong(s.substring(0, s.length() - 1));
        } catch (NumberFormatException e) {
            return null;
        }
        if (amount <= 0) return null;
        return switch (s.charAt(s.length() - 1)) {
            case 'm' -> Duration.ofMinutes(amount);
            case 'h' -> Duration.ofHours(amount);
            case 'd' -> Duration.ofDays(amount);
            case 'w' -> Duration.ofDays(amount * 7);
            default -> null;
        };
    }

    /** "7 days", "12 hours" or "forever", for messages. */
    static String describe(Duration length) {
        if (length == null) return "forever";
        long minutes = length.toMinutes();
        if (minutes % (60 * 24 * 7) == 0) return plural(minutes / (60 * 24 * 7), "week");
        if (minutes % (60 * 24) == 0) return plural(minutes / (60 * 24), "day");
        if (minutes % 60 == 0) return plural(minutes / 60, "hour");
        return plural(minutes, "minute");
    }

    private static String plural(long n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    /** Called every time a player gets a flag. */
    void flagged(UUID id, String name) {
        Rules rules = plugin.settings().punishments();
        if (!rules.enabled()) return;
        Player online = Bukkit.getPlayer(id);
        if (online != null && !rules.punishStaff() && plugin.isStaff(online)) return;

        int count = recent.add(id, System.currentTimeMillis(), rules.windowMillis());
        Action action = decide(count, rules.kickAt(), rules.banAt());
        if (action == Action.NONE) return;
        if (action == Action.BAN) recent.clear(id);

        String why = count + " flags in " + describe(Duration.ofMillis(rules.windowMillis()));
        // wait a tick so it doesn't happen in the middle of a check
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (action == Action.KICK) kick(id, name, rules, why);
            else ban(id, name, rules, why);
        });
    }

    private void kick(UUID id, String name, Rules rules, String why) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return;
        player.kick(Component.textOfChildren(plugin.settings().tag(), Component.newline(), Component.text(rules.kickMessage())));
        tellStaff(name, "was kicked by Sentinel-AC (" + why + ").");
    }

    private void ban(UUID id, String name, Rules rules, String why) {
        String reason = "[Sentinel-AC] " + rules.banMessage();
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.ban(reason, rules.banLength(), "Sentinel-AC", true);
        } else {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
            offline.ban(reason, rules.banLength(), "Sentinel-AC");
        }
        String forHow = rules.banLength() == null ? "forever" : "for " + describe(rules.banLength());
        tellStaff(name, "was banned " + forHow + " by Sentinel-AC (" + why + ").");
    }

    private void tellStaff(String name, String what) {
        Component message = Component.textOfChildren(
                Component.text(name).decorate(TextDecoration.BOLD),
                Component.text(" " + what));
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.isStaff(online)) plugin.tell(online, message);
        }
        plugin.getLogger().warning(name + " " + what);
    }
}
