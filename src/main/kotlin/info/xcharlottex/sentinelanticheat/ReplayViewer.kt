package info.xcharlottex.sentinelanticheat

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.GameMode
import org.bukkit.Location
import org.bukkit.Material
import org.bukkit.NamespacedKey
import org.bukkit.Particle
import org.bukkit.World
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.EntityType
import org.bukkit.entity.LivingEntity
import org.bukkit.entity.Mob
import org.bukkit.entity.Player
import org.bukkit.entity.Pose
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.entity.EntityDamageByEntityEvent
import org.bukkit.event.entity.EntityDamageEvent
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.player.PlayerDropItemEvent
import org.bukkit.event.player.PlayerInteractEntityEvent
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerJoinEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.event.player.PlayerSwapHandItemsEvent
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import org.bukkit.persistence.PersistentDataType
import org.bukkit.scheduler.BukkitTask
import org.bukkit.util.EulerAngle
import java.lang.reflect.Modifier
import java.util.Locale
import java.util.UUID

/** Plays replays back. By default the camera follows the reported player's eyes, so staff see what they saw. */
internal class ReplayViewer(private val plugin: SentinelAnticheat) : Listener {

    private class Session(val viewer: Player, val replay: Replays.Replay, val world: World) {
        var time = replay.start()
        var speed = 1.0
        var paused = false
        var finished = false
        var firstPerson = true
        var nextMark = 0
        val figures = HashMap<UUID, Entity>()
        var task: BukkitTask? = null
    }

    private val sessions = HashMap<UUID, Session>()
    private val returnKey = NamespacedKey(plugin, "replay_return")
    private val modeKey = NamespacedKey(plugin, "replay_mode")
    private val itemsKey = NamespacedKey(plugin, "replay_items")
    private val flightKey = NamespacedKey(plugin, "replay_flight")
    private val buttonKey = NamespacedKey(plugin, "replay_button")

    fun watching(viewer: Player) = sessions.containsKey(viewer.uniqueId)

    // ---- starting and stopping ----

    fun watch(viewer: Player, replay: Replays.Replay) {
        val world = Bukkit.getWorld(replay.world()) ?: return plugin.tell(viewer, text("The world ${replay.world()} isn't loaded."))
        val first = replay.suspect().frames().firstOrNull() ?: return plugin.tell(viewer, text("That replay is empty."))
        if (plugin.staffTools().isSpectating(viewer)) plugin.staffTools().stopSpectating(viewer)

        // switching replays keeps the first saved state
        val switching = sessions.containsKey(viewer.uniqueId)
        endSession(viewer)
        if (!switching && !viewer.persistentDataContainer.has(returnKey)) save(viewer)

        viewer.gameMode = GameMode.ADVENTURE
        viewer.allowFlight = true
        viewer.isFlying = true
        viewer.isInvulnerable = true
        viewer.isCollidable = false
        viewer.inventory.clear()
        for (other in Bukkit.getOnlinePlayers()) if (other != viewer) other.hidePlayer(plugin, viewer)
        viewer.teleport(Location(world, first.x(), first.y(), first.z(), first.yaw(), first.pitch()))

        val session = Session(viewer, replay, world)
        sessions[viewer.uniqueId] = session
        for (actor in replay.actors()) {
            val frame = actor.frames().firstOrNull() ?: continue
            val figure = spawnFigure(viewer, actor, Location(world, frame.x(), frame.y(), frame.z(), frame.yaw(), frame.pitch()))
            if (figure != null) session.figures[actor.id()] = figure
        }
        updateCamera(session)
        giveButtons(session)
        viewer.inventory.heldItemSlot = 4
        session.task = Bukkit.getScheduler().runTaskTimer(plugin, Runnable { step(session) }, 1L, 1L)
        plugin.tell(viewer, text("Watching ${replay.name()} (${replay.check()}). ${replay.details()}"))
        plugin.tell(viewer, text("Right-click the items in your hotbar to control the replay.", NamedTextColor.GRAY))
    }

