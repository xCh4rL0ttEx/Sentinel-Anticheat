package info.xcharlottex.sentinelanticheat

/** Spots a mount that stays up in the air. Anything really falling drops a long way in a second. */
class AirTime {

    private var ticks = 0
    private val heights = ArrayDeque<Double>()

    /** Call every [step] ticks. True once it's been up longer than [most] ticks without falling properly. */
    @JvmOverloads
    fun tick(held: Boolean, y: Double, step: Int, most: Int, drop: Double = REAL_DROP): Boolean {
        if (held) {
            reset()
            return false
        }
        ticks += step
        heights.addLast(y)
        if (heights.size > SECOND / step + 1) heights.removeFirst()
        if (ticks <= most || heights.size <= SECOND / step) return false
        if (heights.first() - y >= drop) return false
        ticks = 0
        return true
    }

    fun reset() {
        ticks = 0
        heights.clear()
    }

    companion object {
        private const val SECOND = 20
        /** The least anything falls in a second, normally and with slow falling. */
        const val REAL_DROP = 5.0
        const val SLOW_DROP = 0.5
    }
}
