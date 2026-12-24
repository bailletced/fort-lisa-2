package fortlisa.battle.domain.api

import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchTest {
    @Test
    fun `a new match has not ticked yet`() {
        val match = Match(TestDefinitions.duel(), seed = 1)

        assertEquals(-1, match.tick)
        assertEquals(MatchPhase.DEPLOY, match.phase)
        assertEquals(0L, match.stateHash)
        assertNull(match.battleStartTick)
        assertNull(match.result)
    }

    @Test
    fun `tick 0 spawns every unit by id, and only tick 0`() {
        val match = Match(TestDefinitions.mixed(), seed = 1)

        val first = match.step()
        val second = match.step()

        assertEquals(0, first.tick)
        assertEquals((1..20).map { UnitSpawned(it) }, first.events)
        assertTrue(second.events.isEmpty())
    }

    @Test
    fun `StartBattle applies at the next step and starts the battle that very tick`() {
        val match = Match(TestDefinitions.duel(), seed = 1)
        match.step()
        match.submit(StartBattle(0))
        assertEquals(MatchPhase.DEPLOY, match.phase)

        val output = match.step()

        // The first decisions of the battle follow in the same tick (engine.md §2, phase 3).
        assertEquals(
            listOf(
                BattleStarted,
                StateChanged(1, UnitStateKind.IDLE, UnitStateKind.MOVING),
                StateChanged(2, UnitStateKind.IDLE, UnitStateKind.MOVING),
            ),
            output.events,
        )
        assertEquals(MatchPhase.BATTLE, output.phase)
        assertEquals(1, match.battleStartTick)
    }

    @Test
    fun `UnitSpawned comes before the commands of tick 0`() {
        val match = Match(TestDefinitions.duel(), seed = 1)
        match.submit(StartBattle(0))

        val output = match.step()

        assertEquals(
            listOf(
                UnitSpawned(1),
                UnitSpawned(2),
                BattleStarted,
                StateChanged(1, UnitStateKind.IDLE, UnitStateKind.MOVING),
                StateChanged(2, UnitStateKind.IDLE, UnitStateKind.MOVING),
            ),
            output.events,
        )
        assertEquals(0, match.battleStartTick)
    }

    @Test
    fun `StartBattle outside DEPLOY is ignored without an event`() {
        val match = Match(TestDefinitions.duel(), seed = 1)
        match.submit(StartBattle(0))
        match.step()
        match.submit(StartBattle(1))

        val output = match.step()

        assertTrue(output.events.isEmpty())
        assertEquals(0, match.battleStartTick)
    }

    @Test
    fun `stepping an ended match is a misuse`() {
        val match = Match(TestDefinitions.duel(maxTicks = 1), seed = 1)
        match.submit(StartBattle(0))
        match.step()
        assertEquals(MatchPhase.ENDED, match.phase)

        assertFailsWith<IllegalStateException> { match.step() }
    }

    @Test
    fun `the output mirrors the units and carries the state hash`() {
        val match = Match(TestDefinitions.duel(), seed = 1)

        val output = match.step()

        assertEquals(
            UnitView(
                id = 2, team = Team.BLUE, type = "footman", x = 53.5, y = 65.0, z = 20.5, yaw = EngineMath.PI,
                state = UnitStateKind.IDLE, hp = 120.0, maxHp = 120.0, targetId = null,
                animation = "idle", animationStartTick = 0, behavior = BehaviorKind.ENGAGE,
            ),
            output.units[1],
        )
        assertTrue(output.projectiles.isEmpty())
        assertEquals(match.stateHash, output.stateHash)
        assertNotEquals(0L, output.stateHash)
    }

    @Test
    fun `three ticks of deployment give the frozen hash`() {
        // Frozen with an independent Python implementation: tick 2, every unit with stateTicks = 3, Rng(1) untouched.
        val match = Match(TestDefinitions.duel(), seed = 1)
        repeat(3) { match.step() }

        assertEquals(0x44ebab4898058614uL.toLong(), match.stateHash)
    }

    @Test
    fun `the hash moves with the tick even when nothing else does`() {
        val match = Match(TestDefinitions.duel(), seed = 1)

        assertNotEquals(match.step().stateHash, match.step().stateHash)
    }

    @Test
    fun `the seed is part of the state`() {
        assertNotEquals(
            Match(TestDefinitions.duel(), seed = 1).step().stateHash,
            Match(TestDefinitions.duel(), seed = 2).step().stateHash,
        )
    }

    @Test
    fun `every output is a fresh object that later ticks do not change`() {
        val match = Match(TestDefinitions.duel(), seed = 1)
        val first = match.step()
        val firstEvents = first.events.toList()

        val second = match.step()

        assertNotSame(first.units, second.units)
        assertEquals(firstEvents, first.events)
    }

    @Test
    fun `debug info is present iff the match was created with debug`() {
        assertNull(Match(TestDefinitions.duel(), seed = 1).step().debug)
        assertEquals(
            DebugInfo(emptyList(), emptyList()),
            Match(TestDefinitions.duel(), seed = 1, debug = true).step().debug,
        )
    }

    @Test
    fun `the constructor validates the definition`() {
        val withGhost = TestDefinitions.definition(
            "ghost",
            100,
            red = listOf(ArmyEntry("ghost", atX = 10.5, atZ = 20.5, count = 1, rows = 1, spacing = 1.0)),
            blue = emptyList(),
        )

        val error = assertFailsWith<InvalidMatchDefinition> { Match(withGhost, seed = 1) }
        assertEquals("ScenarioUnitsExistRule", error.rule)
    }
}
