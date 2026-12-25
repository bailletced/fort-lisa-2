package fortlisa.battle.application.replay

import fortlisa.battle.domain.api.StartBattle

/**
 * What makes a replay playable (docs/data-formats.md §Replay), owned here so that the reader and the playback agree:
 * the reader turns a problem into a ContentException, the use cases into an IllegalArgumentException.
 */
object ReplayFormat {
    /** `format` of a replay file. */
    const val VERSION = 1

    /**
     * The latest tick a replay may start its battle at: the largest `maxTicks` of a scenario (docs/data-formats.md
     * §Scénario). Nothing bounds DEPLOY, so a later start could keep a replay in DEPLOY for hours.
     */
    const val LAST_START_TICK = 72_000

    /** A problem of a replay, at [key]. */
    data class Problem(val key: String, val message: String)

    /** Commands sorted by tick, whose first StartBattle comes at a tick in 0..[LAST_START_TICK]. */
    fun problemOf(commands: List<RecordedCommand>): Problem? {
        val firstStart = commands.firstOrNull { it.command is StartBattle }
        return when {
            // sortedBy is stable: equal to its sorted copy means sorted.
            commands != commands.sortedBy { it.tick } -> Problem("commands", "not sorted by tick")

            firstStart == null -> Problem("commands", "no StartBattle: the battle would never start")

            firstStart.tick !in 0..LAST_START_TICK ->
                Problem("commands", "StartBattle at tick ${firstStart.tick}, outside 0..$LAST_START_TICK")

            else -> null
        }
    }
}
