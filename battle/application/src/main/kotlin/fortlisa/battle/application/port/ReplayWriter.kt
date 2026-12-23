package fortlisa.battle.application.port

import fortlisa.battle.application.replay.Replay

/** Implemented by battle:infra-trace. */
interface ReplayWriter {
    fun write(location: String, replay: Replay)
}
