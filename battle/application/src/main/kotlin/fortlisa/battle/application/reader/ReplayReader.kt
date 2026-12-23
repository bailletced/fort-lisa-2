package fortlisa.battle.application.reader

import fortlisa.battle.application.replay.Replay

/** Implemented by battle:infra-trace. */
interface ReplayReader {
    fun read(location: String): Replay
}
