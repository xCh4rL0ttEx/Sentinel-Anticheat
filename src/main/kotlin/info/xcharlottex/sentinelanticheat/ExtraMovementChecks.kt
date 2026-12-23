package info.xcharlottex.sentinelanticheat

import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerVelocityEvent
import org.bukkit.potion.PotionEffectType
import java.util.Locale
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max

/** The no fall, jesus, step and no slow checks. */
internal class ExtraMovementChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State {
        var graceUntil = 0L
        val water = WaterWalk()
        val slowMoves = ArrayDeque<Double>()
    }

    private val states = HashMap<UUID, State>()

    private fun state(player: Player) = states.getOrPut(player.uniqueId) { State().also { it.graceUntil = now() + GRACE } }

    private fun now() = System.currentTimeMillis()

    /** Things that move players in ways these checks can't follow. */
    private fun isExempt(player: Player): Boolean {
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return true
        if (player.allowFlight || player.isFlying || player.isGliding || player.isRiptiding || player.isDead) return true
        return player.isInsideVehicle || player.isClimbing || player.isInWater || player.isInLava || player.isSwimming
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val player = event.player
        val from = event.from
        val to = event.to
        if (from.world != to.world || plugin.canBypass(player)) return
        val state = state(player)
        if (now() < state.graceUntil || plugin.lag().settling(player) || plugin.lag().stalled(player) || isExempt(player) || Surroundings.nearTrickyBlocks(player)) {
            state.slowMoves.clear()
            return
        }
        // both effects take away fall damage, so there's nothing to fake
        if (!player.hasPotionEffect(PotionEffectType.LEVITATION) && !player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) checkNoFall(player, from, to)
        checkStep(player, from, to)
        checkNoSlow(player, state, from, to)
    }

    private fun boxAt(player: Player, from: Location, to: Location) =
        player.boundingBox.shift(to.x - from.x, to.y - from.y, to.z - from.z)

    // the client says it's on the ground while it's clearly falling through the air
    private fun checkNoFall(player: Player, from: Location, to: Location) {
        if (!plugin.settings().on(Check.NO_FALL)) return
        @Suppress("DEPRECATION")
        val claimsGround = player.isOnGround
        if (!claimsGround || to.y - from.y > -0.08) return
        if (Surroundings.groundAt(to.world, boxAt(player, from, to), player)) return
        flags.strike(player, Check.NO_FALL, String.format(Locale.ROOT, "said they were on the ground while falling %.2f blocks", from.y - to.y))
    }

    private fun checkStep(player: Player, from: Location, to: Location) {
        if (!plugin.settings().on(Check.STEP)) return
        val rise = to.y - from.y
        val stepHeight = player.getAttribute(Attribute.STEP_HEIGHT)?.value ?: 0.6
        // the start of a jump can look like a step, more so with Jump Boost or Levitation
        if (rise <= maxOf(stepHeight, 0.6, Jumps.speed(player), Jumps.levitation(player)) + 0.1) return
        if (!Surroundings.groundAt(from.world, player.boundingBox, player)) return
        if (!Surroundings.groundAt(to.world, boxAt(player, from, to), player)) return
        flags.strike(player, Check.STEP, String.format(Locale.ROOT, "stepped up %.2f blocks at once", rise))
    }

    private fun checkNoSlow(player: Player, state: State, from: Location, to: Location) {
        if (!plugin.settings().on(Check.NO_SLOW)) return
        // spears don't slow anyone down while they're held ready
        val spear = player.isHandRaised && player.activeItem.type.name.endsWith("_SPEAR")
        if (!player.isHandRaised || spear || Surroundings.onSlipperyBlocks(player) || !Surroundings.onGround(player)) {
            state.slowMoves.clear()
            return
        }
        state.slowMoves.addLast(hypot(to.x - from.x, to.z - from.z))
        if (state.slowMoves.size < SAMPLE) return
        if (state.slowMoves.size > SAMPLE) state.slowMoves.removeFirst()

        val walking = (player.getAttribute(Attribute.MOVEMENT_SPEED)?.value ?: 0.1) * WALK_DISTANCE
        val average = state.slowMoves.average()
        if (average > walking * plugin.settings().noSlowMultiplier()) {
            flags.strike(player, Check.NO_SLOW, String.format(Locale.ROOT, "moving %.1f blocks a second while using an item", average * 20))
            state.slowMoves.clear()
        }
    }

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable {
            if (plugin.settings().on(Check.JESUS)) Bukkit.getOnlinePlayers().forEach(::checkJesus)
        }, 1L, 1L)
    }

    // looks every tick instead of on every move, so standing still on water counts too
    private fun checkJesus(player: Player) {
        if (plugin.canBypass(player)) return
        val state = state(player)
        if (now() < state.graceUntil || plugin.lag().settling(player) || plugin.lag().stalled(player)) return
        if (canStayUp(player)) {
            state.water.reset()
            return
        }
        val at = player.location
        val slowFalling = player.hasPotionEffect(PotionEffectType.SLOW_FALLING)
        if (!state.water.tick(placeOf(player, at), at.y, slowFalling)) return
        val lava = at.clone().subtract(0.0, 0.2, 0.0).block.type == Material.LAVA
        flags.strike(player, Check.JESUS, "stayed on top of ${if (lava) "lava" else "water"}")
    }

    /** Fair ways to stay above water. */
    private fun canStayUp(player: Player): Boolean {
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return true
        if (player.allowFlight || player.isFlying || player.isGliding || player.isRiptiding || player.isDead) return true
        if (player.isInsideVehicle || player.isClimbing) return true
        if (player.hasPotionEffect(PotionEffectType.LEVITATION)) return true
        val boots = player.inventory.boots
        return boots != null && boots.containsEnchantment(Enchantment.FROST_WALKER)
    }

    private fun placeOf(player: Player, at: Location): WaterWalk.Place {
        if (player.isInWater || player.isInLava || player.isSwimming) return WaterWalk.Place.IN_LIQUID
        val box = player.boundingBox
        // lily pads, boats and blocks just under the surface all count as ground
        if (Surroundings.groundAt(at.world, box, player)) return WaterWalk.Place.GROUND
        return if (Surroundings.liquidUnder(at.world, box)) WaterWalk.Place.ON_TOP else WaterWalk.Place.AIR
    }

    private fun pause(player: Player, millis: Long) {
        val state = state(player)
        state.graceUntil = max(state.graceUntil, now() + millis)
        state.water.reset()
        state.slowMoves.clear()
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVelocity(event: PlayerVelocityEvent) = pause(event.player, KNOCKBACK_GRACE)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) = pause(event.player, GRACE)

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) = pause(event.player, GRACE)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = pause(event.player, GRACE)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }

    private companion object {
        const val GRACE = 2500L
        // lag compensation waits for the player's game to catch up, this is just the minimum
        const val KNOCKBACK_GRACE = 1000L
        const val SAMPLE = 10
        // blocks a tick a player walks for each point of movement speed
        const val WALK_DISTANCE = 2.16
    }
}
