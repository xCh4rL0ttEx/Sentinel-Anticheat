package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Everything read from config.yml. */
record Settings(
        String staffTag,
        String bypassTag,
        Component tag,
        TextColor highlight,
        long alertCooldown,
        Map<Check, Rule> rules,
        double maxDistance,
        double spearExtra,
        int maxPerSecond,
        ChatHistory.Limits chat,
        int maxAirTicks,
        double speedMultiplier,
        int maxTargets,
        double maxAngle,
        boolean killauraWalls,
        double maxSnap,
        double critMinHeight,
        int boatAirTicks,
        double noSlowMultiplier,
        int maxPlacePerSecond,
        int maxCps,
        Punishments.Rules punishments,
        Discord.Options discord,
        Database.Options database,
        Bedrock.Options bedrock,
        boolean setbacks,
        boolean updateChecker,
        ReplayOptions replays,
        FileConfiguration config) {

    /** The replays settings from config.yml. */
    record ReplayOptions(boolean enabled, int keepDays, int maxFiles) {
    }


    private static final TextColor SENTINEL_BLUE = TextColor.color(0x577BFF);

    /** How many strikes make a flag, and over how long. */
    record Rule(boolean enabled, int strikes, long windowMillis, Punishments.Action action) {
    }

    static Settings from(FileConfiguration config) {
        Map<Check, Rule> rules = new EnumMap<>(Check.class);
        for (Check check : Check.values()) {
            rules.put(check, new Rule(
                    config.getBoolean(check.path + ".enabled"),
                    Math.max(1, config.getInt(check.path + ".strikes")),
                    seconds(config, check.path + ".strike-window"),
                    Punishments.Action.from(config.getString(check.path + ".action"), Punishments.Action.KICK)));
        }
        TextColor highlight = TextColor.fromHexString(config.getString("highlight", ""));
        return new Settings(
                config.getString("staff-tag", ""),
                config.getString("bypass-tag", ""),
                MiniMessage.miniMessage().deserialize(config.getString("tag", "")),
                highlight == null ? SENTINEL_BLUE : highlight,
                seconds(config, "alert-cooldown"),
                rules,
                config.getDouble("reach.max-distance"),
                config.getDouble("reach.spear-extra"),
                Math.max(1, config.getInt("fast-break.max-per-second")),
                new ChatHistory.Limits(
                        Math.max(1, config.getInt("spam.max-messages")),
                        seconds(config, "spam.message-window"),
                        Math.max(1, config.getInt("spam.max-repeats")),
                        seconds(config, "spam.repeat-window")),
                (int) Math.max(5, Math.round(config.getDouble("fly.max-air-seconds") * 20)),
                Math.max(1.5, config.getDouble("speed.max-times-normal")),
                Math.max(2, config.getInt("killaura.max-targets")),
                Math.max(45, config.getDouble("killaura.max-angle")),
                config.getBoolean("killaura.through-walls", true),
                Math.max(45, config.getDouble("killaura.max-snap", 100)),
                Math.max(0.05, Math.min(1, config.getDouble("criticals.min-height"))),
                (int) Math.max(10, Math.round(config.getDouble("boat-fly.max-air-seconds") * 20)),
                Math.max(0.5, config.getDouble("no-slow.max-times-normal")),
                Math.max(5, config.getInt("fast-place.max-per-second")),
                Math.max(8, config.getInt("auto-clicker.max-cps")),
                new Punishments.Rules(
                        config.getBoolean("punishments.enabled"),
                        Math.max(60_000, Math.round(config.getDouble("punishments.window-minutes") * 60_000)),
                        Math.max(0, config.getInt("punishments.ban-at")),
                        Punishments.length(config.getString("punishments.ban-length")),
                        config.getBoolean("punishments.punish-staff"),
                        config.getString("punishments.kick-message", "Kicked for suspicious activity ({check})."),
                        config.getString("punishments.ban-message", "Banned for suspicious activity ({check}).")),
                new Discord.Options(
                        config.getBoolean("discord.enabled"),
                        config.getString("discord.webhook-url", ""),
                        config.getBoolean("discord.flags", true),
                        config.getBoolean("discord.kicks", true),
                        config.getBoolean("discord.bans", true),
                        config.getString("discord.username", "Sentinel-AC"),
                        config.getString("discord.avatar-url", ""),
                        config.getBoolean("discord.player-heads", true)),
                new Database.Options(
                        config.getBoolean("database.enabled"),
                        config.getString("database.api-key", ""),
                        config.getString("database.url", Database.DEFAULT_URL),
                        config.getBoolean("database.report-bans", true),
                        config.getBoolean("database.check-on-join", true),
                        config.getInt("database.alert-at", 1),
                        config.getBoolean("database.alert-pending", false),
                        config.getString("database.server-name", ""),
                        config.getString("database.server-address", ""),
                        config.getBoolean("database.block-known", true),
                        config.getInt("database.block-at", 1)),
                new Bedrock.Options(
                        Bedrock.Mode.from(config.getString("bedrock.mode", "loose")),
                        Math.max(0, config.getDouble("bedrock.extra-reach", 0.5)),
                        Math.max(1, config.getDouble("bedrock.speed-leeway", 1.2))),
                config.getBoolean("setbacks.enabled", true),
                config.getBoolean("update-checker", true),
                new ReplayOptions(
                        config.getBoolean("replays.enabled", true),
                        Math.max(1, config.getInt("replays.keep-days", 7)),
                        Math.max(5, config.getInt("replays.max-files", 200))),
                config);
    }

    /** A number from config.yml, for checks with their own settings. */
    double num(String path, double fallback) {
        return config.getDouble(path, fallback);
    }

    boolean on(Check check) {
        return rules.get(check).enabled();
    }

    List<String> running() {
        return Arrays.stream(Check.values()).filter(this::on).map(check -> check.label).toList();
    }

    private static long seconds(FileConfiguration config, String path) {
        return Math.round(config.getDouble(path) * 1000);
    }
}
