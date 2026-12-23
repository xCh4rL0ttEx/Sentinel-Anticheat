package info.xcharlottex.sentinelanticheat

import com.destroystokyo.paper.event.player.PlayerElytraBoostEvent
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerChangedWorldEvent
import org.bukkit.event.player.PlayerMoveEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerRespawnEvent
import org.bukkit.event.player.PlayerRiptideEvent
import org.bukkit.event.player.PlayerTeleportEvent
import org.bukkit.event.player.PlayerVelocityEvent
import org.bukkit.potion.PotionEffectType
import org.bukkit.util.Vector
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max

/** Timer, spider, high jump, glide, phase, velocity, elytra fly, fast ladder and impossible look. */
internal class AdvancedMovement(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class Knock(val direction: Vector, val strength: Double, var start: Location? = null, var moves: Int = 0)

    private class State {
        var graceUntil = 0L
        var knockUntil = 0L
        var boostedAt = 0L
        var groundY = Double.NaN
        var highest = 0.0
        var jump = 0.0
        var falling = 0
        var climbing = 0
        var hovering = 0
        val updates = ArrayDeque<Long>()
        var knock: Knock? = null
    }

    private val states = HashMap<UUID, State>()

    private fun state(player: Player) = states.getOrPut(player.uniqueId) { State().also { it.graceUntil = now() + GRACE } }

    private fun now() = System.currentTimeMillis()

    private fun on(check: Check) = plugin.settings().on(check)

    private fun num(path: String, fallback: Double) = plugin.settings().num(path, fallback)

    private fun strike(player: Player, check: Check, details: String) = flags.strike(player, check, details)

    /** Things these checks can't follow. Ladders, water and slime are in nearTrickyBlocks. */
    private fun isExempt(player: Player): Boolean {
        if (player.gameMode == GameMode.CREATIVE || player.gameMode == GameMode.SPECTATOR) return true
        if (player.allowFlight || player.isFlying || player.isGliding || player.isRiptiding || player.isDead) return true
        if (player.isInsideVehicle || player.isClimbing || player.isInWater || player.isInLava || player.isSwimming) return true
        return Surroundings.nearTrickyBlocks(player)
    }

    private fun resetAir(state: State) {
        state.groundY = Double.NaN
        state.highest = 0.0
        state.falling = 0
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onMove(event: PlayerMoveEvent) {
        val player = event.player
        val from = event.from
        val to = event.to
        if (from.world != to.world || plugin.canBypass(player)) return
        val state = state(player)
        val now = now()

        if (on(Check.IMPOSSIBLE_LOOK) && abs(to.pitch) > 90.01f) {
            strike(player, Check.IMPOSSIBLE_LOOK, String.format(Locale.ROOT, "looked %.0f degrees up or down", abs(to.pitch)))
        }
        if (now < state.graceUntil || plugin.lag().stalled(player)) {
            // a lag spike sends a burst of moves, which isn't a sped up game
            state.updates.clear()
            resetAir(state)
            state.knock = null
            return
        }
        checkTimer(player, state, now)

        val dy = to.y - from.y
        val across = hypot(to.x - from.x, to.z - from.z)

        if (player.isGliding) {
            resetAir(state)
            checkElytra(player, state, now, dy, across)
            return
        }
        state.hovering = 0

        if (player.isClimbing && player.gameMode != GameMode.CREATIVE && !player.isFlying) checkLadder(player, state, dy)
        else state.climbing = 0

        if (isExempt(player)) {
            resetAir(state)
            state.knock = null
            return
        }

        val box = player.boundingBox.shift(to.x - from.x, to.y - from.y, to.z - from.z)
        checkPhase(player, from, box)
        // levitation carries players up, so their height and fall don't mean anything
        if (player.hasPotionEffect(PotionEffectType.LEVITATION)) {
            resetAir(state)
            state.knock = null
            return
        }
        state.knock?.let { checkVelocity(player, state, it, from, to) }
        if (now < state.knockUntil || plugin.lag().settling(player)) {
            resetAir(state)
            return
        }

        if (Surroundings.groundAt(to.world, box, player)) {
            state.groundY = to.y
            state.highest = 0.0
            state.falling = 0
            // kept for the whole jump, in case the effect runs out in the air
            state.jump = Jumps.speed(player)
            return
        }
        if (state.groundY.isNaN()) state.groundY = from.y
        checkHeight(player, state, to, box)
        checkGlide(player, state, dy)
    }

    // the client sends one movement update a tick, so more than 20 a second means a sped up game
    private fun checkTimer(player: Player, state: State, now: Long) {
        if (!on(Check.TIMER)) return
        val updates = state.updates
        while (updates.isNotEmpty() && now - updates.first() >= TIMER_WINDOW) updates.removeFirst()
        updates.addLast(now)
        val limit = num("timer.max-rate", 22.0) * TIMER_WINDOW / 1000
        if (updates.size > limit) {
            strike(player, Check.TIMER, String.format(Locale.ROOT, "sent %.0f movement updates a second", updates.size * 1000.0 / TIMER_WINDOW))
            updates.clear()
        }
    }

    // spider and high jump: rising further than a jump can take you
    private fun checkHeight(player: Player, state: State, to: Location, box: org.bukkit.util.BoundingBox) {
        state.highest = max(state.highest, to.y - state.groundY)
        val allowed = Jumps.height(max(state.jump, Jumps.speed(player))) + 0.1
        if (state.highest <= allowed) return
        val climbing = Surroundings.besideWall(to.world, box)
        val check = if (climbing) Check.SPIDER else Check.HIGH_JUMP
        if (on(check)) {
            strike(player, check, String.format(Locale.ROOT, if (climbing) "climbed %.1f blocks up a wall" else "jumped %.1f blocks high", state.highest))
        }
        state.groundY = to.y
        state.highest = 0.0
    }

    // gravity speeds you up, so after a while in the air a fall should be quick
    private fun checkGlide(player: Player, state: State, dy: Double) {
        if (!on(Check.GLIDE)) return
        if (player.hasPotionEffect(PotionEffectType.SLOW_FALLING)) {
            state.falling = 0
            return
        }
        state.falling = if (dy < 0) state.falling + 1 else 0
        if (state.falling >= GLIDE_MOVES && dy > -0.35) {
            strike(player, Check.GLIDE, String.format(Locale.ROOT, "falling at only %.1f blocks a second", -dy * 20))
            state.falling = 0
        }
    }

    private fun checkPhase(player: Player, from: Location, box: org.bukkit.util.BoundingBox) {
        if (!on(Check.PHASE)) return
        val world = from.world
        // already inside a block, like sand falling on them, doesn't count
        if (world.hasCollisionsIn(player.boundingBox.expand(-0.05))) return
        if (world.hasCollisionsIn(box.clone().expand(-0.1))) strike(player, Check.PHASE, "moved into a solid block")
    }

    private fun checkVelocity(player: Player, state: State, knock: Knock, from: Location, to: Location) {
        if (!on(Check.VELOCITY)) {
            state.knock = null
            return
        }
        // only start measuring once the player's game has actually received the knockback
        if (plugin.lag().waiting(player)) return
        val start = knock.start ?: from.clone().also { knock.start = it }
        knock.moves++
        if (knock.moves < KNOCK_MOVES) return
        state.knock = null
        // a wall in the way stops knockback for real players too
        val ahead = start.clone().add(knock.direction.clone().multiply(0.8))
        if (!ahead.block.isPassable || !ahead.clone().add(0.0, 1.0, 0.0).block.isPassable) return
        val moved = Vector(to.x - start.x, 0.0, to.z - start.z).dot(knock.direction)
        val expected = knock.strength * 2.0
        if (moved < expected * 0.25) {
            strike(player, Check.VELOCITY, String.format(Locale.ROOT, "moved %.2f of %.2f blocks when knocked back", max(moved, 0.0), expected))
        }
    }

    private fun checkElytra(player: Player, state: State, now: Long, dy: Double, across: Double) {
        if (!on(Check.ELYTRA_FLY)) return
        val boosted = now - state.boostedAt < BOOST_GRACE
        if (!boosted && across > num("elytra-fly.max-speed", 3.5)) {
            strike(player, Check.ELYTRA_FLY, String.format(Locale.ROOT, "flew %.0f blocks a second without a firework", across * 20))
        }
        // a real elytra always loses height when it's barely moving
        if (across < 0.1 && abs(dy) < 0.03) {
            state.hovering++
            if (state.hovering >= HOVER_MOVES) {
                strike(player, Check.ELYTRA_FLY, "hovered in place with an elytra")
                state.hovering = 0
            }
        } else {
            state.hovering = 0
        }
    }

    private fun checkLadder(player: Player, state: State, dy: Double) {
        if (!on(Check.FAST_LADDER) || player.hasPotionEffect(PotionEffectType.JUMP_BOOST)) return
        state.climbing = if (dy > LADDER_SPEED) state.climbing + 1 else 0
        if (state.climbing >= LADDER_MOVES) {
            strike(player, Check.FAST_LADDER, String.format(Locale.ROOT, "climbed at %.1f blocks a second", dy * 20))
            state.climbing = 0
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onVelocity(event: PlayerVelocityEvent) {
        val state = state(event.player)
        state.knockUntil = now() + KNOCK_GRACE
        val push = Vector(event.velocity.x, 0.0, event.velocity.z)
        if (push.length() > 0.25 && !isExempt(event.player)) {
            state.knock = Knock(push.clone().normalize(), push.length())
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onBoost(event: PlayerElytraBoostEvent) {
        state(event.player).boostedAt = now()
    }

    @EventHandler
    fun onRiptide(event: PlayerRiptideEvent) {
        state(event.player).boostedAt = now()
    }

    private fun pause(player: Player) {
        val state = state(player)
        state.graceUntil = max(state.graceUntil, now() + GRACE)
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onTeleport(event: PlayerTeleportEvent) = pause(event.player)

    @EventHandler
    fun onRespawn(event: PlayerRespawnEvent) = pause(event.player)

    @EventHandler
    fun onWorldChange(event: PlayerChangedWorldEvent) = pause(event.player)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }

    private companion object {
        const val GRACE = 3000L
        const val KNOCK_GRACE = 1000L
        const val BOOST_GRACE = 4000L
        const val TIMER_WINDOW = 5000L
        const val GLIDE_MOVES = 12
        const val HOVER_MOVES = 30
        const val KNOCK_MOVES = 6
        const val LADDER_MOVES = 4
        const val LADDER_SPEED = 0.3
    }
}
