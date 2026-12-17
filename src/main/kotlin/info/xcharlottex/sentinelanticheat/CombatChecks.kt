package info.xcharlottex.sentinelanticheat

import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.math.roundToInt

/** The killaura check. */
internal class CombatChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private val hits = HashMap<UUID, ArrayDeque<Pair<Long, UUID>>>()

    @EventHandler(priority = EventPriority.MONITOR)
    fun onHit(event: EntityDamageByEntityEvent) {
        // sweep hits have their own cause, so they don't count
        if (event.cause != DamageCause.ENTITY_ATTACK) return
        val player = event.damager as? Player ?: return
        if (!plugin.settings().on(Check.KILLAURA) || plugin.canBypass(player) || player.gameMode == GameMode.CREATIVE) return
        val target = event.entity
        val now = System.currentTimeMillis()

        val recent = hits.getOrPut(player.uniqueId) { ArrayDeque() }
        while (recent.isNotEmpty() && now - recent.first().first >= 1000) recent.removeFirst()
        recent.addLast(now to target.uniqueId)
        val targets = recent.map { it.second }.distinct().size
        if (targets > plugin.settings().maxTargets()) {
            recent.clear()
            flags.strike(player, Check.KILLAURA, "hit $targets different targets in a second")
            return
        }

        if (player.isInsideVehicle) return
        val eye = player.eyeLocation
        val toTarget = nearestPoint(eye.toVector(), target.boundingBox).subtract(eye.toVector())
        if (toTarget.length() < CLOSE) return
        val angle = Math.toDegrees(eye.direction.angle(toTarget).toDouble())
        if (angle > plugin.settings().maxAngle()) {
            flags.strike(player, Check.KILLAURA, "hit something ${angle.roundToInt()} degrees away from where they were looking")
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        hits.remove(event.player.uniqueId)
    }

    private fun nearestPoint(from: Vector, box: BoundingBox) = Vector(
        from.x.coerceIn(box.minX, box.maxX),
        from.y.coerceIn(box.minY, box.maxY),
        from.z.coerceIn(box.minZ, box.maxZ),
    )

    private companion object {
        // right next to a target the angle isn't reliable
        const val CLOSE = 1.0
    }
}
