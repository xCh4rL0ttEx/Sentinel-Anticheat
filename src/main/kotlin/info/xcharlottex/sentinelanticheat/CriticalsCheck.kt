package info.xcharlottex.sentinelanticheat

import org.bukkit.GameMode
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.potion.PotionEffectType
import java.util.Locale
import java.util.UUID
import kotlin.math.max

/**
 * The criticals check. A real critical hit needs a jump or a fall.
 * Criticals hacks fake a tiny hop instead, so the player barely leaves the ground.
 */
internal class CriticalsCheck(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State(var groundY: Double, var highest: Double = 0.0)

    private val states = HashMap<UUID, State>()

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val y = event.to.y
        val state = states.getOrPut(event.player.uniqueId) { State(y) }
        @Suppress("DEPRECATION")
        if (event.player.isOnGround) {
            state.groundY = y
            state.highest = 0.0
        } else {
            state.highest = max(state.highest, y - state.groundY)
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHit(event: EntityDamageByEntityEvent) {
        if (!event.isCritical || event.cause != DamageCause.ENTITY_ATTACK) return
        val player = event.damager as? Player ?: return
        if (!plugin.settings().on(Check.CRITICALS) || plugin.canBypass(player) || isExempt(player)) return
        val state = states[player.uniqueId] ?: return

        if (FairPlay.steppedDown(player.location.y, state.groundY) || lowCeiling(player)) return

        // a jump goes up over a block and a real fall builds up fall distance
        val limit = plugin.settings().critMinHeight()
        if (state.highest < limit && player.fallDistance.toDouble() < limit) {
            flags.strike(player, Check.CRITICALS,
                String.format(Locale.ROOT, "critical hit after leaving the ground by only %.2f blocks", max(state.highest, player.fallDistance.toDouble())))
        }
    }

    // there's no room to jump properly in a tunnel, so real criticals look tiny there
    private fun lowCeiling(player: Player) =
        player.world.hasCollisionsIn(player.boundingBox.expand(-0.05, 0.0, -0.05, -0.05, 0.5, -0.05))

    private fun isExempt(player: Player): Boolean {
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return true
        if (player.allowFlight || player.isFlying || player.isGliding || player.isInsideVehicle) return true
        if (player.isClimbing || player.isInWater || player.isInLava || player.isSwimming) return true
        return player.hasPotionEffect(PotionEffectType.LEVITATION) || player.hasPotionEffect(PotionEffectType.SLOW_FALLING)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) {
        states[event.player.uniqueId] = State(event.to.y)
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }
}
