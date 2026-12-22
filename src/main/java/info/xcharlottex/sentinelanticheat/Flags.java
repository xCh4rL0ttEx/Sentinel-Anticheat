package info.xcharlottex.sentinelanticheat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Turns strikes into flags, saves them and tells staff. */
final class Flags {

    private record Key(UUID player, Check check) {
    }

    private final SentinelAnticheat plugin;
    private final Punishments punishments;
    private final RecentTimes<Key> strikes = new RecentTimes<>();
    private final Map<Key, Long> lastAlert = new HashMap<>();

    Flags(SentinelAnticheat plugin, Punishments punishments) {
        this.plugin = plugin;
        this.punishments = punishments;
    }

    /** One strike could just be lag, so it takes a few to make a flag. */
    void strike(Player player, Check check, String details) {
        if (!plugin.bedrock().checks(player, check)) return;
        // staff watching a replay are moved around by the plugin itself
        if (plugin.replayViewer().watching(player)) return;
        Settings.Rule rule = plugin.settings().rules().get(check);
        Key key = new Key(player.getUniqueId(), check);
        long now = System.currentTimeMillis();
        boolean flag = strikes.add(key, now, rule.windowMillis()) >= rule.strikes();
        plugin.evidence().add(player, check, details, flag);
        plugin.staffTools().detected(player, check, details, flag);
        plugin.replays().detected(player, check, details, flag);
        plugin.setbacks().pull(player, check);
        if (!flag) return;
        plugin.replays().capture(player, check, details);

        strikes.clear(key);
        int total = save(player, check);
        String spared = punishments.flagged(player.getUniqueId(), player.getName(), check);

        Long last = lastAlert.get(key);
        if (last != null && now - last < plugin.settings().alertCooldown()) return;
        lastAlert.put(key, now);
        alert(player, check, details, total, spared);
    }

    /** Saved on the player, so flags are kept after they leave. */
    private int save(Player player, Check check) {
        PersistentDataContainer data = player.getPersistentDataContainer();
        int total = total(plugin, data, check) + 1;
        data.set(key(plugin, check), PersistentDataType.INTEGER, total);
        return total;
    }

    static int total(SentinelAnticheat plugin, PersistentDataContainerView data, Check check) {
        return data.getOrDefault(key(plugin, check), PersistentDataType.INTEGER, 0);
    }

    private static NamespacedKey key(SentinelAnticheat plugin, Check check) {
        return new NamespacedKey(plugin, "flags_" + check.path);
    }

    private void alert(Player player, Check check, String details, int total, String spared) {
        String end = " (" + details + "). Total: " + total;
        // says why there was no kick or ban, so it doesn't look broken
        Component note = spared == null ? Component.empty()
                : Component.text(" Not punished: " + spared + ".", NamedTextColor.GRAY);
        Component message = Component.textOfChildren(
                Component.text(player.getName()).decorate(TextDecoration.BOLD),
                Component.text(" flagged for "),
                Component.text(check.label, plugin.settings().highlight()),
                Component.text(end), note);
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.isStaff(online)) plugin.tell(online, message);
        }
        plugin.getLogger().warning(player.getName() + " flagged for " + check.label + end);
        plugin.discord().flag(player.getName(), player.getUniqueId(), check.label, details, total);
    }

    /** Wipes a player's saved flags. */
    void clear(Player player) {
        for (Check check : Check.values()) player.getPersistentDataContainer().remove(key(plugin, check));
        punishments.forget(player.getUniqueId());
        forget(player.getUniqueId());
    }

    static int total(SentinelAnticheat plugin, PersistentDataContainerView data) {
        int sum = 0;
        for (Check check : Check.values()) sum += total(plugin, data, check);
        return sum;
    }

    void forget(UUID player) {
        for (Check check : Check.values()) {
            Key key = new Key(player, check);
            strikes.clear(key);
            lastAlert.remove(key);
        }
    }
}
