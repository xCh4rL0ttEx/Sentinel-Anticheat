package info.xcharlottex.sentinelanticheat

import org.bukkit.Bukkit
import org.bukkit.entity.Boat
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.vehicle.VehicleExitEvent
import java.util.Locale
import java.util.UUID

/** The boat fly check. Boats can't fly, so one in the air should fall. */
internal class VehicleChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State(var lastY: Double, var floating: Int = 0)

    private val states = HashMap<UUID, State>()

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 20L, TICKS)
    }

    private fun tick() {
        if (!plugin.settings().on(Check.BOAT_FLY)) return
        for (player in Bukkit.getOnlinePlayers()) {
            val boat = player.vehicle as? Boat
            // only the driver steers the boat
            if (boat == null || boat.passengers.firstOrNull() != player || plugin.canBypass(player)) {
                states.remove(player.uniqueId)
                continue
            }
            val y = boat.location.y
            val state = states.getOrPut(player.uniqueId) { State(y) }
            state.floating = when {
                Surroundings.holdsUpBoat(boat) -> 0
                y > state.lastY - 0.05 -> state.floating + TICKS.toInt()
                else -> 0
            }
            state.lastY = y
            if (state.floating > plugin.settings().boatAirTicks()) {
                flags.strike(player, Check.BOAT_FLY, String.format(Locale.ROOT, "boat floated for %.1f seconds", state.floating / 20.0))
                state.floating = 0
            }
        }
    }

    @EventHandler
    fun onExit(event: VehicleExitEvent) {
        (event.exited as? Player)?.let { states.remove(it.uniqueId) }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }

    private companion object {
        const val TICKS = 2L
    }
}
