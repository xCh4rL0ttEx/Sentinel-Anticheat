package info.xcharlottex.sentinelanticheat

import io.papermc.paper.event.player.PrePlayerAttackEntityEvent
import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID

/** The fast place and auto clicker checks. Both count things per second. */
internal class ActionChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private val places = HashMap<UUID, ArrayDeque<Long>>()
    private val attacks = HashMap<UUID, ArrayDeque<Long>>()

    /** Adds one and returns how many happened in the last second. */
    private fun count(map: HashMap<UUID, ArrayDeque<Long>>, player: Player): Int {
        val now = System.currentTimeMillis()
        val times = map.getOrPut(player.uniqueId) { ArrayDeque() }
        while (times.isNotEmpty() && now - times.first() >= 1000) times.removeFirst()
        times.addLast(now)
        return times.size
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlace(event: BlockPlaceEvent) {
        val player = event.player
        if (!plugin.settings().on(Check.FAST_PLACE) || plugin.canBypass(player) || player.gameMode == GameMode.CREATIVE) return
        val placed = count(places, player)
        if (placed > plugin.settings().maxPlacePerSecond()) {
            places[player.uniqueId]?.clear()
            flags.strike(player, Check.FAST_PLACE, "placed $placed blocks in a second")
        }
    }

    // fires for every attack the client sends, even ones that do no damage
    @EventHandler(priority = EventPriority.MONITOR)
    fun onAttack(event: PrePlayerAttackEntityEvent) {
        val player = event.player
        if (!plugin.settings().on(Check.AUTO_CLICKER) || plugin.canBypass(player)) return
        val cps = count(attacks, player)
        if (cps > plugin.settings().maxCps()) {
            attacks[player.uniqueId]?.clear()
            flags.strike(player, Check.AUTO_CLICKER, "attacked $cps times in a second")
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        places.remove(event.player.uniqueId)
        attacks.remove(event.player.uniqueId)
    }
}
