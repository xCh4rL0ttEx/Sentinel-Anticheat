package info.xcharlottex.sentinelanticheat

import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.attribute.Attribute
import org.bukkit.enchantments.Enchantment
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerAnimationEvent
import org.bukkit.event.player.PlayerAnimationType
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerItemHeldEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerVelocityEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.potion.PotionEffectType
import java.util.Locale
import java.util.UUID
import kotlin.math.hypot
import kotlin.math.max

/** The fly and speed checks. */
internal class MovementChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State {
        var floating = 0
        var lastY = Double.NaN
        var graceUntil = 0L
        var flyGraceUntil = 0L
        var slipperyUntil = 0L
        val moves = ArrayDeque<Double>()
        val lunge = LungeBoost()
        var putAwayLevel = 0
        var putAwayAt = 0L
    }

    private val states = HashMap<UUID, State>()

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { tick() }, 20L, TICKS)
    }

    private fun state(player: Player) = states.getOrPut(player.uniqueId) { State().also { it.graceUntil = now() + GRACE } }

    private fun now() = System.currentTimeMillis()

    private fun tick() {
        val settings = plugin.settings()
        if (!settings.on(Check.FLY) && !settings.on(Check.SPEED)) return
        for (player in Bukkit.getOnlinePlayers()) {
            if (plugin.canBypass(player)) continue
            val state = state(player)
            val y = player.location.y
            if (isExempt(player)) {
                pause(state, GRACE)
            } else if (Surroundings.onSlipperyBlocks(player)) {
                state.slipperyUntil = now() + GRACE
            }
            // levitation carries players up, which looks just like flying
            if (player.hasPotionEffect(PotionEffectType.LEVITATION)) state.flyGraceUntil = now() + GRACE
            if (catchingUp(player) || now() < state.flyGraceUntil) state.floating = 0
            else if (settings.on(Check.FLY) && now() >= state.graceUntil) checkFly(player, state, y)
            state.lastY = y
        }
    }

    private fun checkFly(player: Player, state: State, y: Double) {
        state.floating = when {
            Surroundings.onGround(player) -> 0
            !state.lastY.isNaN() && y > state.lastY - 0.05 -> state.floating + TICKS.toInt()
            else -> 0
        }
        val jumpBoost = player.getPotionEffect(PotionEffectType.JUMP_BOOST)?.amplifier?.plus(1) ?: 0
        // slow falling hangs a little longer at the top of a jump, but still comes down
        val hang = if (player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) SLOW_FALL_HANG else 0
        if (state.floating > plugin.settings().maxAirTicks() + jumpBoost * 4 + hang) {
            flags.strike(player, Check.FLY, String.format(Locale.ROOT, "floated for %.1f seconds", state.floating / 20.0))
            state.floating = 0
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val player = event.player
        val to = event.to
        if (!plugin.settings().on(Check.SPEED) || plugin.canBypass(player) || event.from.world != to.world) return
        val state = state(player)
        val distance = state.lunge.without(hypot(to.x - event.from.x, to.z - event.from.z), now())
        if (now() < state.graceUntil || now() < state.slipperyUntil || catchingUp(player) || isExempt(player, quick = true)) {
            state.moves.clear()
            return
        }

        state.moves.addLast(distance)
        if (state.moves.size > SPEED_SAMPLE) state.moves.removeFirst()
        if (state.moves.size < SPEED_SAMPLE) return

        val average = state.moves.average()
        if (average > normalSpeed(player) * plugin.settings().speedMultiplier() * plugin.bedrock().speedLeeway(player)) {
            flags.strike(player, Check.SPEED, String.format(Locale.ROOT, "moving %.1f blocks a second", average * 20))
            state.moves.clear()
        }
    }

    private fun lungeLevel(item: ItemStack?): Int {
        if (item == null || !item.type.name.endsWith("_SPEAR")) return 0
        return item.getEnchantmentLevel(Enchantment.LUNGE)
    }

    // Lunge throws players forward when they jab, which isn't a speed hack
    @EventHandler(priority = EventPriority.MONITOR)
    fun onJab(event: PlayerAnimationEvent) {
        val player = event.player
        // Lunge needs food, 7 before the jab and up to 3 goes on it
        if (event.animationType != PlayerAnimationType.ARM_SWING || player.foodLevel < 4) return
        val state = state(player)
        var level = lungeLevel(player.inventory.itemInMainHand)
        // lunge swapping puts the spear away in the same moment
        if (level == 0 && now() - state.putAwayAt < SWAP_MILLIS) level = state.putAwayLevel
        if (level > 0) state.lunge.jab(level, now(), plugin.lag().ping(player).toLong())
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onSwap(event: PlayerItemHeldEvent) {
        val level = lungeLevel(event.player.inventory.getItem(event.previousSlot))
        if (level == 0) return
        val state = state(event.player)
        state.putAwayLevel = level
        state.putAwayAt = now()
    }

    /** Walking speed per tick, with sprinting, potions and plugins included. */
    private fun normalSpeed(player: Player): Double {
        val attribute = player.getAttribute(Attribute.MOVEMENT_SPEED)?.value ?: 0.1
        return attribute * max(1.0, player.walkSpeed / 0.2)
    }

    /** Things that move players in ways the checks can't follow. */
    private fun isExempt(player: Player, quick: Boolean = false): Boolean {
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return true
        if (player.allowFlight || player.isFlying || player.isGliding || player.isRiptiding || player.isDead) return true
        if (player.isInsideVehicle || player.isClimbing || player.isInWater || player.isInLava || player.isSwimming) return true
        return !quick && Surroundings.nearTrickyBlocks(player)
    }

    /** Still catching up with knockback, or recovering from a lag spike. */
    private fun catchingUp(player: Player) = plugin.lag().settling(player) || plugin.lag().stalled(player)

    private fun pause(state: State, millis: Long) {
        state.graceUntil = max(state.graceUntil, now() + millis)
        state.floating = 0
        state.moves.clear()
    }

    // knockback, explosions, wind charges and teleports all need a moment
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVelocity(event: PlayerVelocityEvent) = pause(state(event.player), KNOCKBACK_GRACE)

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) = pause(state(event.player), GRACE)

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) = pause(state(event.player), GRACE)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = pause(state(event.player), GRACE)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }

    private companion object {
        const val TICKS = 2L
        const val GRACE = 2500L
        // lag compensation waits for the player's game to catch up, this is just the minimum
        const val KNOCKBACK_GRACE = 1000L
        const val SPEED_SAMPLE = 10
        const val SWAP_MILLIS = 150L
        const val SLOW_FALL_HANG = 10
    }
}
