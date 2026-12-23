package info.xcharlottex.sentinelanticheat;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Watches what players do and gives strikes. */
final class Checks implements Listener {

    private static final double NORMAL_REACH = 3;
    private static final long SWAP_MILLIS = 250;

    private final SentinelAnticheat plugin;
    private final Flags flags;
    private final RecentTimes<UUID> breaks = new RecentTimes<>();
    private final ChatHistory chat = new ChatHistory();
    private final Map<UUID, Long> spearPutAway = new HashMap<>();

    Checks(SentinelAnticheat plugin, Flags flags) {
        this.plugin = plugin;
        this.flags = flags;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onHit(EntityDamageByEntityEvent event) {
        // sweep hits and thorns have their own causes, so they don't count
        if (event.getCause() != DamageCause.ENTITY_ATTACK || !(event.getDamager() instanceof Player player)) return;
        Entity target = event.getEntity();
        if (skip(player, Check.REACH) || isCreative(player) || isMovingFast(player) || isMovingFast(target)) return;

        // measured against where the target was on the attacker's screen, not where the server has it now
        Vector eyes = player.getEyeLocation().toVector();
        double distance = Double.MAX_VALUE;
        for (BoundingBox box : plugin.lag().seenBoxes(player, target)) {
            distance = Math.min(distance, distanceToHitbox(eyes, box));
        }
        if (distance > reachLimit(player)) {
            flags.strike(player, Check.REACH, String.format(Locale.ROOT, "hit from %.1f blocks", distance));
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (skip(player, Check.FAST_BREAK) || isCreative(player)) return;

        int limit = plugin.settings().maxPerSecond();
        if (breaks.add(player.getUniqueId(), System.currentTimeMillis(), 1000) > limit) {
            breaks.clear(player.getUniqueId());
            flags.strike(player, Check.FAST_BREAK, "over " + limit + " blocks in a second");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String message = PlainTextComponentSerializer.plainText().serialize(event.originalMessage());
        long now = System.currentTimeMillis();
        if (!plugin.isEnabled()) return;
        // chat runs on another thread, so go back to the main one
        Bukkit.getScheduler().runTask(plugin, () -> checkChat(player, message, now));
    }

    private void checkChat(Player player, String message, long now) {
        if (!player.isOnline() || skip(player, Check.SPAM)) return;
        String problem = chat.add(player.getUniqueId(), message, now, plugin.settings().chat());
        if (problem != null) flags.strike(player, Check.SPAM, problem);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        breaks.clear(id);
        chat.clear(id);
        spearPutAway.remove(id);
        flags.forget(id);
    }

    private boolean skip(Player player, Check check) {
        return !plugin.settings().on(check) || plugin.canBypass(player);
    }

    private static boolean isCreative(Player player) {
        return player.getGameMode() == GameMode.CREATIVE;
    }

    /** Gliding and riding make positions unreliable. */
    private static boolean isMovingFast(Entity entity) {
        return entity.isInsideVehicle() || entity instanceof LivingEntity living && living.isGliding();
    }

    private double reachLimit(Player player) {
        Settings settings = plugin.settings();
        double limit = settings.maxDistance();
        AttributeInstance reach = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
        if (reach != null) limit += Math.max(0, reach.getValue() - NORMAL_REACH);
        limit += plugin.bedrock().extraReach(player);
        if (heldSpear(player)) limit += settings.spearExtra();
        return limit;
    }

    // a spear put away in the same moment as the hit still counts
    private boolean heldSpear(Player player) {
        if (isSpear(player.getInventory().getItemInMainHand())) return true;
        Long putAway = spearPutAway.get(player.getUniqueId());
        return putAway != null && System.currentTimeMillis() - putAway < SWAP_MILLIS;
    }

    private static boolean isSpear(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SPEAR");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwap(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (isSpear(player.getInventory().getItem(event.getPreviousSlot()))) {
            spearPutAway.put(player.getUniqueId(), System.currentTimeMillis());
        }
    }

    /** Distance to the closest edge of the target, not its middle. */
    static double distanceToHitbox(Vector from, BoundingBox box) {
        double x = Math.max(0, Math.max(box.getMinX() - from.getX(), from.getX() - box.getMaxX()));
        double y = Math.max(0, Math.max(box.getMinY() - from.getY(), from.getY() - box.getMaxY()));
        double z = Math.max(0, Math.max(box.getMinZ() - from.getZ(), from.getZ() - box.getMaxZ()));
        return Math.sqrt(x * x + y * y + z * z);
    }
}
