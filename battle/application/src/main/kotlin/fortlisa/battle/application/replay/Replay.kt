package fortlisa.battle.application.replay

import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.domain.api.Command
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Team

/** The inputs of a match (docs/data-formats.md §Replay). */
data class Replay(
    val format: Int,
    val engineVersion: String,
    val seed: Long,
    val arenaId: String,
    val fingerprints: Fingerprints,
    val scenarioId: String,
    val commands: List<RecordedCommand>,
    val expected: Expected?,
)

/** [command] was applied at [tick]. */
data class RecordedCommand(val tick: Int, val command: Command)

/** hashes: ticks 0, 100, 200… */
data class Expected(
    val endTick: Int,
    val winner: Team?,
    val reason: EndReason,
    val finalHash: Long,
    val hashes: Map<Int, Long>,
)
