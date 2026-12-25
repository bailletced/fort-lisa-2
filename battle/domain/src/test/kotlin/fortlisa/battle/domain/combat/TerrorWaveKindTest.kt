package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.kinds.TerrorWaveKind
import fortlisa.battle.domain.core.ChargeMotion
import fortlisa.battle.domain.core.Fear
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.movement.MovementSystem
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** engine.md §6.5. The rider: radius 1, terror (ability 2) up to 10 blocks from its edge, for 60 ticks. */
class TerrorWaveKindTest {
    private val decisions = DecisionSystem()

    private fun world(vararg placements: Placement): World =
        CombatWorlds.world(*placements, unitTypes = TestDefinitions.allUnits + TestDefinitions.rider)

    private fun wave(world: World) = TerrorWaveKind().impact(world, world.units[0], abilityIndex = 2)

    private fun frightened(unit: UnitState, ticksRemaining: Int, sourceId: Int = 1) = unit.apply {
        state = UnitStateKind.MOVING
        behavior = BehaviorKind.FLEE
        fear = Fear(sourceId, x = 10.0, z = 10.0, ticksRemaining = ticksRemaining)
    }

    @Test
    fun `the wave frightens every living enemy within range, and only them`() {
        val world = world(
            red("rider", 10.0, 10.0),
            red("footman", 12.0, 10.0), // ally
            blue("footman", 21.4, 10.0), // edge 10.0: exactly at range
            blue("footman", 21.41, 10.0), // just beyond
            blue("footman", 12.0, 12.0), // dead
            blue("footman", 5.0, 10.0), // behind: the wave goes all around
        )
        world.units[4].hp = 0.0

        wave(world)

        assertEquals<List<BattleEvent>>(
            listOf(
                Frightened(3, 1, 60),
                StateChanged(3, UnitStateKind.IDLE, UnitStateKind.MOVING),
                Frightened(6, 1, 60),
                StateChanged(6, UnitStateKind.IDLE, UnitStateKind.MOVING),
            ),
            world.events,
        )
        assertEquals("flee", world.units[2].animation)
        assertEquals(120.0, world.units[2].hp)
    }

    @Test
    fun `an enemy as large as units get is frightened exactly at range`() {
        // No type is larger than the rider: SpatialQuery, which excludes its bound, is asked for just this distance.
        val world = CombatWorlds.world(
            red("rider", 10.0, 10.0),
            blue("rider", 22.0, 10.0), // edge 10.0
            unitTypes = listOf(TestDefinitions.rider),
        )

        wave(world)

        assertEquals(BehaviorKind.FLEE, world.units[1].behavior)
    }

    @Test
    fun `a wave frightens an enemy on a wall`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        world.units[1].elevation = 4.0

        wave(world)

