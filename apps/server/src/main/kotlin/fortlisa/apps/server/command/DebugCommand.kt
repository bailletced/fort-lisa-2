package fortlisa.apps.server.command

import fortlisa.apps.server.debug.NavDebugView
import net.minestom.server.command.builder.Command
import net.minestom.server.command.builder.arguments.ArgumentType

/** `/debug nav`: toggles the particles of [NavDebugView] (architecture.md §Serveur). */
class DebugCommand(navDebugView: NavDebugView) : Command("debug") {
    init {
        addSyntax({ sender, _ ->
            sender.sendMessage("debug nav " + if (navDebugView.toggle()) "on" else "off")
        }, ArgumentType.Literal("nav"))
    }
}
