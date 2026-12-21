package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.Locale;
import java.util.UUID;

/** Kicks or bans players when a check is sure, or when they keep getting flagged. */
final class Punishments {

    /** What a check does when it flags someone. ALERT only tells staff. */
    enum Action {
        ALERT, KICK, BAN;

        static Action from(String text, Action fallback) {
            if (text == null) return fallback;
            try {
                return valueOf(text.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return fallback;
            }
        }

        Action next() {
            return values()[(ordinal() + 1) % values().length];
        }

        String label() {
            return switch (this) {
                case ALERT -> "Alert staff";
                case KICK -> "Kick";
                case BAN -> "Ban";
            };
        }
    }

    /** The punishment settings from config.yml. */
    record Rules(boolean enabled, long windowMillis, int banAt, Duration banLength,
                 boolean punishStaff, String kickMessage, String banMessage) {
    }

    private final SentinelAnticheat plugin;
    // kept when players leave, so rejoining doesn't reset the count
    private final RecentTimes<UUID> recent = new RecentTimes<>();

    Punishments(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    /** The check's own action, or a ban once someone has too many flags in the window. 0 turns that off. */
    static Action decide(Action checkAction, int recentFlags, int banAt) {
        if (banAt > 0 && recentFlags >= banAt) return Action.BAN;
        return checkAction;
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
        if (minutes % (60 * 24) == 0) return plural(minutes / (60 * 24), "day");
        if (minutes % 60 == 0) return plural(minutes / 60, "hour");
        return plural(minutes, "minute");
    }

    private static String plural(long n, String word) {
        return n + " " + word + (n == 1 ? "" : "s");
    }

    /** Called every time a player gets a flag. */
    void flagged(UUID id, String name, Check check) {
        Rules rules = plugin.settings().punishments();
        if (!rules.enabled()) return;
        Player online = Bukkit.getPlayer(id);
        if (online != null && !rules.punishStaff() && plugin.isStaff(online)) return;

        int count = recent.add(id, System.currentTimeMillis(), rules.windowMillis());
        Action action = decide(plugin.settings().rules().get(check).action(), count, rules.banAt());
        if (action == Action.ALERT) return;
        if (action == Action.BAN) recent.clear(id);

        String why = rules.banAt() > 0 && count >= rules.banAt()
                ? count + " flags in " + describe(Duration.ofMillis(rules.windowMillis()))
                : check.label;
        // wait a tick so it doesn't happen in the middle of a check
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (action == Action.KICK) kick(id, name, check.label, "Sentinel-AC (" + why + ")");
            else ban(id, name, check.label, "Sentinel-AC (" + why + ")");
        });
    }

    /** Kicks a player now. Returns false if they're not online. */
    boolean kick(UUID id, String name, String reason, String by) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return false;
        String message = plugin.settings().punishments().kickMessage().replace("{check}", reason);
        player.kick(Component.textOfChildren(plugin.settings().tag(), Component.newline(), Component.text(message)));
        tellStaff(name, "was kicked by " + by + ".");
        plugin.discord().kick(name, id, by);
        return true;
    }

    /** Bans a player now, online or not, for the configured length. */
    void ban(UUID id, String name, String reason, String by) {
        Rules rules = plugin.settings().punishments();
        String message = "[Sentinel-AC] " + rules.banMessage().replace("{check}", reason);
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.ban(message, rules.banLength(), "Sentinel-AC", true);
        } else {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
            offline.ban(message, rules.banLength(), "Sentinel-AC");
        }
        String forHow = rules.banLength() == null ? "forever" : "for " + describe(rules.banLength());
        tellStaff(name, "was banned " + forHow + " by " + by + ".");
        plugin.discord().ban(name, id, by, forHow);
    }

    void forget(UUID id) {
        recent.clear(id);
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
