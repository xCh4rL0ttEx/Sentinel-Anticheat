package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.BanEntry;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerKickEvent;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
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

    /** Called every time a player gets a flag. Returns why nothing happened, or null. */
    String flagged(UUID id, String name, Check check) {
        Rules rules = plugin.settings().punishments();
        if (!rules.enabled()) return "punishments are off";
        Player online = Bukkit.getPlayer(id);
        if (online != null && !rules.punishStaff() && plugin.isStaff(online)) return "staff aren't punished";

        int count = recent.add(id, System.currentTimeMillis(), rules.windowMillis());
        Action action = decide(plugin.settings().rules().get(check).action(), count, rules.banAt());
        if (action == Action.ALERT) return null;
        if (action == Action.BAN) recent.clear(id);

        boolean repeat = rules.banAt() > 0 && count >= rules.banAt();
        String why = repeat ? count + " flags in " + describe(Duration.ofMillis(rules.windowMillis())) : check.label;
        String reason = repeat ? "Repeated cheating (" + count + " flags)" : check.label;
        // wait a tick so it doesn't happen in the middle of a check
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (action == Action.KICK) {
                kick(id, name, reason, "Sentinel-AC (" + why + ")");
            } else {
                // grab the proof before the kick, the player is gone after it
                Player target = Bukkit.getPlayer(id);
                Evidence.Snapshot proof = target == null ? null : plugin.evidence().take(target);
                Replays.Replay film = target == null ? null : plugin.replays().snapshot(target, check.label, reason);
                ban(id, name, reason, "Sentinel-AC (" + why + ")");
                String length = rules.banLength() == null ? "forever" : describe(rules.banLength());
                plugin.database().reportBan(id, name, check, count, length, proof, film);
                plugin.evidence().forget(id);
            }
        });
        return null;
    }

    /** Kicks a player now. Returns false if they're not online. */
    boolean kick(UUID id, String name, String reason, String by) {
        Player player = Bukkit.getPlayer(id);
        if (player == null) return false;
        player.kick(screen(false, reason, null), PlayerKickEvent.Cause.KICK_COMMAND);
        tellStaff(name, "was kicked by " + by + ".");
        plugin.discord().kick(name, id, by);
        return true;
    }

    /** Bans a player now, online or not, for the configured length. */
    void ban(UUID id, String name, String reason, String by) {
        Rules rules = plugin.settings().punishments();
        // the ban list keeps a plain reason, players see the coloured screen
        String saved = REASON_PREFIX + reason;
        Player player = Bukkit.getPlayer(id);
        if (player != null) {
            player.ban(saved, rules.banLength(), SOURCE, false);
            Date ends = rules.banLength() == null ? null : Date.from(Instant.now().plus(rules.banLength()));
            player.kick(screen(true, reason, ends), PlayerKickEvent.Cause.BANNED);
        } else {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(id);
            offline.ban(saved, rules.banLength(), SOURCE);
        }
        String forHow = rules.banLength() == null ? "forever" : "for " + describe(rules.banLength());
        tellStaff(name, "was banned " + forHow + " by " + by + ".");
        plugin.discord().ban(name, id, by, forHow);
    }

    static final String SOURCE = "Sentinel-AC";
    static final String REASON_PREFIX = "Sentinel-AC: ";
    private static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm z", Locale.UK);

    /** The kick or ban screen. ends is null for kicks and bans that never end. */
    Component screen(boolean ban, String reason, Date ends) {
        Rules rules = plugin.settings().punishments();
        List<Component> lines = new ArrayList<>();
        lines.add(plugin.settings().tag());
        lines.add(Component.empty());
        lines.add(Component.text(ban ? "You have been banned" : "You have been kicked",
                ban ? NamedTextColor.RED : NamedTextColor.GOLD, TextDecoration.BOLD));
        lines.add(Component.empty());
        lines.add(Component.textOfChildren(Component.text("Reason: ", NamedTextColor.GRAY),
                Component.text(reason, NamedTextColor.WHITE)));
        if (ban) {
            lines.add(ends == null
                    ? Component.textOfChildren(Component.text("Length: ", NamedTextColor.GRAY), Component.text("Forever", NamedTextColor.RED))
                    : Component.textOfChildren(Component.text("Ends: ", NamedTextColor.GRAY),
                            Component.text(WHEN.format(ends.toInstant().atZone(ZoneId.systemDefault())), NamedTextColor.WHITE)));
        }
        String message = (ban ? rules.banMessage() : rules.kickMessage()).replace("{check}", reason);
        if (!message.isBlank()) {
            lines.add(Component.empty());
            lines.add(MiniMessage.miniMessage().deserialize(message).colorIfAbsent(NamedTextColor.GRAY));
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    /** Shows the coloured ban screen to banned players trying to join, instead of the plain one. */
    Component joinScreen(BanEntry<?> entry) {
        String reason = entry.getReason() == null ? "Cheating" : entry.getReason();
        if (reason.startsWith(REASON_PREFIX)) reason = reason.substring(REASON_PREFIX.length());
        // bans from older versions saved the whole message
        if (reason.startsWith("[Sentinel-AC] ")) reason = reason.substring("[Sentinel-AC] ".length());
        return screen(true, reason, entry.getExpiration());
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
