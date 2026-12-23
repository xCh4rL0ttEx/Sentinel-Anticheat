package info.xcharlottex.sentinelanticheat

import org.bukkit.Bukkit
import org.bukkit.entity.AbstractHorse
import org.bukkit.entity.Boat
import org.bukkit.entity.HappyGhast
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Pig
import org.bukkit.entity.Player
import org.bukkit.entity.Shulker
import org.bukkit.entity.Strider
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.vehicle.VehicleExitEvent
import org.bukkit.potion.PotionEffectType
import java.util.Locale
import java.util.UUID

/** The boat fly and horse fly checks. Neither can fly, so one in the air should fall. */
internal class VehicleChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State(var lastY: Double, var floating: Int = 0)

    private val states = HashMap<UUID, State>()
    private val mounts = HashMap<UUID, AirTime>()

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 20L, TICKS)
    }

    private fun tick() {
        checkBoats()
        checkMounts()
    }

    private fun checkMounts() {
        if (!plugin.settings().on(Check.HORSE_FLY)) return
        val most = (plugin.settings().num("horse-fly.max-air-seconds", 2.0) * 20).toInt()
        for (player in Bukkit.getOnlinePlayers()) {
            val mount = player.vehicle as? LivingEntity
            if (mount == null || !isWalker(mount) || mount.passengers.firstOrNull() != player || plugin.canBypass(player)) {
                mounts.remove(player.uniqueId)
                continue
            }
            val air = mounts.getOrPut(player.uniqueId) { AirTime() }
            if (plugin.lag().stalled(player) || canStayUp(mount, player)) {
                air.reset()
                continue
            }
            // slow falling mounts still drift down
            val drop = if (mount.hasPotionEffect(PotionEffectType.SLOW_FALLING)) AirTime.SLOW_DROP else AirTime.REAL_DROP
            if (air.tick(Surroundings.holdsUpBoat(mount), mount.location.y, TICKS.toInt(), most, drop)) {
                flags.strike(player, Check.HORSE_FLY, "kept a ${mount.type.key.key.replace('_', ' ')} up in the air")
            }
        }
    }

    // horses, donkeys, llamas, camels, pigs and striders, but not happy ghasts, which do fly
    private fun isWalker(mount: LivingEntity) = mount is AbstractHorse || mount is Pig || mount is Strider

    /** Fair ways for a mount to be off the ground. */
    private fun canStayUp(mount: LivingEntity, rider: Player): Boolean {
        if (!mount.hasGravity() || mount.isInsideVehicle) return true
        if (mount.hasPotionEffect(PotionEffectType.LEVITATION)) return true
        // hanging from someone else's lead, like under a happy ghast
        if (mount.isLeashed && mount.leashHolder != rider) return true
        return mount.getNearbyEntities(0.5, 1.0, 0.5).any { it is Boat || it is Shulker || it is HappyGhast }
    }

    private fun checkBoats() {
        if (!plugin.settings().on(Check.BOAT_FLY)) return
        for (player in Bukkit.getOnlinePlayers()) {
            val boat = player.vehicle as? Boat
            // only the driver steers the boat
            if (boat == null || boat.passengers.firstOrNull() != player || plugin.canBypass(player)) {
                states.remove(player.uniqueId)
                continue
            }
            if (plugin.lag().stalled(player)) {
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
        (event.exited as? Player)?.let {
            states.remove(it.uniqueId)
            mounts.remove(it.uniqueId)
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
        mounts.remove(event.player.uniqueId)
    }

    private companion object {
        const val TICKS = 2L
    }
}