        assertEquals(BehaviorKind.FLEE, world.units[1].behavior)
    }

    @Test
    fun `a wave does not reach a flying enemy`() {
        val flyer = TestDefinitions.footman.copy(id = "flyer", altitude = 4.0)
        val world = CombatWorlds.world(
            red("rider", 10.0, 10.0),
            blue("flyer", 15.0, 10.0),
            unitTypes = listOf(TestDefinitions.rider, flyer),
        )

        wave(world)

        assertEquals(BehaviorKind.HOLD, world.units[1].behavior)
    }

    @Test
    fun `a frightened unit runs away at full speed, looking where it runs`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        wave(world)
        world.nextTick()

        decisions.run(world)
        MovementSystem().run(world)

        val fleeing = world.units[1]
        assertEquals(MovementIntent.Mode.FLEE, fleeing.intent.mode)
        assertEquals(15.2, fleeing.x, 1e-12) // 4 blocks/s
        assertEquals(0.0, fleeing.yaw)
    }

    @Test
    fun `fear follows its source while it lives, then stays where it died`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val fleeing = frightened(world.units[1], ticksRemaining = 50)
        world.units[0].x = 20.0
        world.units[0].z = 12.0

        decisions.run(world)
        assertEquals(20.0 to 12.0, fleeing.intent.targetX to fleeing.intent.targetZ)

        world.units[0].apply {
            hp = 0.0
            x = 0.0
        }
        decisions.run(world)
        assertEquals(20.0 to 12.0, fleeing.intent.targetX to fleeing.intent.targetZ)
    }

    @Test
    fun `a fear of 60 ticks ends 60 ticks later, and the unit fights again`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        world.units[1].fights(targetId = 1)
        wave(world)

        repeat(59) {
            world.nextTick()
            decisions.run(world)
        }
        assertEquals(BehaviorKind.FLEE, world.units[1].behavior)

        world.nextTick()
        decisions.run(world)
        val calm = world.units[1]
        assertEquals(UnitStateKind.MOVING to BehaviorKind.ENGAGE, calm.state to calm.behavior)
        assertNull(calm.fear)
        assertEquals("walk" to 60, calm.animation to calm.animationStartTick)
        assertEquals(MovementIntent.Mode.APPROACH, calm.intent.mode)
        // Only what it wants has changed: it never stopped moving.
        assertEquals(emptyList(), world.events.filter { it is StateChanged && it.unitId == 2 })
    }

    @Test
    fun `a unit that was moving flees without changing state`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val victim = world.units[1].apply {
            state = UnitStateKind.MOVING
            fights(targetId = 1)
        }
        world.tick = 7

        wave(world)

        assertEquals(BehaviorKind.FLEE, victim.behavior)
        assertEquals("flee" to 7, victim.animation to victim.animationStartTick)
        assertEquals<List<BattleEvent>>(listOf(Frightened(2, 1, 60)), world.events)
    }

    @Test
    fun `a fleeing unit does not attack an enemy within reach`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 11.5, 10.0)) // edge 0.1, sword range 0.6
        val fleeing = frightened(world.units[1], ticksRemaining = 50)
        fleeing.fights(targetId = 1)

        decisions.run(world)

        assertEquals(UnitStateKind.MOVING to BehaviorKind.FLEE, fleeing.state to fleeing.behavior)
        assertEquals(0, fleeing.cooldowns[0])
    }

    @Test
    fun `a fleeing unit does not choose another target`() {
        val world = world(red("rider", 30.0, 10.0), red("rider", 12.0, 10.0), blue("footman", 10.0, 10.0))
        val fleeing = frightened(world.units[2], ticksRemaining = 50).apply {
            fights(targetId = 1) // the furthest
        }
        world.tick = 2 // (2 + 3) % 5 = 0: a decision tick

        decisions.run(world)

        assertEquals(1, fleeing.targetId)
    }

    @Test
    fun `a unit that calms down without a living target stands down`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val fleeing = frightened(world.units[1], ticksRemaining = 1)

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE to BehaviorKind.HOLD, fleeing.state to fleeing.behavior)
        assertEquals(MovementIntent.Mode.SEPARATE_ONLY, fleeing.intent.mode)
    }

    @Test
    fun `fear cancels an attack without refund`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 11.5, 10.0))
        val victim = world.units[1].apply {
            state = UnitStateKind.WINDUP
            stateTicks = 7
            fights(targetId = 1)
            cooldowns[0] = 13
        }

        wave(world)
        world.nextTick()
        AbilitySystem().run(world)

        assertEquals(UnitStateKind.MOVING to BehaviorKind.FLEE, victim.state to victim.behavior)
        assertEquals(900.0, world.units[0].hp)
        assertEquals(12, victim.cooldowns[0])
    }

    @Test
    fun `fear breaks a charge`() {
        val world = world(red("rider", 10.0, 10.0), blue("rider", 18.0, 10.0))
        val victim = world.units[1].apply {
            state = UnitStateKind.CHARGING
            pendingAbility = 1
            charge = ChargeMotion(dirX = -1.0, dirZ = 0.0, perTick = 0.5, totalTicks = 20)
        }

        wave(world)

        assertEquals(UnitStateKind.MOVING to BehaviorKind.FLEE, victim.state to victim.behavior)
        assertNull(victim.charge)
    }

    @Test
    fun `a frightened unit starts to run in the very tick of the wave`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))

        wave(world)
        MovementSystem().run(world)

        assertEquals(15.2, world.units[1].x, 1e-12)
    }

    @Test
    fun `a unit slain while it flees is afraid no more`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val victim = frightened(world.units[1], ticksRemaining = 50)
        victim.hp = 0.0

        DeathSystem().run(world)

        assertEquals(UnitStateKind.DEAD, victim.state)
        assertNull(victim.fear)
    }

    @Test
    fun `a unit in the air lands before it flees`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val flying = world.units[1].apply {
            state = UnitStateKind.KNOCKED_BACK
            knockback = KnockbackMotion(1.0, 0.0, 0.25, 1.0, totalTicks = 8, elapsed = 7)
        }

        wave(world)
        assertEquals<List<BattleEvent>>(listOf(Frightened(2, 1, 60)), world.events)

        flying.knockback?.elapsed = 8
        world.nextTick()
        decisions.run(world)
        assertEquals(UnitStateKind.MOVING to BehaviorKind.FLEE, flying.state to flying.behavior)
        assertEquals("flee", flying.animation)
    }

    @Test
    fun `a fear that ends in the air is over at the landing`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val flying = frightened(world.units[1], ticksRemaining = 1).apply {
            state = UnitStateKind.KNOCKED_BACK
            knockback = KnockbackMotion(1.0, 0.0, 0.25, 1.0, totalTicks = 8, elapsed = 8)
            fights(targetId = 1)
        }

        decisions.run(world)

        assertNull(flying.fear)
        assertEquals(UnitStateKind.MOVING to BehaviorKind.ENGAGE, flying.state to flying.behavior)
    }

    @Test
    fun `a new wave renews the fear without a new transition`() {
        val world = world(red("rider", 10.0, 10.0), blue("footman", 15.0, 10.0))
        val fleeing = frightened(world.units[1], ticksRemaining = 3)

        wave(world)

        assertEquals(60, assertNotNull(fleeing.fear).ticksRemaining)
        assertEquals<List<BattleEvent>>(listOf(Frightened(2, 1, 60)), world.events)
    }

    @Test
    fun `the more enemies within range, the more useful the wave`() {
        val world = world(
            red("rider", 10.0, 10.0),
            blue("footman", 15.0, 10.0),
            blue("footman", 15.0, 11.0),
            blue("footman", 15.0, 12.0),
            blue("footman", 40.0, 12.0), // out of range
        )
        val (rider, target) = world.units
        val terror = rider.def.abilities[2]

        assertEquals(2, TerrorWaveKind().extraTargets(world, rider, target, terror))
    }
}
