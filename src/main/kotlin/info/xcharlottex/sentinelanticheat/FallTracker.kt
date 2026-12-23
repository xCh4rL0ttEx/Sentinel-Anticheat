package info.xcharlottex.sentinelanticheat

import kotlin.math.max

/** Adds up how far a player has really come down, looking once a tick. */
class FallTracker {

    private var lastY = Double.NaN
    private var fallen = 0.0

    fun tick(y: Double, claimed: Double) {
        fallen = if (claimed <= 0 || lastY.isNaN()) 0.0 else fallen + max(0.0, lastY - y)
        lastY = y
    }

    /** Fake falls go up and down inside one tick, so they never show here. */
    fun real(y: Double) = if (lastY.isNaN()) 0.0 else fallen + max(0.0, lastY - y)
}
