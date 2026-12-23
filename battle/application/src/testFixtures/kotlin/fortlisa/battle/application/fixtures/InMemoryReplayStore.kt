package fortlisa.battle.application.fixtures

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.replay.Replay

/** Fake of ReplayReader and ReplayWriter: a replay written at a location is read back from it. */
class InMemoryReplayStore :
    ReplayReader,
    ReplayWriter {
    private val byLocation = LinkedHashMap<String, Replay>()

    /** Every written location, in the order of their first write. */
    val locations: List<String> get() = byLocation.keys.toList()

    override fun read(location: String): Replay =
        byLocation[location] ?: throw ContentException(location, null, "no replay at '$location'")

    override fun write(location: String, replay: Replay) {
        byLocation[location] = replay
    }
}
