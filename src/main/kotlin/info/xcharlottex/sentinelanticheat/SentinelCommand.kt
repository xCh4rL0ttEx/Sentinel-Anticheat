package info.xcharlottex.sentinelanticheat

import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.command.Command
import org.bukkit.command.CommandSender
import org.bukkit.command.TabExecutor
import org.bukkit.entity.Player

/** The /sentinel command for staff. */
internal class SentinelCommand(private val plugin: SentinelAnticheat) : TabExecutor {

    private val actions = listOf("flags", "kick", "check", "reload", "freeze", "spectate", "back", "verbose", "replays", "replay")

    override fun onCommand(sender: CommandSender, command: Command, label: String, args: Array<out String>): Boolean {
        val action = args.firstOrNull()?.lowercase()
        // no arguments opens the staff menu
        if (action == null) {
            when {
                sender !is Player -> return false
                !plugin.isStaff(sender) -> plugin.tell(sender, text("You can't use that."))
                else -> MainMenu(plugin, sender).open()
            }
            return true
        }
        if (action !in actions) return false
        if (!canUse(sender, action)) {
            plugin.tell(sender, text("You can't use that."))
            return true
        }
        // these need a player, not the console
        if (action in listOf("spectate", "back", "verbose", "replays", "replay") && sender !is Player) {
            plugin.tell(sender, text("Only players can use that."))
            return true
        }
        return when (action) {
            "freeze" -> args.size == 2 && freeze(sender, args[1])
            "spectate" -> args.size == 2 && spectate(sender as Player, args[1])
            "back" -> back(sender as Player)
            "verbose" -> verbose(sender as Player, args.getOrNull(1))
            "replays" -> {
                ReplaysMenu(plugin, sender as Player, args.getOrNull(1), 0).open()
                true
            }
            "replay" -> args.size == 2 && replayControl(sender as Player, args[1])
            "flags" -> args.size == 2 && showFlags(sender, args[1])
            "kick" -> args.size >= 2 && kick(sender, args[1], args.drop(2).joinToString(" "))
            "check" -> args.size == 3 && switchCheck(sender, args[1], args[2])
            else -> reload(sender)
        }
    }

    private fun canUse(sender: CommandSender, action: String?) = when (action) {
        "flags" -> if (sender is Player) plugin.isStaff(sender) else true
        "kick" -> sender.hasPermission("sentinel.kick")
        "check" -> sender.hasPermission("sentinel.checks")
        "freeze" -> sender.hasPermission("sentinel.freeze")
        "spectate", "back", "verbose", "replays", "replay" -> sender is Player && plugin.isStaff(sender)
        else -> sender.hasPermission("sentinel.reload")
    }

    private fun showFlags(sender: CommandSender, name: String): Boolean {
        // works for players who have left too
        val player = Bukkit.getPlayerExact(name) ?: Bukkit.getOfflinePlayerIfCached(name)
        if (player == null) {
            plugin.tell(sender, text("No player found called $name."))
            return true
        }
        val totals = Check.entries
            .associateWith { Flags.total(plugin, player.persistentDataContainer, it) }
            .filterValues { it > 0 }
        val who = bold(player.name ?: name)
        if (totals.isEmpty()) {
            plugin.tell(sender, Component.textOfChildren(who, text(" has no flags.")))
            return true
        }
        val line = text().append(text("Flags for "), who, text(": "))
        totals.entries.forEachIndexed { i, (check, total) ->
            if (i > 0) line.append(text(", "))
            line.append(text(check.label, plugin.settings().highlight()), text(" $total"))
        }
        plugin.tell(sender, line.build())
        return true
    }

    private fun kick(sender: CommandSender, name: String, reason: String): Boolean {
        val player = Bukkit.getPlayerExact(name)
        if (player == null) {
            plugin.tell(sender, text("$name isn't online."))
            return true
        }
        val why = reason.ifBlank { "Kicked by staff" }
        player.kick(plugin.punishments().screen(false, why, null))

        val message = Component.textOfChildren(bold(player.name), text(" was kicked by ${sender.name} ($why)."))
        Bukkit.getOnlinePlayers().filter { it != sender && plugin.isStaff(it) }.forEach { plugin.tell(it, message) }
        plugin.tell(sender, message)
        plugin.logger.info("${player.name} was kicked by ${sender.name} ($why)")
        return true
    }

