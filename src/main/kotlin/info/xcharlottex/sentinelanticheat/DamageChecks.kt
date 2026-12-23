package info.xcharlottex.sentinelanticheat

import org.bukkit.Bukkit
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.attribute.Attribute
import org.bukkit.entity.AbstractArrow
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent.DamageCause
import org.bukkit.event.entity.EntityShootBowEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import java.util.Locale
import java.util.UUID

/**
 * The damage and illegal weapon checks. The server works out damage itself,
 * so hacks have to fake what goes into it: a fall for the mace, speed for arrows, or the weapon.
 */
internal class DamageChecks(private val plugin: SentinelAnticheat, private val flags: Flags) : Listener {

    private class State {
        val fall = FallTracker()
        var last: Location? = null
        val speeds = ArrayDeque<Double>()
        var weaponAt = 0L
    }

    private val states = HashMap<UUID, State>()

    private fun state(player: Player) = states.getOrPut(player.uniqueId) { State() }

    fun start() {
        Bukkit.getScheduler().runTaskTimer(plugin, Runnable { Bukkit.getOnlinePlayers().forEach(::look) }, 1L, 1L)
    }

    private fun look(player: Player) {
        val state = state(player)
        val at = player.location
        state.fall.tick(at.y, player.fallDistance.toDouble())
        state.speeds.addLast(moved(state, at))
        if (state.speeds.size > SPEEDS) state.speeds.removeFirst()
        state.last = at
    }

    private fun moved(state: State, to: Location): Double {
        val from = state.last ?: return 0.0
        return if (from.world == to.world) from.distance(to) else 0.0
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    fun onHit(event: EntityDamageByEntityEvent) {
        val player = event.damager as? Player ?: return
        if (event.cause != DamageCause.ENTITY_ATTACK || skip(player)) return
        val weapon = player.inventory.itemInMainHand
        checkWeapon(player, weapon)
        if (weapon.type == Material.MACE) checkSmash(player)
    }

    // the mace does more damage the further you fall
    private fun checkSmash(player: Player) {
        if (!plugin.settings().on(Check.DAMAGE) || player.isGliding || player.isInsideVehicle) return
        val claimed = player.fallDistance.toDouble()
        val real = state(player).fall.real(player.location.y)
        if (claimed < SMASH || claimed <= real + SPARE_FALL) return
        flags.strike(player, Check.DAMAGE, String.format(Locale.ROOT, "mace hit with a %.1f block fall, but really fell %.1f", claimed, real))
    }

    // first, so arrows other plugins speed up aren't counted
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    fun onShoot(event: EntityShootBowEvent) {
        val player = event.entity as? Player ?: return
        if (skip(player)) return
        event.bow?.let { checkWeapon(player, it) }
        val arrow = event.projectile as? AbstractArrow ?: return
        if (!plugin.settings().on(Check.DAMAGE)) return
        val state = state(player)
        // arrows also get the speed of whoever shot them
        val moving = maxOf(state.speeds.maxOrNull() ?: 0.0, moved(state, player.location))
        val speed = arrow.velocity.length()
        if (speed <= FASTEST_ARROW + moving + SPARE_SPEED) return
        flags.strike(player, Check.DAMAGE, String.format(Locale.ROOT, "arrow shot at %.1f blocks a tick, the most is %.1f", speed, FASTEST_ARROW + moving))
    }

    private fun checkWeapon(player: Player, weapon: ItemStack) {
        if (!plugin.settings().on(Check.ILLEGAL_WEAPON) || weapon.isEmpty) return
        val state = state(player)
        val now = System.currentTimeMillis()
        // once in a while is enough, they'll be hitting with it a lot
        if (now - state.weaponAt < WEAPON_GAP) return
        val problem = problem(weapon) ?: return
        state.weaponAt = now
        flags.strike(player, Check.ILLEGAL_WEAPON, "used a ${name(weapon.type.key.key)} with $problem")
    }

    private fun problem(weapon: ItemStack): String? {
        for ((enchant, level) in weapon.enchantments) {
            if (level > enchant.maxLevel) return "${name(enchant.key.key)} $level, the most is ${enchant.maxLevel}"
        }
        if (!weapon.hasItemMeta()) return null
        val extra = weapon.itemMeta.getAttributeModifiers(Attribute.ATTACK_DAMAGE)?.maxOfOrNull { it.amount } ?: return null
        val most = plugin.settings().num("illegal-weapon.max-attack-damage", 20.0)
        return if (extra > most) String.format(Locale.ROOT, "%.0f attack damage", extra) else null
    }

    private fun name(key: String) = key.replace('_', ' ')

    private fun skip(player: Player) = plugin.canBypass(player) || player.gameMode == GameMode.CREATIVE ||
        plugin.lag().stalled(player) || plugin.replayViewer().watching(player)

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        states.remove(event.player.uniqueId)
    }

    private companion object {
        const val SPEEDS = 5
        const val SMASH = 3.0
        const val SPARE_FALL = 2.5
        // crossbows are the fastest, in blocks a tick
        const val FASTEST_ARROW = 3.15
        const val SPARE_SPEED = 0.75
        const val WEAPON_GAP = 30 * 60_000L
    }
}
