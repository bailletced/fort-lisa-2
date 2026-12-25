package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.fixtures.AsciiArena
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeathSystemTest {
    private val deaths = DeathSystem()

    @Test
    fun `a unit at zero hp becomes dead, lands and names its killer`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.tick = 12
        val unit = world.units[1].apply {
            hp = 0.0
            killerId = 1
            state = UnitStateKind.KNOCKED_BACK
            knockback = KnockbackMotion(1.0, 0.0, 0.375, 1.5, 8, elapsed = 3)
            y = 66.4
            intent.approach(10.0, 10.0, 0.4, 0.5)
        }

        deaths.run(world)

        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(2, UnitStateKind.KNOCKED_BACK, UnitStateKind.DEAD), Died(2, 1)),
            world.events,
        )
        assertEquals(UnitStateKind.DEAD, unit.state)
        assertNull(unit.knockback)
        assertEquals(65.0, unit.y) // floorY + 1
        assertEquals("death" to 12, unit.animation to unit.animationStartTick)
        assertEquals(MovementIntent.Mode.HOLD, unit.intent.mode)
    }

    @Test
    fun `a death without a known killer reports none`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.units[0].hp = -1.0

        deaths.run(world)

        assertEquals(Died(1, null), world.events.last())
    }

    @Test
    fun `a dead unit is removed once it has been dead for deathTicks`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("troll", 30.0, 10.0))
        world.units[1].apply {
            hp = -5.0
            state = UnitStateKind.DEAD
            stateTicks = 39 // troll deathTicks = 40
        }

        deaths.run(world)
        assertEquals(2, world.units.size)
        assertTrue(world.events.isEmpty())

        world.nextTick()
        deaths.run(world)

        assertEquals(listOf(1), world.units.map { it.id })
        assertEquals<List<BattleEvent>>(listOf(Removed(2)), world.events)
    }

    @Test
    fun `one pass by id kills and removes, keeping the survivors sorted`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            red("footman", 10.0, 12.0),
            red("footman", 10.0, 14.0),
            blue("footman", 30.0, 10.0),
        )
        world.units[0].apply {
            hp = 0.0
            state = UnitStateKind.DEAD
            stateTicks = 30
        }
        world.units[1].hp = 0.0
        world.units[2].apply {
            hp = 0.0
            state = UnitStateKind.DEAD
            stateTicks = 30
        }

        deaths.run(world)

        assertEquals(listOf(2, 4), world.units.map { it.id })
        assertEquals<List<BattleEvent>>(
            listOf(Removed(1), StateChanged(2, UnitStateKind.IDLE, UnitStateKind.DEAD), Died(2, null), Removed(3)),
            world.events,
        )
    }

    @Test
    fun `living units are left alone`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.units[0].hp = 0.001

        deaths.run(world)

        assertTrue(world.events.isEmpty())
        assertEquals(2, world.units.size)
    }

    @Test
    fun `a body lies on what was under the unit, wherever its height`() {
        val arena = asciiArena("H # ~ .").arena.copy(borderHeight = 4)
        val climber = TestDefinitions.footman.copy(id = "climber", traversal = mapOf(Terrain.LADDER to 1.0))
        val swimmer = TestDefinitions.footman.copy(id = "swimmer", traversal = mapOf(Terrain.WATER to 1.0))
        val flyer = TestDefinitions.footman.copy(id = "flyer", altitude = 6.0)
        // The foot of the ladder, the top of the wall, SWIM_DEPTH below the ground, the ground.
        val lying = listOf(climber to 65.0, climber to 69.0, swimmer to 63.8, flyer to 65.0)
        val units = lying.mapIndexed { index, (def, _) ->
            UnitState(index + 1, Team.RED, def).apply {
                x = index + 0.5
                z = 0.5
                y = 67.0
                elevation = 2.0
                hp = 0.0
            }
        }

        deaths.run(AsciiArena(arena).world(units))

        assertEquals(lying.map { it.second }, units.map { it.y })
    }
}
