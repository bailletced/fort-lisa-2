package fortlisa.apps.server.runner

import fortlisa.apps.server.ServerTestData.output
import fortlisa.battle.application.reader.Fingerprints
import fortlisa.battle.application.replay.Expected
import fortlisa.battle.application.replay.RecordedCommand
import fortlisa.battle.application.replay.Replay
import fortlisa.battle.domain.api.EndReason
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.TickOutput
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals

/**
 * `/replay play` (architecture.md §Serveur): commands at their tick (engine.md §2), expected hashes compared as
 * VerifyReplay does (contracts.md C5). Hand-built outputs: no match runs here.
 */
internal class ReplayScriptTest {
    @Test
    fun `a command recorded at tick t is due just before the step that produces tick t`() {
        val script = ReplayScript(
            replay(commands = listOf(RecordedCommand(tick = 3, playerId = 0, type = "StartBattle"))),
        )

        val dueByTick = (0..4).associateWith { script.commandsFor(it) }

        assertEquals(listOf(StartBattle(0)), dueByTick.getValue(3))
        assertEquals(emptyList(), dueByTick.filterKeys { it != 3 }.values.flatten())
    }

    @Test
    fun `a replay ReplayFormat cannot play fails when it is loaded`() {
        val error = assertThrows<IllegalArgumentException> {
            ReplayScript(replay(commands = listOf(RecordedCommand(tick = 0, playerId = 0, type = "PlaceUnit"))))
        }

        assertEquals("commands[0].type: unknown command type 'PlaceUnit'", error.message)
    }

    @Test
    fun `matching hashes and end give REPLAY OK at the end`() {
        val script = ReplayScript(
            replay(expected(endTick = 150, finalHash = 0x15, hashes = mapOf(0 to 0x0L, 100 to 0x10L))),
        )

        val lines = listOf(tick(0, 0x0), tick(100, 0x10), tick(150, 0x15, ended = true)).flatMap(script::check)

        assertEquals(listOf("REPLAY OK tick=150 hash=0000000000000015"), lines)
    }

    @Test
    fun `the first differing hash is reported once, as DIVERGED`() {
        val script = ReplayScript(
            replay(expected(endTick = 250, finalHash = 0x25, hashes = mapOf(100 to 0x10L, 200 to 0x20L))),
        )

        val lines = listOf(tick(100, 0xbad), tick(200, 0xbad), tick(250, 0xbad, ended = true)).flatMap(script::check)

        assertEquals(listOf("DIVERGED tick=100 expected=0000000000000010 actual=0000000000000bad"), lines)
    }

    @Test
    fun `an expected tick the battle never reached diverges with actual 0`() {
        val script = ReplayScript(
            replay(expected(endTick = 250, finalHash = 0x25, hashes = mapOf(100 to 0x10L, 200 to 0x20L))),
        )

        val lines = listOf(tick(100, 0x10), tick(180, 0x18, ended = true)).flatMap(script::check)

        assertEquals(listOf("DIVERGED tick=200 expected=0000000000000020 actual=0000000000000000"), lines)
    }

    @Test
    fun `a battle still running at the expected end tick diverges there, with the hash of that tick`() {
        val script = ReplayScript(replay(expected(endTick = 150, finalHash = 0x15, hashes = mapOf(100 to 0x10L))))

        val lines = listOf(tick(100, 0x10), tick(150, 0x99)).flatMap(script::check)

        assertEquals(listOf("DIVERGED tick=150 expected=0000000000000015 actual=0000000000000099"), lines)
    }

    @Test
    fun `a replay without expected values only plays its commands`() {
        val script = ReplayScript(replay(expected = null))

        assertEquals(emptyList(), listOf(tick(0, 0x1), tick(1, 0x2, ended = true)).flatMap(script::check))
    }

    private fun tick(tick: Int, hash: Long, ended: Boolean = false): TickOutput =
        output(tick, units = emptyList()).copy(
            stateHash = hash,
            phase = if (ended) MatchPhase.ENDED else MatchPhase.BATTLE,
        )

    private fun expected(endTick: Int, finalHash: Long, hashes: Map<Int, Long>) =
        Expected(endTick = endTick, winner = null, reason = EndReason.TIMEOUT, finalHash = finalHash, hashes = hashes)

    private fun replay(
        expected: Expected? = null,
        commands: List<RecordedCommand> = listOf(RecordedCommand(tick = 0, playerId = 0, type = "StartBattle")),
    ) = Replay(
        format = 1,
        engineVersion = "0.1.0",
        seed = 1,
        arenaId = "flat-small",
        fingerprints = Fingerprints(arenaSha256 = "a", scenarioSha256 = "s", contentSha256 = "c"),
        scenarioId = "mixed-20v20",
        commands = commands,
        expected = expected,
    )
}