    /** Ends the replay, and if restore is true puts the viewer back how they were. */
    fun stop(viewer: Player, restore: Boolean) {
        endSession(viewer)
        if (restore) restore(viewer)
    }

    fun stopAll() {
        for (id in sessions.keys.toList()) {
            val viewer = Bukkit.getPlayer(id)
            if (viewer != null) stop(viewer, restore = true)
        }
    }

    private fun endSession(viewer: Player) {
        val session = sessions.remove(viewer.uniqueId) ?: return
        session.task?.cancel()
        session.figures.values.forEach { it.remove() }
    }

    // ---- saving the viewer, so a crash can't lose their things ----

    private fun save(viewer: Player) {
        val data = viewer.persistentDataContainer
        val at = viewer.location
        data.set(returnKey, PersistentDataType.STRING, "${at.world.name};${at.x};${at.y};${at.z};${at.yaw};${at.pitch}")
        data.set(modeKey, PersistentDataType.STRING, viewer.gameMode.name)
        data.set(flightKey, PersistentDataType.STRING, "${viewer.allowFlight};${viewer.isFlying}")
        val items = viewer.inventory.contents.map { it ?: ItemStack.empty() }
        data.set(itemsKey, PersistentDataType.BYTE_ARRAY, ItemStack.serializeItemsAsBytes(items))
    }

    private fun restore(viewer: Player) {
        val data = viewer.persistentDataContainer
        for (other in Bukkit.getOnlinePlayers()) other.showPlayer(plugin, viewer)
        viewer.isInvulnerable = false
        viewer.isCollidable = true
        val saved = data.get(returnKey, PersistentDataType.STRING) ?: return
        val items = data.get(itemsKey, PersistentDataType.BYTE_ARRAY)
        viewer.inventory.clear()
        if (items != null) viewer.inventory.contents = ItemStack.deserializeItemsFromBytes(items)
        viewer.gameMode = runCatching { GameMode.valueOf(data.get(modeKey, PersistentDataType.STRING)!!) }.getOrDefault(GameMode.SURVIVAL)
        val flight = data.get(flightKey, PersistentDataType.STRING)?.split(";")
        viewer.allowFlight = flight?.getOrNull(0) == "true" || viewer.gameMode == GameMode.CREATIVE || viewer.gameMode == GameMode.SPECTATOR
        viewer.isFlying = viewer.allowFlight && flight?.getOrNull(1) == "true"
        val parts = saved.split(";")
        val world = Bukkit.getWorld(parts[0])
        if (parts.size == 6 && world != null) {
            viewer.teleport(Location(world, parts[1].toDouble(), parts[2].toDouble(), parts[3].toDouble(), parts[4].toFloat(), parts[5].toFloat()))
        }
        listOf(returnKey, modeKey, itemsKey, flightKey).forEach { data.remove(it) }
    }

    // ---- figures ----

    private fun spawnFigure(viewer: Player, actor: Replays.Actor, at: Location): Entity? {
        val figure = if (actor.type() != null) spawnMob(actor, at) else spawnMannequin(actor, at) ?: spawnStand(actor, at)
        if (figure != null) viewer.showEntity(plugin, figure)
        return figure
    }

    private fun prepare(e: Entity, actor: Replays.Actor) {
        e.isVisibleByDefault = false
        e.isPersistent = false
        e.isInvulnerable = true
        e.isSilent = true
        e.setGravity(false)
        e.addScoreboardTag(TAG)
        if (actor.type() == null) {
            e.customName(text(actor.name(), if (actor.suspect()) NamedTextColor.RED else NamedTextColor.WHITE))
            e.isCustomNameVisible = true
        }
        if (e is LivingEntity) {
            e.setAI(false)
            e.isCollidable = false
        }
        if (e is Mob) e.isAware = false
    }

