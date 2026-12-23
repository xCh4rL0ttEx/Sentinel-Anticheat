package info.xcharlottex.sentinelanticheat

import org.bukkit.GameMode
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.entity.EntityResurrectEvent
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerItemConsumeEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.ItemStack
import java.util.Locale
import java.util.UUID

/** Fast bow, fast eat and auto totem. */
internal class ItemChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private val shots = HashMap<UUID, ArrayDeque<Long>>()
    private val eatingSince = HashMap<UUID, Long>()
    private val poppedAt = HashMap<UUID, Long>()

    private fun on(check: Check, player: Player) =
        plugin.settings().on(check) && !plugin.canBypass(player) && player.gameMode != GameMode.CREATIVE

    private fun num(path: String, fallback: Double) = plugin.settings().num(path, fallback)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onShoot(event: EntityShootBowEvent) {
        val player = event.entity as? Player ?: return
        if (event.bow?.type != Material.BOW || !on(Check.FAST_BOW, player)) return
        val now = System.currentTimeMillis()
        val recent = shots.getOrPut(player.uniqueId) { ArrayDeque() }
        while (recent.isNotEmpty() && now - recent.first() >= 1000) recent.removeFirst()
        recent.addLast(now)
        val count = recent.size
        if (count > num("fast-bow.max-per-second", 3.0)) {
            recent.clear()
            flags.strike(player, Check.FAST_BOW, "shot $count arrows in a second")
        }
    }

    private fun isFood(item: ItemStack?) = item != null &&
        (item.type.isEdible || item.type == Material.POTION || item.type == Material.MILK_BUCKET || item.type == Material.HONEY_BOTTLE)

    // remember when they started eating
    @EventHandler(priority = EventPriority.MONITOR)
    fun onStartEating(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_AIR && event.action != Action.RIGHT_CLICK_BLOCK) return
        if (!isFood(event.item)) return
        val now = System.currentTimeMillis()
        val since = eatingSince[event.player.uniqueId]
        if (since == null || now - since > 3000) eatingSince[event.player.uniqueId] = now
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onEat(event: PlayerItemConsumeEvent) {
        val player = event.player
        val since = eatingSince.remove(player.uniqueId) ?: return
        // dried kelp is quicker to eat than everything else
        if (event.item.type == Material.DRIED_KELP || !on(Check.FAST_EAT, player)) return
        val took = (System.currentTimeMillis() - since) / 1000.0
        if (took < num("fast-eat.min-seconds", 1.2)) {
            flags.strike(player, Check.FAST_EAT, String.format(Locale.ROOT, "finished eating in %.2f seconds", took))
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTotemPop(event: EntityResurrectEvent) {
        val player = event.entity as? Player ?: return
        poppedAt[player.uniqueId] = System.currentTimeMillis()
    }

    private fun tooQuick(player: Player): Long? {
        val popped = poppedAt[player.uniqueId] ?: return null
        if (plugin.lag().stalled(player)) return null
        val took = FairPlay.reaction(System.currentTimeMillis() - popped, plugin.lag().ping(player)) ?: return null
        return if (took < num("auto-totem.min-millis", 150.0)) took else null
    }

    private fun isTotem(item: ItemStack?) = item?.type == Material.TOTEM_OF_UNDYING

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onInventory(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        if (!on(Check.AUTO_TOTEM, player)) return
        val toOffhand = (event.slot == OFFHAND_SLOT && (isTotem(event.cursor) || isTotem(event.currentItem))) ||
            (event.click == ClickType.SWAP_OFFHAND && isTotem(event.currentItem))
        if (!toOffhand) return
        val took = tooQuick(player) ?: return
        poppedAt.remove(player.uniqueId)
        flags.strike(player, Check.AUTO_TOTEM, "put a new totem in their offhand ${took}ms after seeing one pop")
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSwap(event: PlayerSwapHandItemsEvent) {
        val player = event.player
        if (!on(Check.AUTO_TOTEM, player) || !isTotem(event.offHandItem)) return
        val took = tooQuick(player) ?: return
        poppedAt.remove(player.uniqueId)
        flags.strike(player, Check.AUTO_TOTEM, "swapped a new totem into their offhand ${took}ms after seeing one pop")
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        val id = event.player.uniqueId
        shots.remove(id)
        eatingSince.remove(id)
        poppedAt.remove(id)
    }

    private companion object {
        const val OFFHAND_SLOT = 40
    }
}
