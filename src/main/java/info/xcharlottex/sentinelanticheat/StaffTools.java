package info.xcharlottex.sentinelanticheat;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.time.Duration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Freeze, spectate and verbose: tools for staff checking out a suspect. */
final class StaffTools implements Listener {

    private final SentinelAnticheat plugin;
    private final Map<UUID, String> frozen = new HashMap<>();
    // watcher -> the player they're watching in verbose mode
    private final Map<UUID, UUID> verbose = new HashMap<>();
    private final Set<UUID> spectating = new HashSet<>();
    private final NamespacedKey returnKey;
    private final NamespacedKey modeKey;

    StaffTools(SentinelAnticheat plugin) {
        this.plugin = plugin;
        this.returnKey = new NamespacedKey(plugin, "spectate_return");
        this.modeKey = new NamespacedKey(plugin, "spectate_mode");
    }

    void start() {
        // reminds frozen players every few seconds
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID id : frozen.keySet()) {
                Player player = Bukkit.getPlayer(id);
                if (player != null) showFrozen(player);
            }
        }, 40L, 60L);
    }

    void stop() {
        for (UUID id : new HashSet<>(spectating)) {
            Player player = Bukkit.getPlayer(id);
            if (player != null) stopSpectating(player);
        }
    }

    // ---- freeze ----

    boolean isFrozen(Player player) {
        return frozen.containsKey(player.getUniqueId());
    }

    /** Freezes or unfreezes. Returns true if they're now frozen. */
    boolean toggleFreeze(Player target, String by) {
        if (frozen.remove(target.getUniqueId()) != null) {
            target.clearTitle();
            plugin.tell(target, Component.text("You've been unfrozen. Thanks for waiting.", NamedTextColor.GREEN));
            tellStaff(Component.text(target.getName() + " was unfrozen by " + by + "."));
            return false;
        }
        frozen.put(target.getUniqueId(), by);
        target.setVelocity(new org.bukkit.util.Vector());
        showFrozen(target);
        tellStaff(Component.text(target.getName() + " was frozen by " + by + "."));
        return true;
    }

    private void showFrozen(Player player) {
        player.showTitle(Title.title(
                Component.text("You've been frozen", NamedTextColor.RED, TextDecoration.BOLD),
                Component.text("Staff are checking you. Don't log out.", NamedTextColor.GRAY),
                Title.Times.times(Duration.ZERO, Duration.ofSeconds(4), Duration.ofMillis(500))));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenMove(PlayerMoveEvent event) {
        if (!isFrozen(event.getPlayer())) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        // they can still look around
        if (from.getX() != to.getX() || from.getY() != to.getY() || from.getZ() != to.getZ()) {
            Location stay = from.clone();
            stay.setYaw(to.getYaw());
            stay.setPitch(to.getPitch());
            event.setTo(stay);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenHit(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Player player && isFrozen(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenHurt(EntityDamageEvent event) {
        // no one can hurt them while staff have them held
        if (event.getEntity() instanceof Player player && isFrozen(player)) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenBreak(BlockBreakEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenPlace(BlockPlaceEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onFrozenUse(PlayerInteractEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenDrop(PlayerDropItemEvent event) {
        if (isFrozen(event.getPlayer())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onFrozenInventory(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player && isFrozen(player)) event.setCancelled(true);
    }

    // ---- spectate ----

    boolean isSpectating(Player staff) {
        return spectating.contains(staff.getUniqueId());
    }

    /** Puts staff in spectator mode on the target. Where they were is saved so it survives a restart. */
    void spectate(Player staff, Player target) {
        enterSpectator(staff);
        staff.teleport(target.getLocation());
        plugin.tell(staff, Component.textOfChildren(
                Component.text("Watching " + target.getName() + ". "),
                Component.text("[Stop]", plugin.settings().highlight())
                        .clickEvent(net.kyori.adventure.text.event.ClickEvent.runCommand("/sentinel back"))));
    }

    /** Switches staff to spectator, remembering where they were and their game mode. */
    void enterSpectator(Player staff) {
        PersistentDataContainer data = staff.getPersistentDataContainer();
        if (!isSpectating(staff)) {
            data.set(returnKey, PersistentDataType.STRING, saveLocation(staff.getLocation()));
            data.set(modeKey, PersistentDataType.STRING, staff.getGameMode().name());
            spectating.add(staff.getUniqueId());
        }
        staff.setGameMode(GameMode.SPECTATOR);
    }

    /** Puts staff back where they were. Returns false if they weren't spectating. */
    boolean stopSpectating(Player staff) {
        PersistentDataContainer data = staff.getPersistentDataContainer();
        String saved = data.get(returnKey, PersistentDataType.STRING);
        String mode = data.get(modeKey, PersistentDataType.STRING);
        spectating.remove(staff.getUniqueId());
        if (saved == null) return false;
        data.remove(returnKey);
        data.remove(modeKey);
        Location back = loadLocation(saved);
        if (back != null) staff.teleport(back);
        try {
            staff.setGameMode(mode == null ? GameMode.SURVIVAL : GameMode.valueOf(mode));
        } catch (IllegalArgumentException e) {
            staff.setGameMode(GameMode.SURVIVAL);
        }
        return true;
    }

    private static String saveLocation(Location at) {
        return at.getWorld().getName() + ";" + at.getX() + ";" + at.getY() + ";" + at.getZ() + ";" + at.getYaw() + ";" + at.getPitch();
    }

    private static Location loadLocation(String text) {
        String[] parts = text.split(";");
        if (parts.length != 6 || Bukkit.getWorld(parts[0]) == null) return null;
        try {
            return new Location(Bukkit.getWorld(parts[0]), Double.parseDouble(parts[1]), Double.parseDouble(parts[2]),
                    Double.parseDouble(parts[3]), Float.parseFloat(parts[4]), Float.parseFloat(parts[5]));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // ---- verbose ----

    /** Starts or stops showing every detection for a player. Returns true if it's now on. */
    boolean toggleVerbose(Player staff, Player target) {
        if (target == null || target.getUniqueId().equals(verbose.get(staff.getUniqueId()))) {
            verbose.remove(staff.getUniqueId());
            return false;
        }
        verbose.put(staff.getUniqueId(), target.getUniqueId());
        return true;
    }

    UUID watching(Player staff) {
        return verbose.get(staff.getUniqueId());
    }

    /** Called on every detection, before it counts towards a flag. */
    void detected(Player player, Check check, String details, boolean flag) {
        if (verbose.isEmpty()) return;
        Component line = Component.textOfChildren(
                Component.text("[V] ", NamedTextColor.DARK_GRAY),
                Component.text(player.getName() + " "),
                Component.text(check.label, flag ? NamedTextColor.RED : plugin.settings().highlight()),
                Component.text(" " + details, NamedTextColor.GRAY),
                Component.text(" (" + plugin.lag().ping(player) + "ms)", NamedTextColor.DARK_GRAY),
                flag ? Component.text(" FLAG", NamedTextColor.RED, TextDecoration.BOLD) : Component.empty());
        for (Map.Entry<UUID, UUID> entry : verbose.entrySet()) {
            if (!entry.getValue().equals(player.getUniqueId())) continue;
            Player staff = Bukkit.getPlayer(entry.getKey());
            if (staff != null) staff.sendMessage(line);
        }
    }

    // ---- joining and leaving ----

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        // the server went down while they were spectating
        if (player.getPersistentDataContainer().has(returnKey)) {
            Bukkit.getScheduler().runTask(plugin, () -> stopSpectating(player));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID id = player.getUniqueId();
        if (isSpectating(player)) stopSpectating(player);
        verbose.remove(id);
        verbose.values().removeIf(id::equals);
        String by = frozen.remove(id);
        if (by != null) {
            tellStaff(Component.text(player.getName() + " logged out while frozen by " + by + ".", NamedTextColor.RED));
            plugin.discord().frozenLeft(player.getName(), id, by);
        }
    }

    private void tellStaff(Component message) {
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (plugin.isStaff(online)) plugin.tell(online, message);
        }
        plugin.getLogger().info(net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(message));
    }
}
