package fortlisa.apps.server.command

import fortlisa.apps.server.debug.NavDebugOverlay
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/** `/debug nav`: toggles the particles of [NavDebugOverlay] (architecture.md §Serveur). */
class DebugCommand(navDebugOverlay: NavDebugOverlay) : Command("debug") {
    init {
        addSyntax({ sender, _ ->
            sender.sendMessage("debug nav " + if (navDebugOverlay.toggle()) "on" else "off")
        }, ArgumentType.Literal("nav"))
    }
}
