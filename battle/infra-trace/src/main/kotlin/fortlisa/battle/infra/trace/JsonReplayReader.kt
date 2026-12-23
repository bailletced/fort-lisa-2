package fortlisa.battle.infra.trace

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.reader.ReplayReader
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Team
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path

/**
 * Reads a `*.replay.json` (data-formats.md §Replay) strictly: an unknown or missing key, a wrong type, an unknown
 * enumeration value or command type, unsorted commands are a ContentException naming the file and the key path.
 * `expected` may be null or absent.
 */
class JsonReplayReader : ReplayReader {
    override fun read(location: String): Replay {
        val text = try {
            Files.readString(Path.of(location))
        } catch (e: IOException) {
            failIn(location, null, "cannot read the replay: ${e.message}", e)
        }
        val root = try {
            Json.parseToJsonElement(text)
        } catch (e: SerializationException) {
            failIn(location, null, "invalid JSON: ${e.message}", e)
        }
        return replay(JsonFields.root(location, root, ROOT_KEYS))
    }

    private fun replay(fields: JsonFields): Replay {
        val format = fields.int("format")
        if (format != FORMAT) fields.fail("format", "unsupported format $format, expected $FORMAT")
        val arena = fields.child("arena", setOf("id", "sha256"))
        val scenario = fields.child("scenario", setOf("id", "sha256"))
        return Replay(
            format = format,
            engineVersion = fields.string("engineVersion"),
            seed = fields.long("seed"),
            arenaId = arena.string("id"),
            fingerprints = Fingerprints(
                arenaSha256 = arena.sha256("sha256"),
                scenarioSha256 = scenario.sha256("sha256"),
                contentSha256 = fields.child("content", setOf("sha256")).sha256("sha256"),
            ),
            scenarioId = scenario.string("id"),
            commands = commands(fields),
            expected = fields.childOrNull("expected", EXPECTED_KEYS)?.let(::expected),
        )
    }

    private fun commands(fields: JsonFields): List<RecordedCommand> {
        val commands = fields.children("commands", setOf("tick", "playerId", "type")).map { command ->
            val type = command.string("type")
            if (type !in COMMAND_TYPES) command.fail("type", "unknown command type '$type'")
            RecordedCommand(command.int("tick"), command.int("playerId"), type)
        }
        if (commands.zipWithNext().any { (a, b) -> a.tick > b.tick }) fields.fail("commands", "not sorted by tick")
        return commands
    }

    private fun expected(fields: JsonFields): Expected {
        val hashes = fields.child("hashes", allowed = null)
        return Expected(
            endTick = fields.int("endTick"),
            winner = if (fields.isNull("winner")) null else fields.enum("winner", Team.entries),
            reason = fields.enum("reason", EndReason.entries),
            finalHash = fields.hash("finalHash"),
            hashes = hashes.keys.associate { key ->
                val tick = key.toIntOrNull()?.takeIf { it >= 0 } ?: hashes.fail(key, "not a tick")
                tick to hashes.hash(key)
            },
        )
    }

    private companion object {
        const val FORMAT = 1
        val ROOT_KEYS = setOf("format", "engineVersion", "seed", "arena", "scenario", "content", "commands", "expected")
        val EXPECTED_KEYS = setOf("endTick", "winner", "reason", "finalHash", "hashes")
        val COMMAND_TYPES = setOf("StartBattle")
    }
}

/** The message repeats the file and the key path, as the content loader does. */
internal fun failIn(file: String, keyPath: String?, message: String, cause: Throwable? = null): Nothing {
    val error = ContentException(file, keyPath, listOfNotNull(file, keyPath, message).joinToString(": "))
    throw error.apply { if (cause != null) initCause(cause) }
}
