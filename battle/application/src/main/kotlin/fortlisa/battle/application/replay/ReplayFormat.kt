package fortlisa.battle.application.replay

/**
 * What makes a replay playable (docs/data-formats.md §Replay), owned here so that the reader and the playback agree:
 * the reader turns a problem into a ContentException, the use cases into an IllegalArgumentException.
 */
object ReplayFormat {
    /** `format` of a replay file. */
    const val VERSION = 1

    /** The type of a recorded StartBattle, the only command of J1. */
    const val START_BATTLE = "StartBattle"

    /**
     * The latest tick a replay may start its battle at: the largest `maxTicks` of a scenario (docs/data-formats.md
     * §Scénario). Nothing bounds DEPLOY, so a later start could keep a replay in DEPLOY for hours.
     */
    const val LAST_START_TICK = 72_000

    /** A problem of a replay, at [key] (`commands`, `commands[1].type`). */
    data class Problem(val key: String, val message: String)

    /** Commands sorted by tick, of known types, whose first StartBattle comes at a tick in 0..[LAST_START_TICK]. */
    fun problemOf(commands: List<RecordedCommand>): Problem? {
        val unknown = commands.indexOfFirst { it.type != START_BATTLE }
        val firstStart = commands.firstOrNull { it.type == START_BATTLE }
        return when {
            unknown >= 0 -> Problem("commands[$unknown].type", "unknown command type '${commands[unknown].type}'")

            // sortedBy is stable: equal to its sorted copy means sorted.
            commands != commands.sortedBy { it.tick } -> Problem("commands", "not sorted by tick")

            firstStart == null -> Problem("commands", "no StartBattle: the battle would never start")

            firstStart.tick !in 0..LAST_START_TICK ->
                Problem("commands", "StartBattle at tick ${firstStart.tick}, outside 0..$LAST_START_TICK")

            else -> null
        }
    }
}