    /** A player-shaped figure with their skin, on servers new enough to have mannequins. */
    @Suppress("UNCHECKED_CAST")
    private fun spawnMannequin(actor: Replays.Actor, at: Location): Entity? {
        val type = MANNEQUIN ?: return null
        return runCatching {
            at.world.spawn(at, type as Class<Entity>) { e ->
                prepare(e, actor)
                setProfile(e, actor)
                setDescription(e, if (actor.suspect()) text("Reported player", NamedTextColor.RED) else text("Nearby player", NamedTextColor.GRAY))
            }
        }.getOrNull()
    }

    // done by name, so it still builds on servers without mannequins
    private fun setProfile(e: Entity, actor: Replays.Actor) {
        runCatching {
            val profile = Bukkit.createProfile(actor.id(), actor.name())
            val setter = e.javaClass.methods.first { it.name == "setProfile" && it.parameterCount == 1 }
            val wanted = setter.parameterTypes[0]
            val value = if (wanted.isInstance(profile)) profile else wanted.methods.first {
                Modifier.isStatic(it.modifiers) && it.parameterCount == 1 &&
                    it.parameterTypes[0].isInstance(profile) && wanted.isAssignableFrom(it.returnType)
            }.invoke(null, profile)
            setter.invoke(e, value)
        }
    }

    private fun setDescription(e: Entity, description: Component) {
        runCatching {
            e.javaClass.methods.first { it.name == "setDescription" && it.parameterCount == 1 }.invoke(e, description)
        }
    }

