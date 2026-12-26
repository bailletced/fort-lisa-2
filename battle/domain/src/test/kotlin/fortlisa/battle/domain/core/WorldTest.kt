package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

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
    fun `a trigger enters its state, resets its ticks, sets the clip of engine md 5_6 and emits StateChanged`() {
        val u = world.units[0].apply { stateTicks = 9 }

        world.fire(u, UnitTrigger.MOVE)

        assertEquals(UnitStateKind.MOVING, u.state)
        assertEquals(0, u.stateTicks)
        assertEquals("walk" to 12, u.animation to u.animationStartTick)
        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(1, UnitStateKind.IDLE, UnitStateKind.MOVING)),
            world.events,
        )
    }

    @Test
    fun `each state plays its clip, and RECOVER keeps the attack clip`() {
        val u = world.units[0]
        u.pendingAbility = 0
        val clips = listOf(
            UnitTrigger.MOVE to "walk",
            UnitTrigger.START_ATTACK to "slash",
            UnitTrigger.KNOCK_BACK to "idle",
            UnitTrigger.MOVE to "walk",
            UnitTrigger.STAND_DOWN to "idle",
            UnitTrigger.MOVE to "walk",
            UnitTrigger.START_ATTACK to "slash",
        )
        for ((trigger, clip) in clips) {
            world.fire(u, trigger)
            assertEquals(clip, u.animation, "clip after $trigger")
        }

        world.tick = 20
        world.fire(u, UnitTrigger.STRIKE)
        assertEquals("slash" to 12, u.animation to u.animationStartTick)
        world.fire(u, UnitTrigger.DIE)
        assertEquals("death" to 20, u.animation to u.animationStartTick)
    }

    @Test
    fun `an illegal trigger fails, names the unit and changes nothing`() {
        val u = world.units[0].apply { stateTicks = 9 }

        val failure = assertFailsWith<IllegalStateException> { world.fire(u, UnitTrigger.STRIKE) }

        assertEquals("unit 1: STRIKE is illegal in IDLE", failure.message)
        assertEquals(UnitStateKind.IDLE to 9, u.state to u.stateTicks)
        assertEquals(emptyList(), world.events)
    }

    @Test
    fun `WINDUP needs a pending ability`() {
        val u = world.units[0].apply { state = UnitStateKind.MOVING }

        val failure = assertFailsWith<IllegalStateException> { world.fire(u, UnitTrigger.START_ATTACK) }

        assertEquals("WINDUP without pendingAbility", failure.message)
    }

    @Test
    fun `the behavior of a unit that is not moving sets its clip when it moves`() {
        val u = world.units[0]

        world.adopt(u, BehaviorKind.FLEE)
        assertEquals("idle" to 0, u.animation to u.animationStartTick)

        world.fire(u, UnitTrigger.MOVE)
        assertEquals("flee" to 12, u.animation to u.animationStartTick)
    }

    @Test
    fun `adopting the same behavior twice does not restart the clip`() {
        val u = world.units[0].apply { state = UnitStateKind.MOVING }
        world.adopt(u, BehaviorKind.FLEE)
        world.tick = 20

        world.adopt(u, BehaviorKind.FLEE)

        assertEquals("flee" to 12, u.animation to u.animationStartTick)
    }

    @Test
    fun `a new behavior with the same clip does not restart it`() {
        val u = world.units[0].apply { state = UnitStateKind.MOVING }
        world.adopt(u, BehaviorKind.FLEE)
        world.tick = 20

        world.adopt(u, BehaviorKind.AVOID)

        assertEquals("flee" to 12, u.animation to u.animationStartTick)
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

    @Test
    fun `once the arena changes, every unit forgets its way`() {
        val world = WorldFactory.create(TestDefinitions.mixed(), seed = 1, debug = false)
        for (unit in world.units) unit.route.add(cell = 5)

        world.reshape(listOf(TerrainZone(Terrain.WALL, CellRect(30, 30, 5, 10), height = 3)))

        assertEquals(Terrain.WALL, world.arena.terrainAt(30, 7))
        assertTrue(world.units.none { it.route.isActive })
    }
}
