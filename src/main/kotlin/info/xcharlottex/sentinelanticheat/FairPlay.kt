package info.xcharlottex.sentinelanticheat

/** Sums that tell fair players from hacks. */
object FairPlay {

    /**
     * How long after seeing their totem pop a player acted, or null if it was already on its way.
     * They only see it pop once it's reached them, so anything sooner was luck.
     */
    @JvmStatic
    fun reaction(took: Long, ping: Long): Long? = if (took < ping * 0.8) null else maxOf(0, took - ping)

    /** Stepping off a slab, stair or path is a real fall, however small. Fake hops land back where they started. */
    @JvmStatic
    fun steppedDown(y: Double, groundY: Double) = y < groundY - 0.01
}
