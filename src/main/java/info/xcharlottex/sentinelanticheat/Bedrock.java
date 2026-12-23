package info.xcharlottex.sentinelanticheat;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.lang.reflect.Method;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Spots Bedrock players joining through Geyser, and goes easier on checks that don't work for them. */
final class Bedrock implements Listener {

    /** How Bedrock players are checked. */
    enum Mode {
        LOOSE, OFF, FULL;

        static Mode from(String value) {
            try {
                return valueOf(value == null ? "LOOSE" : value.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                return LOOSE;
            }
        }
    }

    /** The bedrock settings from config.yml. */
    record Options(Mode mode, double extraReach, double speedLeeway) {
    }

    /** What we know about a Bedrock player. touch is true for phones and tablets. */
    record Info(String gamertag, String xuid, String device, String input) {

        boolean touch() {
            return "TOUCH".equalsIgnoreCase(input);
        }

        String describe() {
            String how = input == null ? "" : input.charAt(0) + input.substring(1).toLowerCase(Locale.ROOT).replace('_', ' ');
            if (device == null && how.isEmpty()) return "Bedrock";
            if (device == null) return "Bedrock, " + how;
            return "Bedrock, " + device + (how.isEmpty() ? "" : ", " + how);
        }
    }

    // Geyser's movement is translated from Bedrock's, so these can't be trusted for Bedrock players
    static final Set<Check> SKIPPED = EnumSet.of(
            Check.TIMER, Check.VELOCITY, Check.PHASE, Check.STEP, Check.NO_FALL, Check.JESUS, Check.SPIDER,
            Check.GLIDE, Check.HIGH_JUMP, Check.NO_SLOW, Check.FAST_LADDER, Check.IMPOSSIBLE_LOOK,
            Check.CRITICALS, Check.INVALID_MOVEMENT, Check.HORSE_FLY, Check.DAMAGE);

    // touch players tap on things without looking at them
    static final Set<Check> SKIPPED_ON_TOUCH = EnumSet.of(Check.SCAFFOLD, Check.NUKER, Check.GHOST_HAND);

    private final SentinelAnticheat plugin;
    private final Map<UUID, Info> players = new ConcurrentHashMap<>();

    Bedrock(SentinelAnticheat plugin) {
        this.plugin = plugin;
    }

    void start() {
        for (Player player : plugin.getServer().getOnlinePlayers()) remember(player);
    }

    Info info(Player player) {
        return players.get(player.getUniqueId());
    }

    boolean is(Player player) {
        return players.containsKey(player.getUniqueId());
    }

    /** Whether this check should run for this player. */
    boolean checks(Player player, Check check) {
        Info info = info(player);
        if (info == null) return true;
        return allowed(plugin.settings().bedrock().mode(), info.touch(), check);
    }

    static boolean allowed(Mode mode, boolean touch, Check check) {
        return switch (mode) {
            case OFF -> false;
            case FULL -> true;
            case LOOSE -> !SKIPPED.contains(check) && !(touch && SKIPPED_ON_TOUCH.contains(check));
        };
    }

    /** Whether to skip the killaura tests that need the player to be looking at the target. */
    boolean skipAim(Player player) {
        Info info = info(player);
        return info != null && info.touch() && plugin.settings().bedrock().mode() == Mode.LOOSE;
    }

    double extraReach(Player player) {
        return is(player) && plugin.settings().bedrock().mode() == Mode.LOOSE ? plugin.settings().bedrock().extraReach() : 0;
    }

    double speedLeeway(Player player) {
        return is(player) && plugin.settings().bedrock().mode() == Mode.LOOSE ? plugin.settings().bedrock().speedLeeway() : 1;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        remember(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        players.remove(event.getPlayer().getUniqueId());
    }

    private void remember(Player player) {
        Info info = lookUp(player.getUniqueId());
        if (info != null) players.put(player.getUniqueId(), info);
    }

    /** Asks Floodgate, then Geyser. Done by name, so neither is needed to run. */
    Info lookUp(UUID id) {
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object floodgate = api.getMethod("getInstance").invoke(null);
            if ((boolean) api.getMethod("isFloodgatePlayer", UUID.class).invoke(floodgate, id)) {
                Object player = api.getMethod("getPlayer", UUID.class).invoke(floodgate, id);
                return new Info(text(player, "getUsername", false), text(player, "getXuid", false),
                        text(player, "getDeviceOs", true), text(player, "getInputMode", false));
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // no Floodgate, try Geyser
        }
        try {
            Class<?> api = Class.forName("org.geysermc.geyser.api.GeyserApi");
            Object geyser = api.getMethod("api").invoke(null);
            Object connection = api.getMethod("connectionByUuid", UUID.class).invoke(geyser, id);
            if (connection != null) {
                return new Info(text(connection, "bedrockUsername", false), text(connection, "xuid", false),
                        text(connection, "platform", true), text(connection, "inputMode", false));
            }
            return null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // no Geyser on this server
        }
        // Floodgate gives Bedrock players ids that start with zeros, even if its API isn't there
        if (id.getMostSignificantBits() == 0) return new Info(null, null, null, null);
        return null;
    }

    /** Calls a method by name. readable uses the enum's display name, like Android instead of GOOGLE. */
    private static String text(Object from, String method, boolean readable) {
        try {
            Method m = from.getClass().getMethod(method);
            m.setAccessible(true);
            Object value = m.invoke(from);
            if (value == null) return null;
            String text = value instanceof Enum<?> e && !readable ? e.name() : value.toString();
            return text.isBlank() ? null : text;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
