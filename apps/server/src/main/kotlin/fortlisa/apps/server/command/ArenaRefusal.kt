package fortlisa.apps.server.command

import fortlisa.apps.server.arena.ArenaGenerator
import fortlisa.apps.server.chat.ChatLines
import fortlisa.battle.domain.def.ArenaDef

/**
 * The `ERROR arenas/<id>.yaml: …` line that refuses [arena] when ArenaGenerator.check does (a block Minecraft does not
 * know), null when it passes. Checked on the command thread, so that the tick task never meets an unknown block.
 */
internal fun arenaRefusal(arena: ArenaDef): String? = try {
    ArenaGenerator.check(arena)
    null
} catch (error: IllegalArgumentException) {
    ChatLines.error("arenas/${arena.id}.yaml", error.message)
}
