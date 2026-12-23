package info.xcharlottex.sentinelanticheat

/**
 * Adds up signs that a player is being held up by water or lava, one look a tick.
 * Bobbing, jumping and standing still all count, so small movements can't reset it.
 */
class WaterWalk {

    enum class Place { GROUND, IN_LIQUID, ON_TOP, AIR }

    private var score = 0
    private var last: Place? = null
    private var lastY = 0.0
    private var sinceWet = DRY_TICKS

    /** True when it's gone on long enough to count. */
    @JvmOverloads
    fun tick(place: Place, y: Double, slowFalling: Boolean = false): Boolean {
        sinceWet = if (place == Place.IN_LIQUID) 0 else sinceWet + 1
        // swimmers can pop out of the water, but only from inside it
        val jumped = last == Place.ON_TOP && y - lastY > JUMP && sinceWet > DRY_TICKS
        when (place) {
            Place.GROUND -> score = 0
            // floating at the surface dips in and out, and spends longer in than out
            // with slow falling they spend longer out, so any dip clears it
            Place.IN_LIQUID -> score = if (slowFalling) 0 else maxOf(0, score - 2)
            Place.ON_TOP -> score++
            Place.AIR -> {}
        }
        if (jumped && place != Place.GROUND) score += JUMP_SCORE
        last = place
        lastY = y
        if (score < LIMIT) return false
        score = 0
        return true
    }

    fun reset() {
        score = 0
        last = null
        sinceWet = 0
    }

    private companion object {
        /** A second on top of the water. */
        const val LIMIT = 20
        const val JUMP = 0.3
        const val JUMP_SCORE = 8
        const val DRY_TICKS = 5
    }
}
