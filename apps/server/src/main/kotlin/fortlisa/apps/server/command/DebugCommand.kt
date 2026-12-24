package fortlisa.apps.server.command

import fortlisa.apps.server.chat.ChatLines
import fortlisa.apps.server.debug.NavDebugOverlay
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/** `/debug nav`: toggles the particles of [NavDebugOverlay] (architecture.md §Serveur). */
class DebugCommand(navDebugOverlay: NavDebugOverlay) : Command("debug") {
    init {
        setDefaultExecutor { sender, _ -> sender.sendMessage(ChatLines.USAGE_DEBUG) }
        addSyntax({ sender, _ ->
            sender.sendMessage(if (navDebugOverlay.toggle()) ChatLines.DEBUG_NAV_ON else ChatLines.DEBUG_NAV_OFF)
        }, ArgumentType.Literal("nav"))
    }
}
