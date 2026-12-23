package info.xcharlottex.sentinelanticheat

import org.bukkit.attribute.Attribute
import org.bukkit.entity.Player
import org.bukkit.potion.PotionEffectType

/** How players jump, with Jump Boost and changed jump strength included. */
object Jumps {

    /** Blocks they go up in the first tick of a jump. */
    fun speed(player: Player): Double {
        val strength = player.getAttribute(Attribute.JUMP_STRENGTH)?.value ?: 0.42
        val boost = player.getPotionEffect(PotionEffectType.JUMP_BOOST)?.amplifier?.plus(1) ?: 0
        return strength + boost * 0.1
    }

    /** Blocks a tick levitation carries them up, 0 without it. */
    fun levitation(player: Player): Double =
        (player.getPotionEffect(PotionEffectType.LEVITATION)?.amplifier?.plus(1) ?: 0) * 0.05

    /** How high a jump that starts at this speed gets. */
    @JvmStatic
    fun height(speed: Double): Double {
        var up = speed
        var height = 0.0
        while (up > 0) {
            height += up
            up = (up - 0.08) * 0.98
        }
        return height
    }
}
