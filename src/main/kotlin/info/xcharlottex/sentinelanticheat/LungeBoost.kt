package info.xcharlottex.sentinelanticheat

import kotlin.math.max
import kotlin.math.min

/** How much faster a player can go after lunging with a spear. It wears off as they move. */
class LungeBoost {

    private var extra = 0.0
    private var holdUntil = 0L

    /** The push reaches them after their delay, so it doesn't start wearing off until then. */
    fun push(level: Int, now: Long, delay: Long) {
        extra = min(MOST, extra + PUSH * level)
        holdUntil = now + delay + SPARE
    }

    /** What's left of a move once the lunge is taken off it. */
    fun without(distance: Double, now: Long): Double {
        val left = max(0.0, distance - extra * 1.1)
        if (now > holdUntil) extra = if (extra < 0.01) 0.0 else extra * SLOWS
        return left
    }

    private companion object {
        /** Blocks a tick for each level of Lunge. */
        const val PUSH = 0.458
        const val MOST = 6.0
        // air slows players to 0.91 a tick
        const val SLOWS = 0.92
        const val SPARE = 200L
    }
}
