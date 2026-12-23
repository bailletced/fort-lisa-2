package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame

class WorldTest {
    // A fresh world per test (JUnit): unit 1 is a red footman (ability clip "slash"), the clock reads tick 12.
    private val world = WorldFactory.create(TestDefinitions.mixed(), seed = 1, debug = false).apply { tick = 12 }

    @Test
    fun `unit finds every unit by id and nothing else`() {
        for (u in world.units) assertSame(u, world.unit(u.id))
        assertNull(world.unit(0))
        assertNull(world.unit(21))
        world.units.removeAt(4)
        assertNull(world.unit(5))
        assertEquals(6, world.unit(6)?.id)
    }

    @Test
    fun `projectile ids form their own sequence from 1`() {
        assertEquals(listOf(1, 2, 3), List(3) { world.nextProjectileId() })
    }

    @Test
    fun `entering a state resets its ticks, sets the clip of engine md 5_6 and emits StateChanged`() {
        val u = world.units[0].apply { stateTicks = 9 }

        world.enterState(u, UnitStateKind.APPROACH)

        assertEquals(UnitStateKind.APPROACH, u.state)
        assertEquals(0, u.stateTicks)
        assertEquals("walk" to 12, u.animation to u.animationStartTick)
        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(1, UnitStateKind.IDLE, UnitStateKind.APPROACH)),
            world.events,
        )
    }

    @Test
    fun `each state plays its clip, and RECOVER keeps the attack clip`() {
        val u = world.units[0]
        u.pendingAbility = 0
        val clips = listOf(
            UnitStateKind.WINDUP to "slash",
            UnitStateKind.KNOCKED_BACK to "idle",
            UnitStateKind.WINDUP to "slash",
            UnitStateKind.IDLE to "idle",
            UnitStateKind.DEAD to "death",
        )
        for ((state, clip) in clips) {
            world.enterState(u, state)
            assertEquals(clip, u.animation, "clip of $state")
        }

        world.enterState(u, UnitStateKind.WINDUP)
        world.tick = 20
        world.enterState(u, UnitStateKind.RECOVER)
        assertEquals("slash" to 12, u.animation to u.animationStartTick)
    }

    @Test
    fun `entering the current state is allowed and still emits`() {
        val u = world.units[0]

        world.enterState(u, UnitStateKind.IDLE)

        assertEquals<List<BattleEvent>>(listOf(StateChanged(1, UnitStateKind.IDLE, UnitStateKind.IDLE)), world.events)
    }

    @Test
    fun `WINDUP needs a pending ability`() {
        assertFailsWith<IllegalStateException> { world.enterState(world.units[0], UnitStateKind.WINDUP) }
    }

    @Test
    fun `a unit is alive while its hp is above zero`() {
        val u = world.units[0]
        u.hp = 0.001
        assertEquals(true, u.alive)
        u.hp = 0.0
        assertEquals(false, u.alive)
    }

    @Test
    fun `movement intents are rewritten in place`() {
        val intent = MovementIntent()

        intent.approach(3.0, 4.0, radius = 0.4, stop = 0.54)
        assertEquals(
            listOf(3.0, 4.0, 0.4, 0.54),
            listOf(intent.targetX, intent.targetZ, intent.targetRadius, intent.stopDistance),
        )
        assertEquals(MovementIntent.Mode.APPROACH, intent.mode)
        intent.separateOnly()
        assertEquals(MovementIntent.Mode.SEPARATE_ONLY, intent.mode)
        intent.hold()
        assertEquals(MovementIntent.Mode.HOLD, intent.mode)
    }
}
