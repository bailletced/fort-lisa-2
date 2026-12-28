package fortlisa.battle.infra.trace

import fortlisa.battle.application.reader.ContentException
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.api.Interact
import fortlisa.battle.domain.api.JoinSiege
import fortlisa.battle.domain.api.LeaveSiege
import fortlisa.battle.domain.api.MoveHero
import fortlisa.battle.domain.api.OrderArmy
import fortlisa.battle.domain.api.StartBattle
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
        commands = listOf(RecordedCommand(0, StartBattle(0)), RecordedCommand(0, StartBattle(1))),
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
    fun `every command of a siege reads back equal, to the last bit of its numbers`() {
        val siege = listOf(
            JoinSiege(7),
            MoveHero(7, x = 0.1 + 0.2, z = 1e-7, elevation = -1.5, yaw = -3.0),
            HeroStrike(7, ability = 1),
            OrderArmy(7, ArmyOrder.RALLY),
            Interact(7),
            LeaveSiege(7),
        ).map { RecordedCommand(3, it) }
        val played = replay.copy(commands = replay.commands + siege)

        assertEquals(played, readText(written(played)))
    }

    @Test
    fun `a command of an unknown type, with a key of another type or a wrong value, is a content error`() {
        val move = RecordedCommand(4, MoveHero(0, x = 1.0, z = 2.0, elevation = 0.0, yaw = 0.0))
        val text = written(replay.copy(commands = replay.commands + move))

        val error = failure(text.replace("MoveHero", "PlaceUnit"))
        assertEquals("${error.file}: commands[2].type: unknown command type 'PlaceUnit'", error.message)
        assertEquals("commands[2].x", failure(text.replace("MoveHero", "HeroStrike")).key)
        assertEquals("commands[2].z", failure(text.replace(q("'z': 2.0"), q("'z': 1e999"))).key)
    }

    @Test
    fun `commands that ReplayFormat refuses are a content error at its key`() {
        val late = listOf(RecordedCommand(4, StartBattle(0)), RecordedCommand(0, StartBattle(0)))

        assertEquals("commands", failure(written(replay.copy(commands = late))).key)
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
