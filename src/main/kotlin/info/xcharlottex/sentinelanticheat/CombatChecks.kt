package info.xcharlottex.sentinelanticheat

import org.bukkit.FluidCollisionMode
import org.bukkit.GameMode
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.math.roundToInt

/** The killaura check: too many targets, hitting behind them, through walls, or snapping onto targets. */
internal class CombatChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class Turn(var degrees: Double = 0.0, var at: Long = 0L)

    private val hits = HashMap<UUID, ArrayDeque<Pair<Long, UUID>>>()
    private val turns = HashMap<UUID, Turn>()

    // remember the last big turn, so a hit straight after it can be checked
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onLook(event: PlayerMoveEvent) {
        val from = event.from
        val to = event.to
        if (from.yaw == to.yaw && from.pitch == to.pitch) return
        val degrees = Math.toDegrees(from.direction.angle(to.direction).toDouble())
        if (degrees < SNAP_MIN) return
        turns.getOrPut(event.player.uniqueId) { Turn() }.apply {
            this.degrees = degrees
            this.at = System.currentTimeMillis()
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    fun onHit(event: EntityDamageByEntityEvent) {
        // sweep hits have their own cause, so they don't count
        if (event.cause != DamageCause.ENTITY_ATTACK) return
        val player = event.damager as? Player ?: return
        if (!plugin.settings().on(Check.KILLAURA) || plugin.canBypass(player) || player.gameMode == GameMode.CREATIVE) return
        val settings = plugin.settings()
        val target = event.entity
        val now = System.currentTimeMillis()

        // multi and switch aura
        val recent = hits.getOrPut(player.uniqueId) { ArrayDeque() }
        while (recent.isNotEmpty() && now - recent.first().first >= 1000) recent.removeFirst()
        recent.addLast(now to target.uniqueId)
        val targets = recent.map { it.second }.distinct().size
        if (targets > settings.maxTargets()) {
            recent.clear()
            return flags.strike(player, Check.KILLAURA, "hit $targets different targets in a second")
        }

        // touch players tap on targets without looking at them
        if (player.isInsideVehicle || plugin.bedrock().skipAim(player)) return
        val eye = player.eyeLocation
        val toTarget = nearestPoint(eye.toVector(), target.boundingBox).subtract(eye.toVector())
        if (toTarget.length() < CLOSE) return

        // aura without rotations hits things beside or behind them
        val angle = Math.toDegrees(eye.direction.angle(toTarget).toDouble())
        if (angle > settings.maxAngle()) {
            return flags.strike(player, Check.KILLAURA, "hit something ${angle.roundToInt()} degrees away from where they were looking")
        }

        // aura with rotations snaps the view onto the target right before hitting
        val turn = turns[player.uniqueId]
        if (turn != null && now - turn.at <= SNAP_WINDOW && turn.degrees > settings.maxSnap()) {
            val snapped = turn.degrees.roundToInt()
            turn.degrees = 0.0
            return flags.strike(player, Check.KILLAURA, "turned $snapped degrees in an instant right before a hit")
        }

        if (settings.killauraWalls() && behindWall(player, target)) {
            flags.strike(player, Check.KILLAURA, "hit something through a wall")
        }
    }

    /** True if every line from their eyes to the target is blocked. */
    private fun behindWall(player: Player, target: Entity): Boolean {
        val eye = player.eyeLocation
        val box = target.boundingBox
        val c = box.center
        val points = listOf(
            c,
            Vector(c.x, box.maxY - 0.1, c.z),
            Vector(c.x, box.minY + 0.1, c.z),
            Vector(box.minX + 0.05, c.y, c.z),
            Vector(box.maxX - 0.05, c.y, c.z),
            Vector(c.x, c.y, box.minZ + 0.05),
            Vector(c.x, c.y, box.maxZ - 0.05),
        )
        return points.all { point ->
            val line = point.clone().subtract(eye.toVector())
            val distance = line.length()
            if (distance < CLOSE) return false
            val hit = player.world.rayTraceBlocks(eye, line.normalize(), distance, FluidCollisionMode.NEVER, true)
            hit?.hitBlock != null
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        turns.remove(event.player.uniqueId)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        hits.remove(event.player.uniqueId)
        turns.remove(event.player.uniqueId)
    }

    private fun nearestPoint(from: Vector, box: BoundingBox) = Vector(
        from.x.coerceIn(box.minX, box.maxX),
        from.y.coerceIn(box.minY, box.maxY),
        from.z.coerceIn(box.minZ, box.maxZ),
    )

    private companion object {
        // right next to a target the angle isn't reliable
        const val CLOSE = 1.0
        // only turns this big are worth remembering
        const val SNAP_MIN = 45.0
        const val SNAP_WINDOW = 120L
    }
}