    private fun spawnStand(actor: Replays.Actor, at: Location): Entity? = runCatching {
        at.world.spawn(at, ArmorStand::class.java) { s ->
            prepare(s, actor)
            s.setArms(true)
            s.setBasePlate(false)
            val head = ItemStack(Material.PLAYER_HEAD)
            head.editMeta(SkullMeta::class.java) { it.owningPlayer = Bukkit.getOfflinePlayer(actor.id()) }
            s.equipment.setHelmet(head)
        }
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun spawnMob(actor: Replays.Actor, at: Location): Entity? = runCatching {
        val cls = EntityType.valueOf(actor.type()!!).entityClass ?: return null
        at.world.spawn(at, cls as Class<Entity>) { prepare(it, actor) }
    }.getOrNull()

    // ---- playing ----

    private fun step(session: Session) {
        val viewer = session.viewer
        if (!viewer.isOnline) return endSession(viewer)
        val replay = session.replay
        if (!session.paused) {
            session.time += (50 * session.speed).toLong()
            if (session.time >= replay.end()) {
                session.time = replay.end()
                session.paused = true
                if (!session.finished) {
                    session.finished = true
                    plugin.tell(viewer, text("Replay finished. Use Restart to watch it again."))
                    giveButtons(session)
                }
            }
        }

        for (actor in replay.actors()) {
            val figure = session.figures[actor.id()] ?: continue
            val frame = frameAt(actor.frames(), session.time) ?: continue
            figure.teleport(Location(session.world, frame.x(), frame.y(), frame.z(), frame.yaw(), frame.pitch()))
            if (figure is ArmorStand) figure.headPose = EulerAngle(Math.toRadians(frame.pitch().toDouble()), 0.0, 0.0)
            else if (actor.type() == null) runCatching { figure.setPose(poseOf(frame), true) }
        }

        if (session.firstPerson) {
            val frame = frameAt(replay.suspect().frames(), session.time)
            if (frame != null) viewer.teleport(Location(session.world, frame.x(), frame.y(), frame.z(), frame.yaw(), frame.pitch()))
        }

        while (session.nextMark < replay.marks().size && replay.marks()[session.nextMark].t() <= session.time) {
            show(session, replay.marks()[session.nextMark])
            session.nextMark++
        }
        viewer.sendActionBar(bar(session))
    }

    private fun poseOf(frame: Replays.Frame) = when {
        frame.flags() and 8 != 0 -> Pose.FALL_FLYING
        frame.flags() and 4 != 0 -> Pose.SWIMMING
        frame.flags() and 1 != 0 -> Pose.SNEAKING
        else -> Pose.STANDING
    }

    private fun frameAt(frames: List<Replays.Frame>, time: Long): Replays.Frame? {
        if (frames.isEmpty()) return null
        if (time <= frames[0].t()) return frames[0]
        var low = 0
        var high = frames.size - 1
        while (low < high) {
            val mid = (low + high + 1) / 2
            if (frames[mid].t() <= time) low = mid else high = mid - 1
        }
        return frames[low]
    }

    private fun show(session: Session, mark: Replays.Mark) {
        val viewer = session.viewer
        val replay = session.replay
        val at = Location(session.world, mark.x(), mark.y(), mark.z())
        val seconds = String.format(Locale.ROOT, "%.1fs", (mark.t() - replay.start()) / 1000.0)
        val suspect = mark.actor() == replay.player()
        when (mark.kind()) {
            "swing" -> {
                if (suspect && session.firstPerson) viewer.swingMainHand()
                else (session.figures[mark.actor()] as? LivingEntity)?.swingMainHand()
            }
            "hit" -> {
                viewer.spawnParticle(Particle.CRIT, at, 12, 0.2, 0.2, 0.2, 0.1)
                if (suspect) plugin.tell(viewer, text("[$seconds] ${mark.text()}", NamedTextColor.GRAY))
            }
            "flag" -> {
                if (!session.firstPerson) {
                    viewer.spawnParticle(Particle.DUST, at.clone().add(0.0, 2.3, 0.0), 20, 0.3, 0.3, 0.3, Particle.DustOptions(RED, 1.2f))
                }
                plugin.tell(viewer, Component.textOfChildren(
                    text("[$seconds] ", NamedTextColor.GRAY), text("FLAG ", NamedTextColor.RED, TextDecoration.BOLD), text(mark.text())))
            }
            "detect" -> plugin.tell(viewer, text("[$seconds] detected ${mark.text()}", NamedTextColor.GRAY))
            "break" -> viewer.spawnParticle(Particle.SMOKE, at, 8, 0.3, 0.3, 0.3, 0.01)
            "place" -> viewer.spawnParticle(Particle.HAPPY_VILLAGER, at, 6, 0.3, 0.3, 0.3, 0.0)
        }
    }

    private fun bar(session: Session): Component {
        val replay = session.replay
        val now = (session.time - replay.start()) / 1000.0
        val total = (replay.end() - replay.start()) / 1000.0
        val speed = if (session.speed % 1.0 == 0.0) "x${session.speed.toInt()}" else "x${session.speed}"
        return Component.textOfChildren(
            text("${replay.name()} ", NamedTextColor.RED),
            text("(${replay.check()})  ", NamedTextColor.GRAY),
            text(String.format(Locale.ROOT, "%.1fs / %.1fs  ", now, total)),
            text("$speed  ${if (session.paused) "Paused" else "Playing"}  ${if (session.firstPerson) "First person" else "Free camera"}",
                NamedTextColor.GRAY))
    }

    // ---- controls ----

    private fun button(material: Material, name: String, action: String, vararg lore: String): ItemStack {
        val item = ItemStack(material)
        item.editMeta {
            it.displayName(text(name, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
            it.lore(lore.map { line -> text(line, NamedTextColor.GRAY).decoration(TextDecoration.ITALIC, false) })
            it.persistentDataContainer.set(buttonKey, PersistentDataType.STRING, action)
        }
        return item
    }

    private fun giveButtons(session: Session) {
        val inventory = session.viewer.inventory
        inventory.setItem(1, button(Material.CLOCK, "Restart", "restart", "Watch from the start"))
        inventory.setItem(3, button(Material.ARROW, "Slower", "slower", "Speeds: x0.25, x0.5, x1, x2, x4"))
        inventory.setItem(4, if (session.paused) button(Material.LIME_DYE, "Play", "pause") else button(Material.GRAY_DYE, "Pause", "pause"))
        inventory.setItem(5, button(Material.SPECTRAL_ARROW, "Faster", "faster", "Speeds: x0.25, x0.5, x1, x2, x4"))
        inventory.setItem(7, if (session.firstPerson) button(Material.ENDER_EYE, "Free camera", "camera", "Fly around and watch from anywhere")
            else button(Material.SPYGLASS, "First person", "camera", "See through ${session.replay.name()}'s eyes"))
        inventory.setItem(8, button(Material.BARRIER, "Stop watching", "stop", "Go back to where you were"))
    }

    private fun updateCamera(session: Session) {
        val suspect = session.figures[session.replay.player()] ?: return
        // in first person you'd be inside their figure, so it's hidden
        if (session.firstPerson) session.viewer.hideEntity(plugin, suspect) else session.viewer.showEntity(plugin, suspect)
    }

    /** Runs a replay control. Returns false if they aren't watching one. */
    fun control(viewer: Player, action: String): Boolean {
        val session = sessions[viewer.uniqueId] ?: return false
        when (action) {
            "pause" -> if (session.finished) restart(session) else session.paused = !session.paused
            "restart" -> restart(session)
            "slower" -> session.speed = SPEEDS.lastOrNull { it < session.speed } ?: session.speed
            "faster" -> session.speed = SPEEDS.firstOrNull { it > session.speed } ?: session.speed
            "camera" -> {
                session.firstPerson = !session.firstPerson
                updateCamera(session)
            }
            "stop" -> {
                stop(viewer, restore = true)
                plugin.tell(viewer, text("Stopped watching."))
                return true
            }
            else -> return false
        }
        giveButtons(session)
        return true
    }

    private fun restart(session: Session) {
        session.time = session.replay.start()
        session.nextMark = 0
        session.paused = false
        session.finished = false
    }

    private fun buttonIn(player: Player) =
        player.inventory.itemInMainHand.itemMeta?.persistentDataContainer?.get(buttonKey, PersistentDataType.STRING)

    @EventHandler(priority = EventPriority.LOWEST)
    fun onUse(event: PlayerInteractEvent) {
        if (!watching(event.player)) return
        event.isCancelled = true
        if (event.hand != EquipmentSlot.HAND) return
        buttonIn(event.player)?.let { control(event.player, it) }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onUseEntity(event: PlayerInteractEntityEvent) {
        if (!watching(event.player)) return
        event.isCancelled = true
        if (event.hand != EquipmentSlot.HAND) return
        buttonIn(event.player)?.let { control(event.player, it) }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onHitWhileWatching(event: EntityDamageByEntityEvent) {
        val damager = event.damager
        if (damager is Player && watching(damager)) {
            event.isCancelled = true
            buttonIn(damager)?.let { control(damager, it) }
        }
        if (event.entity.scoreboardTags.contains(TAG)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onHurt(event: EntityDamageEvent) {
        val player = event.entity as? Player ?: return
        if (watching(player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onDrop(event: PlayerDropItemEvent) {
        if (watching(event.player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onSwap(event: PlayerSwapHandItemsEvent) {
        if (watching(event.player)) event.isCancelled = true
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun onClick(event: InventoryClickEvent) {
        val player = event.whoClicked as? Player ?: return
        if (watching(player)) event.isCancelled = true
    }

    @EventHandler
    fun onJoin(event: PlayerJoinEvent) {
        val player = event.player
        // people watching a replay stay hidden
        for (id in sessions.keys) Bukkit.getPlayer(id)?.let { player.hidePlayer(plugin, it) }
        // the server went down while they were watching
        if (player.persistentDataContainer.has(returnKey)) Bukkit.getScheduler().runTask(plugin, Runnable { restore(player) })
    }

    @EventHandler
    fun onQuit(event: PlayerQuitEvent) {
        if (watching(event.player)) stop(event.player, restore = true)
    }

    private companion object {
        const val TAG = "sentinel_replay"
        val SPEEDS = listOf(0.25, 0.5, 1.0, 2.0, 4.0)
        val RED: Color = Color.fromRGB(0xE04848)
        val MANNEQUIN: Class<*>? = runCatching { Class.forName("org.bukkit.entity.Mannequin") }.getOrNull()
    }
}
