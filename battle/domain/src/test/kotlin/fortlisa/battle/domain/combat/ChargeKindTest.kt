package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.movement.MovementSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** engine.md §6.4. The rider: radius 1, charge at 10 blocks/s = 0.5 block/tick, 2 blocks beyond its target. */
class ChargeKindTest {
    private val abilities = AbilitySystem()

    // 40 crush against a footman's armor of 0.1
    private val trample = 40.0 * (1 - 0.1)

    private fun world(vararg placements: Placement): World =
        CombatWorlds.world(*placements, unitTypes = TestDefinitions.allUnits + TestDefinitions.rider)

    private fun charging(rider: UnitState, elapsed: Int = 1, dirX: Double = 1.0, dirZ: Double = 0.0): ChargeMotion {
        val motion = ChargeMotion(dirX, dirZ, perTick = 0.5, totalTicks = 20)
        motion.elapsed = elapsed
        rider.apply {
            state = UnitStateKind.CHARGING
            pendingAbility = 1
            targetId = 2
            charge = motion
        }
        return motion
    }

    @Test
    fun `the end of the windup launches the charge through the target, without damage yet`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 16.0, 18.0))
        val rider = world.units[0].apply {
            state = UnitStateKind.WINDUP
            stateTicks = 10
            pendingAbility = 1
            targetId = 2
        }

        abilities.run(world)

        val charge = assertNotNull(rider.charge)
        assertEquals(0.6, charge.dirX, 1e-12)
        assertEquals(0.8, charge.dirZ, 1e-12)
        assertEquals(24, charge.totalTicks) // (10 + 2) / 0.5
        assertEquals(EngineMath.atan2(8.0, 6.0), rider.yaw, 1e-12)
        assertEquals("gallop", rider.animation)
        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(1, UnitStateKind.WINDUP, UnitStateKind.CHARGING)),
            world.events,
        )
    }

    @Test
    fun `without a living target at the end of the windup, there is no charge`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 18.0, 10.0))
        val rider = world.units[0].apply {
            state = UnitStateKind.WINDUP
            stateTicks = 10
            pendingAbility = 1
            targetId = 2
        }
        world.units[1].hp = 0.0

        abilities.run(world)

        assertNull(rider.charge)
        assertEquals(UnitStateKind.RECOVER, rider.state)
        assertEquals("halt", rider.animation)
    }

    @Test
    fun `on the centre of its target, a unit has no heading to charge along`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 10.0, 10.0))
        val rider = world.units[0].apply {
            state = UnitStateKind.WINDUP
            stateTicks = 10
            pendingAbility = 1
            targetId = 2
        }

        abilities.run(world)

        assertNull(rider.charge)
        assertEquals(UnitStateKind.RECOVER, rider.state)
    }

    @Test
    fun `a charging unit strikes and knocks back each enemy it touches once, and nobody else`() {
        val world = world(
            red("rider", 10.0, 10.0),
            red("footman", 11.5, 10.0), // ally
            blue("footman", 11.7, 10.0), // edge 0.3: exactly at reach
            blue("footman", 11.71, 10.0), // just out of reach
            blue("footman", 9.0, 10.0), // touched, but behind
        )
        val rider = world.units[0]
        charging(rider)

        abilities.run(world)

        assertEquals<List<BattleEvent>>(
            listOf(
                Damaged(1, 3, trample, DamageType.CRUSH, 120.0 - trample),
                KnockedBack(3, 1, 1.0, 0.0, 2.0, 8),
                StateChanged(3, UnitStateKind.IDLE, UnitStateKind.KNOCKED_BACK),
            ),
            world.events,
        )
        world.nextTick()
        abilities.run(world)
        assertEquals(emptyList(), world.events)
        assertEquals(UnitStateKind.CHARGING, rider.state)
    }

    @Test
    fun `a charge passes under an enemy on a wall or in the air`() {
        val flyer = TestDefinitions.footman.copy(id = "flyer", altitude = 4.0)
        val world = CombatWorlds.world(
            red("rider", 10.0, 10.0),
            blue("footman", 11.7, 10.0),
            blue("flyer", 11.7, 10.0),
            unitTypes = listOf(TestDefinitions.rider, TestDefinitions.footman, flyer),
        )
        world.units[1].elevation = 4.0
        charging(world.units[0])

        abilities.run(world)

        assertEquals(emptyList(), world.events)
    }

    @Test
    fun `a slanting charge runs along its heading and strikes ahead of it only`() {
        val world = world(
            red("rider", 10.0, 10.0),
            blue("footman", 11.4, 9.5), // ahead: 0.6 * 1.4 - 0.8 * 0.5 > 0
            blue("footman", 11.0, 8.8), // behind: 0.6 * 1.0 - 0.8 * 1.2 < 0
            blue("footman", 9.4, 11.4), // ahead: -0.6 * 0.6 + 0.8 * 1.4 > 0
        )
        val rider = world.units[0]
        charging(rider, dirX = 0.6, dirZ = 0.8)

        abilities.run(world)
        assertEquals(listOf(2, 4), world.events.filterIsInstance<Damaged>().map { it.targetId })

        MovementSystem().run(world)
        assertEquals(0.3, rider.vx, 1e-12)
        assertEquals(0.4, rider.vz, 1e-12)
    }

    @Test
    fun `a slain enemy is not knocked back`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 11.5, 10.0))
        charging(world.units[0])
        world.units[1].hp = 5.0

        abilities.run(world)

        assertEquals<List<BattleEvent>>(
            listOf(Damaged(1, 2, trample, DamageType.CRUSH, 5.0 - trample)),
            world.events,
        )
        assertNull(world.units[1].knockback)
    }

    @Test
    fun `at the end of its run the unit strikes once more, then recovers with its halt clip`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 11.5, 10.0))
        val rider = world.units[0]
        charging(rider, elapsed = 20)

        abilities.run(world)

        assertNull(rider.charge)
        assertEquals<List<BattleEvent>>(
            listOf(
                Damaged(1, 2, trample, DamageType.CRUSH, 120.0 - trample),
                KnockedBack(2, 1, 1.0, 0.0, 2.0, 8),
                StateChanged(2, UnitStateKind.IDLE, UnitStateKind.KNOCKED_BACK),
                StateChanged(1, UnitStateKind.CHARGING, UnitStateKind.RECOVER),
            ),
            world.events,
        )
        assertEquals("halt", rider.animation)
    }

    @Test
    fun `an enemy on the very centre of a charging unit flies along the charge`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 10.0, 10.0))
        charging(world.units[0], dirX = 0.6, dirZ = 0.8)

        abilities.run(world)

        assertEquals(listOf(KnockedBack(2, 1, 0.6, 0.8, 2.0, 8)), world.events.filterIsInstance<KnockedBack>())
    }

    @Test
    fun `a dead unit charges no more`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 11.5, 10.0))
        charging(world.units[0])
        world.units[0].hp = 0.0

        abilities.run(world)

        assertEquals(emptyList(), world.events)
    }

    @Test
    fun `a charge runs straight on whatever the target does, then ends against the border`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 30.0, 30.0))
        val rider = world.units[0]
        val motion = charging(rider, elapsed = 0)
        val movement = MovementSystem()

        movement.run(world)

        assertEquals(10.5, rider.x)
        assertEquals(10.0, rider.z)
        assertEquals(0.5, rider.vx)
        assertEquals(1, motion.elapsed)

        rider.x = 61.8 // the border is at 63, the radius 1
        movement.run(world)

        assertEquals(61.8, rider.x)
        assertEquals(20, motion.elapsed)
    }

    @Test
    fun `a unit slain during its charge stops charging`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 30.0, 10.0))
        val rider = world.units[0]
        charging(rider)
        rider.hp = 0.0

        DeathSystem().run(world)

        assertEquals(UnitStateKind.DEAD, rider.state)
        assertNull(rider.charge)
    }

    @Test
    fun `a knockback ends the charge of its victim`() {
        val world = world(red("rider", 10.0, 10.0), blue("rider", 12.2, 10.0))
        charging(world.units[0])
        charging(world.units[1])

        abilities.run(world)

        assertNull(world.units[1].charge)
        assertEquals(UnitStateKind.KNOCKED_BACK, world.units[1].state)
    }
}
