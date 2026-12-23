package info.xcharlottex.sentinelanticheat

/** Spots a mount that stays up in the air. Anything really falling drops a long way in a second. */
class AirTime {

    private var ticks = 0
    private val heights = ArrayDeque<Double>()

    /** Call every [step] ticks. True once it's been up longer than [most] ticks without falling properly. */
    fun tick(held: Boolean, y: Double, step: Int, most: Int): Boolean {
        if (held) {
            reset()
            return false
        }
        ticks += step
        heights.addLast(y)
        if (heights.size > SECOND / step + 1) heights.removeFirst()
        if (ticks <= most || heights.size <= SECOND / step) return false
        if (heights.first() - y >= REAL_DROP) return false
        ticks = 0
        return true
    }

    fun reset() {
        ticks = 0
        heights.clear()
    }

    private companion object {
        const val SECOND = 20
        const val REAL_DROP = 5.0
    }
}