    private fun switchCheck(sender: CommandSender, name: String, state: String): Boolean {
        val check = Check.entries.find { it.path.equals(name, ignoreCase = true) } ?: return false
        val on = when (state.lowercase()) {
            "on" -> true
            "off" -> false
            else -> return false
        }
        plugin.switchCheck(check, on)
        plugin.tell(sender, Component.textOfChildren(
            text(check.label, plugin.settings().highlight()),
            text(if (on) " is now on." else " is now off."),
        ))
        plugin.logger.info("${sender.name} turned ${check.label} ${if (on) "on" else "off"}")
        return true
    }

    private fun reload(sender: CommandSender): Boolean {
        plugin.load()
        plugin.tell(sender, text("Config reloaded. ${plugin.status()}"))
        return true
    }

    private fun freeze(sender: CommandSender, name: String): Boolean {
        val player = Bukkit.getPlayerExact(name) ?: return true.also { plugin.tell(sender, text("$name isn't online.")) }
        val on = plugin.staffTools().toggleFreeze(player, sender.name)
        plugin.tell(sender, text(if (on) "Froze ${player.name}." else "Unfroze ${player.name}."))
        return true
    }

    private fun spectate(staff: Player, name: String): Boolean {
        val player = Bukkit.getPlayerExact(name) ?: return true.also { plugin.tell(staff, text("$name isn't online.")) }
        if (player == staff) return true.also { plugin.tell(staff, text("You can't spectate yourself.")) }
        plugin.staffTools().spectate(staff, player)
        return true
    }

    private fun back(staff: Player): Boolean {
        if (plugin.replayViewer().watching(staff)) {
            plugin.replayViewer().stop(staff, restore = true)
            plugin.tell(staff, text("Stopped watching."))
            return true
        }
        plugin.tell(staff, text(if (plugin.staffTools().stopSpectating(staff)) "Back where you were." else "You weren't spectating."))
        return true
    }

    private fun verbose(staff: Player, name: String?): Boolean {
        val target = name?.takeUnless { it.equals("off", ignoreCase = true) }?.let { Bukkit.getPlayerExact(it) }
        if (name != null && !name.equals("off", ignoreCase = true) && target == null) {
            plugin.tell(staff, text("$name isn't online."))
            return true
        }
        val on = plugin.staffTools().toggleVerbose(staff, target)
        plugin.tell(staff, text(if (on) "Showing every detection for ${target!!.name}. Run /sentinel verbose off to stop."
            else "Verbose mode is off."))
        return true
    }

    private fun replayControl(staff: Player, action: String): Boolean {
        if (!plugin.replayViewer().control(staff, action.lowercase())) plugin.tell(staff, text("You aren't watching a replay."))
        return true
    }

    private fun bold(name: String) = text(name).decorate(TextDecoration.BOLD)

    override fun onTabComplete(sender: CommandSender, command: Command, label: String, args: Array<out String>): List<String> {
        val action = args[0].lowercase()
        val options = when {
            args.size == 1 -> actions.filter { canUse(sender, it) }
            action !in actions || !canUse(sender, action) -> emptyList()
            args.size == 2 && action in listOf("flags", "kick", "freeze", "spectate", "replays") -> playersSeenBy(sender)
            args.size == 2 && action == "verbose" -> playersSeenBy(sender) + "off"
            args.size == 2 && action == "replay" -> listOf("pause", "restart", "slower", "faster", "stop")
            args.size == 2 && action == "check" -> Check.entries.map { it.path }
            args.size == 3 && action == "check" -> listOf("on", "off")
            else -> emptyList()
        }
        return options.filter { it.startsWith(args.last(), ignoreCase = true) }
    }

    private fun playersSeenBy(sender: CommandSender) =
        Bukkit.getOnlinePlayers().filter { sender !is Player || sender.canSee(it) }.map { it.name }
}
