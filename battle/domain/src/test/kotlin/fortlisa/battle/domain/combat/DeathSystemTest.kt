package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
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
}
