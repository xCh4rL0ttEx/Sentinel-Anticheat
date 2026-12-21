package info.xcharlottex.sentinelanticheat

import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.Container
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.block.Action
import org.bukkit.event.block.BlockBreakEvent
import org.bukkit.event.block.BlockPlaceEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import java.util.UUID
import kotlin.math.roundToInt

/** Scaffold, nuker, ghost hand and x-ray. */
internal class WorldChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class Mining(val since: Long) {
        var stone = 0
        var veins = 0
        var lastOre: Location? = null
        var lastOreAt = 0L
    }

    private val mining = HashMap<UUID, Mining>()

    private val rareOres = setOf(
        Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE, Material.EMERALD_ORE,
        Material.DEEPSLATE_EMERALD_ORE, Material.ANCIENT_DEBRIS)

    private fun on(check: Check, player: Player) =
        plugin.settings().on(check) && !plugin.canBypass(player) && player.gameMode != GameMode.CREATIVE

    private fun num(path: String, fallback: Double) = plugin.settings().num(path, fallback)

    /** Degrees between where they're looking and the middle of the block. */
    private fun angleTo(player: Player, block: Block): Double {
        val eye = player.eyeLocation
        val toBlock = block.location.add(0.5, 0.5, 0.5).toVector().subtract(eye.toVector())
        if (toBlock.length() < 1.5) return 0.0
        return Math.toDegrees(eye.direction.angle(toBlock).toDouble())
    }

    private fun lookingAt(player: Player, block: Block, maxAngle: Double): Boolean {
        val hit = player.rayTraceBlocks(6.0, FluidCollisionMode.NEVER)?.hitBlock
        return hit == block || angleTo(player, block) <= maxAngle
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onPlace(event: BlockPlaceEvent) {
        val player = event.player
        if (!on(Check.SCAFFOLD, player)) return
        val against = event.blockAgainst
        // stacking slabs or snow, or scaffolding growing up
        if (against == event.blockPlaced || event.blockPlaced.type == Material.SCAFFOLDING) return
        if (!lookingAt(player, against, num("scaffold.max-angle", 60.0))) {
            flags.strike(player, Check.SCAFFOLD, "placed a block ${angleTo(player, against).roundToInt()} degrees away from where they were looking")
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBreak(event: BlockBreakEvent) {
        val player = event.player
        val block = event.block
        if (on(Check.NUKER, player) && !lookingAt(player, block, num("nuker.max-angle", 50.0))) {
            flags.strike(player, Check.NUKER, "broke a block ${angleTo(player, block).roundToInt()} degrees away from where they were looking")
        }
        if (on(Check.XRAY, player)) countMining(player, block)
    }

    // x-ray players tunnel straight to ores, so they find veins after very little stone
    private fun countMining(player: Player, block: Block) {
        val now = System.currentTimeMillis()
        val window = (num("xray.window-minutes", 30.0) * 60_000).toLong()
        var stats = mining.getOrPut(player.uniqueId) { Mining(now) }
        if (now - stats.since > window) {
            stats = Mining(now)
            mining[player.uniqueId] = stats
        }
        val type = block.type
        if (Tag.BASE_STONE_OVERWORLD.isTagged(type) || Tag.BASE_STONE_NETHER.isTagged(type)) {
            stats.stone++
            return
        }
        if (type !in rareOres) return
        val last = stats.lastOre
        val sameVein = last != null && last.world == block.world && last.distance(block.location) <= 4 && now - stats.lastOreAt < 60_000
        stats.lastOre = block.location
        stats.lastOreAt = now
        if (sameVein) return
        stats.veins++

        val minVeins = num("xray.min-veins", 4.0).toInt()
        val perVein = stats.stone.toDouble() / stats.veins
        if (stats.veins >= minVeins && perVein < num("xray.max-stone-per-vein", 60.0)) {
            flags.strike(player, Check.XRAY, "found ${stats.veins} rare ore veins while mining only ${stats.stone} stone")
            mining[player.uniqueId] = Mining(now)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onOpen(event: PlayerInteractEvent) {
        if (event.action != Action.RIGHT_CLICK_BLOCK) return
        val player = event.player
        val block = event.clickedBlock ?: return
        if (block.getState(false) !is Container || !on(Check.GHOST_HAND, player)) return
        val hit = player.rayTraceBlocks(6.0, FluidCollisionMode.NEVER)?.hitBlock ?: return
        if (hit == block || !hit.type.isOccluding) return
        // a solid block sits between them and what they opened
        val eye = player.eyeLocation
        val toHit = hit.location.add(0.5, 0.5, 0.5).distance(eye)
        val toBlock = block.location.add(0.5, 0.5, 0.5).distance(eye)
        if (toHit < toBlock - 0.7) {
            flags.strike(player, Check.GHOST_HAND, "opened a ${block.type.name.lowercase().replace('_', ' ')} through a wall")
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        mining.remove(event.player.uniqueId)
    }
}
