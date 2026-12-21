package info.xcharlottex.sentinelanticheat

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.NamedTextColor
import net.kyori.adventure.text.format.TextColor
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Material
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.Listener
import org.bukkit.event.inventory.ClickType
import org.bukkit.event.inventory.InventoryClickEvent
import org.bukkit.event.inventory.InventoryDragEvent
import org.bukkit.inventory.Inventory
import org.bukkit.inventory.InventoryHolder
import org.bukkit.inventory.ItemFlag
import org.bukkit.inventory.ItemStack
import org.bukkit.inventory.meta.SkullMeta
import java.util.UUID

private val BLUE = TextColor.color(0x577BFF)

/** A chest menu. Each screen fills itself and handles its own clicks. */
internal abstract class Menu(protected val plugin: SentinelAnticheat, protected val viewer: Player, rows: Int, title: String) : InventoryHolder {

    private val inventory: Inventory = Bukkit.createInventory(this, rows * 9,
        Component.textOfChildren(text("Sentinel-AC ", BLUE), text(title, NamedTextColor.DARK_GRAY)))

    override fun getInventory() = inventory

    fun open() {
        redraw()
        viewer.openInventory(inventory)
    }

    fun redraw() {
        val pane = ItemStack(Material.GRAY_STAINED_GLASS_PANE).apply { editMeta { it.isHideTooltip = true } }
        for (slot in 0 until inventory.size) inventory.setItem(slot, pane)
        fill()
    }

    protected abstract fun fill()

    abstract fun click(slot: Int, type: ClickType)

    protected fun set(slot: Int, item: ItemStack) = inventory.setItem(slot, item)

    protected fun say(message: String) = plugin.tell(viewer, text(message))

    protected fun can(permission: String): Boolean {
        if (viewer.hasPermission(permission)) return true
        say("You can't use that.")
        return false
    }
}

internal fun item(material: Material, name: String, vararg lore: String, colour: TextColor = NamedTextColor.WHITE, glow: Boolean = false): ItemStack {
    val item = ItemStack(material)
    item.editMeta { meta ->
        meta.displayName(text(name, colour).decoration(TextDecoration.ITALIC, false).decorate(TextDecoration.BOLD))
        meta.lore(lore.map { line(it) })
        meta.addItemFlags(*ItemFlag.values())
        if (glow) meta.setEnchantmentGlintOverride(true)
    }
    return item
}

private fun line(text: String): Component =
    text(text, if (text.startsWith("Click") || text.startsWith("Left") || text.startsWith("Right")) BLUE else NamedTextColor.GRAY)
        .decoration(TextDecoration.ITALIC, false)

/** The first screen /sentinel opens. */
internal class MainMenu(plugin: SentinelAnticheat, viewer: Player) : Menu(plugin, viewer, 3, "Staff") {

    override fun fill() {
        val settings = plugin.settings()
        val rules = settings.punishments()
        val online = Bukkit.getOnlinePlayers().size
        set(4, item(Material.SHIELD, "Sentinel-AC ${plugin.pluginMeta.version}",
            "Checks on: ${settings.running().size} of ${Check.entries.size}", "Players online: $online", colour = BLUE))
        set(10, item(Material.PLAYER_HEAD, "Players", "See who's online and their flags.", "Kick, ban, teleport or clear flags.", "", "Click to open"))
        set(12, item(Material.COMPARATOR, "Checks", "Turn checks on or off, and pick", "what each one does when it flags.", "", "Click to open"))
        set(14, item(if (rules.enabled()) Material.IRON_SWORD else Material.WOODEN_SWORD, "Punishments",
            "Automatic kicks and bans: ${if (rules.enabled()) "on" else "off"}",
            "Ban after ${rules.banAt()} flags in ${Punishments.describe(java.time.Duration.ofMillis(rules.windowMillis()))}",
            "Ban length: ${Punishments.describe(rules.banLength())}",
            "Punish staff too: ${if (rules.punishStaff()) "yes" else "no"}",
            "", "Left-click to turn ${if (rules.enabled()) "off" else "on"}",
            "Right-click to ${if (rules.punishStaff()) "stop punishing" else "also punish"} staff", glow = rules.enabled()))
        val xray = plugin.antiXray().worlds()
        val xrayOn = xray.isNotEmpty() && xray.all { it.now != AntiXray.Mode.OFF }
        set(16, item(Material.DIAMOND_ORE, "Anti-Xray",
            "Hides ores from x-ray clients: ${if (xrayOn) "on" else if (xray.any { it.now != AntiXray.Mode.OFF }) "some worlds" else "off"}",
            *(if (plugin.antiXray().restartNeeded()) arrayOf("Restart the server to apply changes") else emptyArray()),
            "", "Click to open", glow = xrayOn))
        val database = settings.database()
        set(20, item(Material.ENDER_EYE, "Sentinel-Database",
            if (!database.hasKey()) "Not signed up yet, it does this by itself" else "Connected: ${if (database.enabled()) "on" else "off"}",
            "Report bans: ${if (database.reportBans()) "yes" else "no"}",
            "Check players on join: ${if (database.checkOnJoin()) "yes" else "no"}",
            "", "Left-click to turn ${if (database.enabled()) "off" else "on"}", "Right-click to test the key", glow = database.enabled()))
        set(22, item(Material.REPEATER, "Reload config", "Load changes made to config.yml.", "", "Click to reload"))
        val discord = settings.discord()
        val hasUrl = Discord.validUrl(discord.webhookUrl())
        set(24, if (!hasUrl) item(Material.BELL, "Discord alerts", "No webhook set yet.", "Add discord.webhook-url to", "config.yml, then reload.")
        else item(Material.BELL, "Discord alerts",
            "Sending to Discord: ${if (discord.enabled()) "on" else "off"}",
            "", "Left-click to turn ${if (discord.enabled()) "off" else "on"}", "Right-click to send a test", glow = discord.enabled()))
    }

