package fortlisa.battle.infra.trace

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.Team
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class JsonReplayTest {
    @TempDir
    lateinit var dir: Path

    private val replay = Replay(
        format = 1,
        engineVersion = "0.1.0",
        seed = -3,
        arenaId = "flat-small",
        fingerprints = Fingerprints("a".repeat(64), "b".repeat(64), "c".repeat(64)),
        scenarioId = "pikemen-vs-troll",
        commands = listOf(RecordedCommand(0, 0, "StartBattle"), RecordedCommand(0, 1, "StartBattle")),
        expected = Expected(
            endTick = 1834,
            winner = Team.RED,
            reason = EndReason.ELIMINATION,
            finalHash = -2L, // fffffffffffffffe: the hash is unsigned in text form
            hashes = mapOf(0 to 0xa3f1L, 100 to Long.MIN_VALUE),
        ),
    )

    private fun location(name: String) = dir.resolve(name).toString()

    private fun written(replay: Replay): String {
        val location = location("written.replay.json")
        JsonReplayWriter().write(location, replay)
        return Files.readString(Path.of(location))
    }

    private fun readText(text: String): Replay {
        val location = location("hand.replay.json")
        Files.writeString(Path.of(location), text)
        return JsonReplayReader().read(location)
    }

    private fun failure(text: String): ContentException = assertFailsWith<ContentException> { readText(text) }

    @Test
    fun `a written replay reads back equal, with or without expected outcome`() {
        val location = location("goldens/round.replay.json")

        JsonReplayWriter().write(location, replay)
        JsonReplayWriter().write(
            location("open.replay.json"),
            replay.copy(expected = replay.expected?.copy(winner = null)),
        )
        JsonReplayWriter().write(location("none.replay.json"), replay.copy(expected = null))

        assertEquals(replay, JsonReplayReader().read(location))
        assertEquals(null, JsonReplayReader().read(location("open.replay.json")).expected?.winner)
        assertEquals(replay.copy(expected = null), JsonReplayReader().read(location("none.replay.json")))
    }

    @Test
    fun `the file follows data-formats md, hashes as 16 hexadecimal digits sorted by tick`() {
        val text = written(replay.copy(expected = replay.expected?.copy(hashes = mapOf(100 to 1L, 0 to 2L))))

        assertEquals(
            """
            {
                "format": 1,
                "engineVersion": "0.1.0",
                "seed": -3,
                "arena": {
                    "id": "flat-small",
                    "sha256": "${"a".repeat(64)}"
                },
                "scenario": {
                    "id": "pikemen-vs-troll",
                    "sha256": "${"b".repeat(64)}"
                },
                "content": {
                    "sha256": "${"c".repeat(64)}"
                },
                "commands": [
                    {
                        "tick": 0,
                        "playerId": 0,
                        "type": "StartBattle"
                    },
                    {
                        "tick": 0,
                        "playerId": 1,
                        "type": "StartBattle"
                    }
                ],
                "expected": {
                    "endTick": 1834,
                    "winner": "red",
                    "reason": "elimination",
                    "finalHash": "fffffffffffffffe",
                    "hashes": {
                        "0": "0000000000000002",
                        "100": "0000000000000001"
                    }
                }
            }
            
            """.trimIndent(),
            text,
        )
    }

    /** JSON written with single quotes, for readable replacements. */
    private fun q(text: String) = text.replace('\'', '"')

    @Test
    fun `an unknown key is refused with its path`() {
        val text = written(replay).replace(q("'winner': 'red'"), q("'winner': 'red', 'mvp': 3"))

        val error = failure(text)

        assertEquals("expected.mvp", error.key)
        assertEquals(dir.resolve("hand.replay.json").toString(), error.file)
    }

    @Test
    fun `a missing key, a wrong type or a bad value is refused with its path`() {
        val text = written(replay)

        assertEquals("seed", failure(text.replace(q("'seed': -3,"), "")).key)
        assertEquals("seed", failure(text.replace(q("'seed': -3"), q("'seed': '-3'"))).key)
        assertEquals("format", failure(text.replace(q("'format': 1"), q("'format': 2"))).key)
        assertEquals("expected.winner", failure(text.replace(q("'red'"), q("'green'"))).key)
        assertEquals("expected.reason", failure(text.replace(q("'elimination'"), q("'surrender'"))).key)
        assertEquals("expected.finalHash", failure(text.replace("fffffffffffffffe", "FFFFFFFFFFFFFFFE")).key)
        assertEquals("expected.hashes.100", failure(text.replace("8000000000000000", "80")).key)
        assertEquals("expected.hashes.x", failure(text.replace(q("'100':"), q("'x':"))).key)
        assertEquals("arena.sha256", failure(text.replace("a".repeat(64), "a".repeat(63))).key)
        assertEquals("expected.hashes.-100", failure(text.replace(q("'100':"), q("'-100':"))).key)
        assertEquals("commands[0].tick", failure(text.replace(q("'tick': 0,"), q("'tick': 3000000000,"))).key)
    }

    @Test
    fun `commands that ReplayFormat refuses are a content error at its key`() {
        val unknown = listOf(RecordedCommand(0, 0, "StartBattle"), RecordedCommand(4, 0, "PlaceUnit"))

        val error = failure(written(replay.copy(commands = unknown)))

        assertEquals("commands[1].type", error.key)
        assertEquals("${error.file}: commands[1].type: unknown command type 'PlaceUnit'", error.message)
    }

    @Test
    fun `a replay without the expected key reads with no expected outcome`() {
        val text = written(replay.copy(expected = null)).replace(Regex(""",\s*"expected": null"""), "")

        assertEquals(replay.copy(expected = null), readText(text))
    }

    @Test
    fun `a missing file or a file that is not JSON is a content error naming it`() {
        val missing = location("missing.replay.json")

        assertEquals(missing, assertFailsWith<ContentException> { JsonReplayReader().read(missing) }.file)
        assertEquals(null, failure("{ not json").key)
        assertEquals(null, failure("[]").key)
    }
}
