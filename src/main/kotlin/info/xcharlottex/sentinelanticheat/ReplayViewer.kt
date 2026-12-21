package info.xcharlottex.sentinelanticheat

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.Particle
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.LeatherArmorMeta
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.EulerAngle
import org.bukkit.util.Vector
import java.util.Locale
import java.util.UUID

/** Plays replays back in the world with ghost figures only the watching staff member can see. */
internal class ReplayViewer(private val plugin: SentinelAnticheat) : Listener {

    private class Session(val viewer: Player, val replay: Replays.Replay) {
        var time = replay.start()
        var speed = 1.0
        var paused = false
        var finished = false
        var nextMark = 0
        var ticks = 0
        val stands = HashMap<UUID, ArmorStand>()
        var task: BukkitTask? = null
    }

    private val sessions = HashMap<UUID, Session>()

    fun watching(viewer: Player) = sessions.containsKey(viewer.uniqueId)

    fun watch(viewer: Player, replay: Replays.Replay) {
        stop(viewer, restore = false)
        val world = Bukkit.getWorld(replay.world()) ?: return plugin.tell(viewer, text("The world ${replay.world()} isn't loaded."))
        val first = replay.suspect().frames().firstOrNull() ?: return plugin.tell(viewer, text("That replay is empty."))

        plugin.staffTools().enterSpectator(viewer)
        val start = Location(world, first.x(), first.y(), first.z())
        val eye = start.clone().add(-4.0, 3.0, -4.0)
        eye.direction = start.toVector().subtract(eye.toVector())
        viewer.teleport(eye)

        val session = Session(viewer, replay)
        sessions[viewer.uniqueId] = session
        for (actor in replay.actors()) {
            val frame = actor.frames().firstOrNull() ?: continue
            session.stands[actor.id()] = spawnFigure(viewer, actor, Location(world, frame.x(), frame.y(), frame.z(), frame.yaw(), 0f))
        }
        session.task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { step(session) }, 1L, 1L)
        plugin.tell(viewer, text("Watching ${replay.name()}'s replay (${replay.check()}). ${replay.details()}"))
        sendControls(viewer)
    }

    private fun spawnFigure(viewer: Player, actor: Replays.Actor, at: Location): ArmorStand {
        val stand = at.world.spawn(at, ArmorStand::class.java) { s ->
            s.isVisibleByDefault = false
            s.isPersistent = false
            s.isInvulnerable = true
            s.isMarker = true
            s.setGravity(false)
            s.setArms(true)
            s.setBasePlate(false)
            s.addScoreboardTag(TAG)
            s.customName(text(actor.name(), if (actor.suspect()) NamedTextColor.RED else NamedTextColor.GRAY))
            s.isCustomNameVisible = true
            val head = ItemStack(Material.PLAYER_HEAD)
            head.editMeta(SkullMeta::class.java) { it.owningPlayer = Bukkit.getOfflinePlayer(actor.id()) }
            s.equipment.setHelmet(head)
            val shirt = ItemStack(Material.LEATHER_CHESTPLATE)
            shirt.editMeta(LeatherArmorMeta::class.java) {
                it.setColor(if (actor.suspect()) Color.fromRGB(0xC0392B) else Color.fromRGB(0x7F8C8D))
            }
            s.equipment.setChestplate(shirt)
        }
        viewer.showEntity(plugin, stand)
        return stand
    }

    private fun step(session: Session) {
        val viewer = session.viewer
        if (!viewer.isOnline) return stop(viewer, restore = false)
        val replay = session.replay
        if (!session.paused) {
            session.time += (50 * session.speed).toLong()
            if (session.time >= replay.end()) {
                session.time = replay.end()
                session.paused = true
                if (!session.finished) {
                    session.finished = true
                    plugin.tell(viewer, text("Replay finished."))
                    sendControls(viewer)
                }
            }
        }

        for (actor in replay.actors()) {
            val stand = session.stands[actor.id()] ?: continue
            val frame = frameAt(actor.frames(), session.time) ?: continue
            stand.teleport(Location(stand.world, frame.x(), frame.y(), frame.z(), frame.yaw(), 0f))
            stand.headPose = EulerAngle(Math.toRadians(frame.pitch().toDouble()), 0.0, 0.0)
        }

        while (session.nextMark < replay.marks().size && replay.marks()[session.nextMark].t() <= session.time) {
            show(session, replay.marks()[session.nextMark])
            session.nextMark++
        }

        session.ticks++
        if (session.ticks % 4 == 0) drawTrail(session)
        viewer.sendActionBar(bar(session))
    }

    private fun frameAt(frames: List<Replays.Frame>, time: Long): Replays.Frame? {
        if (frames.isEmpty()) return null
        var low = 0
        var high = frames.size - 1
        if (time <= frames[0].t()) return frames[0]
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (frames[mid].t() <= time) low = mid else high = mid - 1
        }
        return frames[low]
    }

    private fun show(session: Session, mark: Replays.Mark) {
        val viewer = session.viewer
        val replay = session.replay
        val at = Location(viewer.world, mark.x(), mark.y(), mark.z())
        val seconds = String.format(Locale.ROOT, "%.1fs", (mark.t() - replay.start()) / 1000.0)
        val suspect = mark.actor() == replay.player()
        when (mark.kind()) {
            "hit" -> {
                viewer.spawnParticle(Particle.CRIT, at, 12, 0.2, 0.2, 0.2, 0.1)
                val stand = session.stands[mark.actor()]
                if (stand != null) line(viewer, stand.location.add(0.0, 1.6, 0.0), at, if (suspect) RED else GREY)
                if (suspect) plugin.tell(viewer, text("[$seconds] ${mark.text()}", NamedTextColor.GRAY))
            }
            "flag" -> {
                viewer.spawnParticle(Particle.DUST, at.clone().add(0.0, 2.3, 0.0), 20, 0.3, 0.3, 0.3, Particle.DustOptions(RED, 1.2f))
                plugin.tell(viewer, Component.textOfChildren(
                    text("[$seconds] ", NamedTextColor.GRAY), text("FLAG ", NamedTextColor.RED, TextDecoration.BOLD), text(mark.text())))
            }
            "detect" -> plugin.tell(viewer, text("[$seconds] detected ${mark.text()}", NamedTextColor.GRAY))
            "break" -> viewer.spawnParticle(Particle.SMOKE, at, 8, 0.3, 0.3, 0.3, 0.01)
            "place" -> viewer.spawnParticle(Particle.HAPPY_VILLAGER, at, 6, 0.3, 0.3, 0.3, 0.0)
        }
    }

    /** The suspect's path over the last two seconds, so speed and height are easy to see. */
    private fun drawTrail(session: Session) {
        val replay = session.replay
        val frames = replay.suspect().frames()
        val from = session.time - 2000
        var i = 0
        for (frame in frames) {
            if (frame.t() < from || frame.t() > session.time) continue
            if (i++ % 2 != 0) continue
            session.viewer.spawnParticle(Particle.DUST, frame.x(), frame.y() + 0.1, frame.z(), 1, 0.0, 0.0, 0.0, 0.0,
                Particle.DustOptions(TRAIL, 0.7f))
        }
    }

    private fun line(viewer: Player, from: Location, to: Location, colour: Color) {
        val step: Vector = to.toVector().subtract(from.toVector())
        val length = step.length()
        if (length < 0.1 || length > 12) return
        step.multiply(1 / 12.0)
        val point = from.clone()
        repeat(12) {
            point.add(step)
            viewer.spawnParticle(Particle.DUST, point, 1, 0.0, 0.0, 0.0, 0.0, Particle.DustOptions(colour, 0.6f))
        }
    }

    private fun bar(session: Session): Component {
        val replay = session.replay
        val now = (session.time - replay.start()) / 1000.0
        val total = (replay.end() - replay.start()) / 1000.0
        val state = if (session.paused) "Paused" else "Playing"
        val speed = if (session.speed == session.speed.toInt().toDouble()) "x${session.speed.toInt()}" else "x${session.speed}"
        return Component.textOfChildren(
            text("${replay.name()} ", NamedTextColor.RED),
            text("(${replay.check()})  ", NamedTextColor.GRAY),
            text(String.format(Locale.ROOT, "%.1fs / %.1fs  ", now, total)),
            text("$speed  $state", NamedTextColor.GRAY))
    }

    private fun sendControls(viewer: Player) {
        fun button(label: String, command: String) =
            text("[$label]", plugin.settings().highlight()).clickEvent(ClickEvent.runCommand("/sentinel replay $command"))
        viewer.sendMessage(Component.textOfChildren(
            button("Play / Pause", "pause"), text(" "), button("Restart", "restart"), text(" "),
            button("Slower", "slower"), text(" "), button("Faster", "faster"), text(" "), button("Stop", "stop")))
    }

    /** Handles the replay buttons. Returns false if they aren't watching one. */
    fun control(viewer: Player, action: String): Boolean {
        val session = sessions[viewer.uniqueId] ?: return false
        when (action) {
            "pause" -> {
                if (session.finished) restart(session) else session.paused = !session.paused
            }
            "restart" -> restart(session)
            "slower" -> session.speed = SPEEDS.lastOrNull { it < session.speed } ?: session.speed
            "faster" -> session.speed = SPEEDS.firstOrNull { it > session.speed } ?: session.speed
            "stop" -> {
                stop(viewer, restore = true)
                plugin.tell(viewer, text("Stopped watching."))
            }
            else -> return false
        }
        return true
    }

    private fun restart(session: Session) {
        session.time = session.replay.start()
        session.nextMark = 0
        session.paused = false
        session.finished = false
    }

    fun stop(viewer: Player, restore: Boolean) {
        val session = sessions.remove(viewer.uniqueId) ?: return
        session.task?.cancel()
        session.stands.values.forEach { it.remove() }
        if (restore) plugin.staffTools().stopSpectating(viewer)
    }

    fun stopAll() {
        for (id in sessions.keys.toList()) {
            val viewer = Bukkit.getPlayer(id)
            if (viewer != null) stop(viewer, restore = true)
        }
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) = stop(event.player, restore = false)

    private companion object {
        const val TAG = "sentinel_replay"
        val SPEEDS = listOf(0.25, 0.5, 1.0, 2.0, 4.0)
        val RED: Color = Color.fromRGB(0xE04848)
        val GREY: Color = Color.fromRGB(0xAAAAAA)
        val TRAIL: Color = Color.fromRGB(0x1E6FD9)
    }
}