    override fun click(slot: Int, type: ClickType) {
        when (slot) {
            10 -> PlayersMenu(plugin, viewer, 0).open()
            12 -> ChecksMenu(plugin, viewer).open()
            16 -> AntiXrayMenu(plugin, viewer).open()
            14 -> if (can("sentinel.checks")) {
                if (type.isRightClick) {
                    val staff = !plugin.settings().punishments().punishStaff()
                    plugin.setOption("punishments.punish-staff", staff)
                    say(if (staff) "Staff can now be kicked and banned too. Handy for testing." else "Staff won't be kicked or banned.")
                    redraw()
                    return
                }
                val on = !plugin.settings().punishments().enabled()
                plugin.setOption("punishments.enabled", on)
                say("Automatic punishments are now ${if (on) "on" else "off"}.")
                redraw()
            }
            24 -> if (can("sentinel.reload")) {
                if (!Discord.validUrl(plugin.settings().discord().webhookUrl())) return
                if (type.isRightClick) {
                    plugin.discord().test(viewer.name)
                    say("Sent a test message to Discord.")
                } else {
                    val on = !plugin.settings().discord().enabled()
                    plugin.setOption("discord.enabled", on)
                    say("Discord alerts are now ${if (on) "on" else "off"}.")
                    redraw()
                }
            }
            20 -> if (can("sentinel.reload")) {
                if (type.isRightClick) {
                    if (!plugin.settings().database().hasKey()) return say("Not signed up yet. Turn it on and it'll connect by itself.")
                    say("Testing the Sentinel-Database key...")
                    plugin.database().test { server ->
                        say(if (server != null) "Sentinel-Database is connected as $server." else "Sentinel-Database didn't accept the key. Check the console.")
                    }
                } else {
                    val on = !plugin.settings().database().enabled()
                    plugin.setOption("database.enabled", on)
                    say("Sentinel-Database is now ${if (on) "on" else "off"}.")
                    redraw()
                }
            }
            22 -> if (can("sentinel.reload")) {
                plugin.load()
                say("Config reloaded. ${plugin.status()}")
                redraw()
            }
        }
    }
}

/** Online players, most flagged first. */
internal class PlayersMenu(plugin: SentinelAnticheat, viewer: Player, private var page: Int) : Menu(plugin, viewer, 6, "Players") {

    private var shown: List<Player> = emptyList()

    override fun fill() {
        val players = Bukkit.getOnlinePlayers().filter { viewer.canSee(it) }
            .sortedWith(compareByDescending<Player> { Flags.total(plugin, it.persistentDataContainer) }.thenBy { it.name.lowercase() })
        val pages = maxOf(1, (players.size + 44) / 45)
        page = page.coerceIn(0, pages - 1)
        shown = players.drop(page * 45).take(45)
        shown.forEachIndexed { i, player -> set(i, head(player)) }

        set(45, item(Material.ARROW, "Back", "Click to go back"))
        set(49, item(Material.BOOK, "Page ${page + 1} of $pages", "${players.size} players online"))
        if (page > 0) set(48, item(Material.ARROW, "Previous page", "Click to go back a page"))
        if (page < pages - 1) set(50, item(Material.ARROW, "Next page", "Click for the next page"))
    }

