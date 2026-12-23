package fortlisa.battle.infra.trace

import fortlisa.battle.application.port.ReplayWriter
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.hash.StateHash
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.nio.file.Files
import java.nio.file.Path

/** Writes a `*.replay.json` (data-formats.md §Replay), pretty-printed so that goldens diff line by line. */
class JsonReplayWriter : ReplayWriter {
    private val json = Json { prettyPrint = true }

    override fun write(location: String, replay: Replay) {
        val path = Path.of(location)
        path.toAbsolutePath().parent?.let(Files::createDirectories)
        Files.writeString(path, json.encodeToString(JsonElement.serializer(), toJson(replay)) + "\n")
    }

    private fun toJson(replay: Replay): JsonObject = buildJsonObject {
        put("format", replay.format)
        put("engineVersion", replay.engineVersion)
        put("seed", replay.seed)
        putJsonObject("arena") {
            put("id", replay.arenaId)
            put("sha256", replay.fingerprints.arenaSha256)
        }
        putJsonObject("scenario") {
            put("id", replay.scenarioId)
            put("sha256", replay.fingerprints.scenarioSha256)
        }
        putJsonObject("content") { put("sha256", replay.fingerprints.contentSha256) }
        putJsonArray("commands") {
            for (command in replay.commands) {
                add(
                    buildJsonObject {
                        put("tick", command.tick)
                        put("playerId", command.playerId)
                        put("type", command.type)
                    },
                )
            }
        }
        put("expected", replay.expected?.let(::expected) ?: JsonNull)
    }

    private fun expected(expected: Expected): JsonObject = buildJsonObject {
        put("endTick", expected.endTick)
        put("winner", expected.winner?.let { JsonPrimitive(it.name.lowercase()) } ?: JsonNull)
        put("reason", expected.reason.name.lowercase())
        put("finalHash", StateHash.toHex(expected.finalHash))
        putJsonObject("hashes") {
            for ((tick, hash) in expected.hashes.entries.sortedBy { it.key }) {
                put(
                    tick.toString(),
                    StateHash.toHex(hash),
                )
            }
        }
    }
}