    private fun head(player: Player): ItemStack {
        val data = player.persistentDataContainer
        val total = Flags.total(plugin, data)
        val lines = mutableListOf("Flags: $total")
        Check.entries.forEach { check ->
            val n = Flags.total(plugin, data, check)
            if (n > 0) lines += " ${check.label}: $n"
        }
        lines += listOf("", "Click to manage")
        val item = item(Material.PLAYER_HEAD, player.name, *lines.toTypedArray(),
            colour = if (total == 0) NamedTextColor.WHITE else NamedTextColor.RED)
        item.editMeta(SkullMeta::class.java) { it.setOwningPlayer(player) }
        return item
    }

    override fun click(slot: Int, type: ClickType) {
        when (slot) {
            45 -> MainMenu(plugin, viewer).open()
            48 -> { page--; redraw() }
            50 -> { page++; redraw() }
            else -> shown.getOrNull(slot)?.let { PlayerMenu(plugin, viewer, it.uniqueId).open() }
        }
    }
}

/** Everything staff can do to one player. */
internal class PlayerMenu(plugin: SentinelAnticheat, viewer: Player, private val target: UUID) : Menu(plugin, viewer, 3, "Player") {

    private var confirmBan = 0L

    private fun player() = Bukkit.getPlayer(target)

    override fun fill() {
        val player = player()
        if (player == null) {
            set(13, item(Material.BARRIER, "They left the server", "Click to go back"))
            set(18, item(Material.ARROW, "Back", "Click to go back"))
            return
        }
        val data = player.persistentDataContainer
        val lines = mutableListOf("Flags: ${Flags.total(plugin, data)}", "Ping: ${plugin.lag().ping(player)}ms", "Mode: ${player.gameMode.name.lowercase()}",
            "Edition: ${plugin.bedrock().info(player)?.describe() ?: "Java"}")
        Check.entries.forEach { check ->
            val n = Flags.total(plugin, data, check)
            if (n > 0) lines += " ${check.label}: $n"
        }
        val head = item(Material.PLAYER_HEAD, player.name, *lines.toTypedArray(), colour = BLUE)
        head.editMeta(SkullMeta::class.java) { it.setOwningPlayer(player) }
        set(4, head)

        val length = Punishments.describe(plugin.settings().punishments().banLength())
        set(10, item(Material.ENDER_PEARL, "Teleport to them", "Go to where they are.", "", "Click to teleport"))
        set(12, item(Material.IRON_DOOR, "Kick", "Kick them from the server.", "", "Click to kick"))
        val confirming = System.currentTimeMillis() - confirmBan < CONFIRM_MILLIS
        set(14, item(if (confirming) Material.TNT else Material.BARRIER, if (confirming) "Click again to ban" else "Ban",
            "Ban them for $length.", "", if (confirming) "Click again within 5 seconds" else "Click to ban",
            colour = NamedTextColor.RED, glow = confirming))
        set(16, item(Material.MILK_BUCKET, "Clear flags", "Wipe all their saved flags.", "", "Click to clear"))
        set(18, item(Material.ARROW, "Back", "Click to go back"))
    }

    override fun click(slot: Int, type: ClickType) {
        if (slot == 18) return PlayersMenu(plugin, viewer, 0).open()
        val player = player() ?: return PlayersMenu(plugin, viewer, 0).open()
        val by = viewer.name
        when (slot) {
            10 -> {
                viewer.closeInventory()
                viewer.teleport(player)
                say("Teleported to ${player.name}.")
            }
            12 -> if (can("sentinel.kick")) {
                viewer.closeInventory()
                plugin.punishments().kick(player.uniqueId, player.name, "Kicked by staff ($by)", by)
            }
            14 -> if (can("sentinel.ban")) {
                if (System.currentTimeMillis() - confirmBan < CONFIRM_MILLIS) {
                    viewer.closeInventory()
                    plugin.punishments().ban(player.uniqueId, player.name, "Banned by staff ($by)", by)
                } else {
                    confirmBan = System.currentTimeMillis()
                    redraw()
                }
            }
            16 -> if (can("sentinel.kick")) {
                plugin.flags().clear(player)
                say("Cleared ${player.name}'s flags.")
                redraw()
            }
        }
    }

    private companion object {
        const val CONFIRM_MILLIS = 5000L
    }
}

/** Every check. Left-click turns it on or off, right-click changes what it does. */
internal class ChecksMenu(plugin: SentinelAnticheat, viewer: Player) : Menu(plugin, viewer, 6, "Checks") {

    private val checks = Check.entries

    override fun fill() {
        val settings = plugin.settings()
        checks.forEachIndexed { i, check ->
            val rule = settings.rules().getValue(check)
            set(i, item(if (rule.enabled()) Material.LIME_DYE else Material.GRAY_DYE, check.label,
                if (rule.enabled()) "On" else "Off",
                "When flagged: ${rule.action().label()}",
                "Strikes for a flag: ${rule.strikes()}",
                "",
                "Left-click to turn ${if (rule.enabled()) "off" else "on"}",
                "Right-click to change what it does",
                colour = if (rule.enabled()) NamedTextColor.GREEN else NamedTextColor.GRAY))
        }
        set(49, item(Material.ARROW, "Back", "Click to go back"))
    }

    override fun click(slot: Int, type: ClickType) {
        if (slot == 49) return MainMenu(plugin, viewer).open()
        val check = checks.getOrNull(slot) ?: return
        if (!can("sentinel.checks")) return
        val rule = plugin.settings().rules().getValue(check)
        if (type.isRightClick) {
            val next = rule.action().next()
            plugin.setOption(check.path + ".action", next.name.lowercase())
            say("${check.label} will now: ${next.label()}.")
        } else {
            plugin.switchCheck(check, !rule.enabled())
            say("${check.label} is now ${if (rule.enabled()) "off" else "on"}.")
        }
        redraw()
    }
}

/** Stops items being taken out of menus and passes clicks on. */
internal class MenuListener : Listener {

    @EventHandler
    fun onClick(event: InventoryClickEvent) {
        val menu = event.inventory.getHolder(false) as? Menu ?: return
        event.isCancelled = true
        if (event.rawSlot in 0 until event.inventory.size) menu.click(event.rawSlot, event.click)
    }

    @EventHandler
    fun onDrag(event: InventoryDragEvent) {
        if (event.inventory.getHolder(false) is Menu) event.isCancelled = true
    }
}

/** Turns Paper's anti-xray on or off for every Overworld and Nether world. */
internal class AntiXrayMenu(plugin: SentinelAnticheat, viewer: Player) : Menu(plugin, viewer, 4, "Anti-Xray") {

    override fun fill() {
        val antiXray = plugin.antiXray()
        val worlds = antiXray.worlds()
        val next = worlds.map { it.next }.distinct().singleOrNull()
        set(4, item(Material.SPYGLASS, "Anti-Xray",
            "Hides ores in chunks before they're sent,",
            "so x-ray clients can't see them through stone.",
            "This is Paper's own anti-xray, Sentinel-AC",
            "just sets it up for you.",
            "",
            *worlds.map { w ->
                val change = if (w.now != w.next) " (${w.next.label} after restart)" else ""
                "${w.name} (${AntiXray.describe(w.environment)}): ${w.now.label}$change"
            }.toTypedArray(),
            colour = BLUE))
        set(11, item(Material.BARRIER, "Off", "Players get every block as it is.", "",
            if (next == AntiXray.Mode.OFF) "Selected" else "Click to choose", glow = next == AntiXray.Mode.OFF))
        set(13, item(Material.STONE, "Hide ores", "Ores out of sight look like stone.", "Lightest on the server.", "",
            if (next == AntiXray.Mode.HIDE) "Selected" else "Click to choose", glow = next == AntiXray.Mode.HIDE))
        set(15, item(Material.DIAMOND_ORE, "Fake ores", "Fills hidden areas with fake ores,", "so x-ray shows a mess.",
            "Strongest, a little more work for the server.", "",
            if (next == AntiXray.Mode.FAKE) "Selected" else "Click to choose", glow = next == AntiXray.Mode.FAKE))
        if (antiXray.restartNeeded()) {
            set(22, item(Material.CLOCK, "Restart needed", "Paper only loads anti-xray on start.", "Restart the server to apply the change.", colour = NamedTextColor.GOLD))
        }
        set(31, item(Material.ARROW, "Back", "Click to go back"))
    }

    override fun click(slot: Int, type: ClickType) {
        val mode = when (slot) {
            31 -> return MainMenu(plugin, viewer).open()
            11 -> AntiXray.Mode.OFF
            13 -> AntiXray.Mode.HIDE
            15 -> AntiXray.Mode.FAKE
            else -> return
        }
        if (!can("sentinel.reload")) return
        if (plugin.antiXray().set(mode)) {
            say(if (plugin.antiXray().restartNeeded()) "Anti-xray set to ${mode.label.lowercase()}. Restart the server to apply it."
                else "Anti-xray is set to ${mode.label.lowercase()}.")
        } else {
            say("Couldn't save the anti-xray settings. Check the console.")
        }
        redraw()
    }
}
