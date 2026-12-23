package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AbilitySystemTest {
    private val abilities = AbilitySystem()

    /** Two abilities that differ in range, windup and cooldown: a short jab, then a long lunge. */
    private val lancer = TestDefinitions.footman.copy(
        id = "lancer",
        radius = 0.5,
        abilities = listOf(
            TestDefinitions.footman.abilities[0].copy(id = "jab", range = 0.5),
            TestDefinitions.pikeman.abilities[0].copy(id = "lunge", range = 1.5, windupTicks = 12, cooldownTicks = 40),
        ),
    )

    @Test
    fun `cooldowns of living units go down by one and stop at zero`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            red("footman", 10.0, 12.0),
            blue("footman", 30.0, 10.0),
        )
        world.units[0].cooldowns[0] = 3
        world.units[2].apply {
            cooldowns[0] = 5
            hp = 0.0
        }

        abilities.run(world)

        assertEquals(listOf(2, 0, 5), world.units.map { it.cooldowns[0] }) // the dead unit's cooldown is frozen
    }

    @Test
    fun `a windup impacts when stateTicks reaches windupTicks, then recovers with the attack clip still playing`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 11.25, 10.0))
        val attacker = windingUp(world.units[0], targetId = 2, stateTicks = 7).apply {
            animation = "slash"
            animationStartTick = 0
        }

        abilities.run(world)
        assertTrue(world.events.isEmpty()) // windupTicks = 8

        world.nextTick()
        abilities.run(world)

        // 16 × (1 − 0.2) = 12.8
        assertEquals<List<BattleEvent>>(
            listOf(
                Damaged(1, 2, 12.8, DamageType.HACK, 120.0 - 12.8),
                StateChanged(1, UnitStateKind.WINDUP, UnitStateKind.RECOVER),
            ),
            world.events,
        )
        assertEquals("slash" to 0, attacker.animation to attacker.animationStartTick)
    }

    @Test
    fun `the impact waits for the windupTicks of the pending ability`() {
        val world = CombatWorlds.world(
            red("lancer", 10.0, 10.0),
            blue("footman", 12.4, 10.0),
            unitTypes = TestDefinitions.allUnits + lancer,
        )
        windingUp(world.units[0], targetId = 2, stateTicks = 8).pendingAbility = 1

        abilities.run(world)
        assertTrue(world.events.isEmpty()) // 8 is the jab's windup, not the lunge's

        world.units[0].stateTicks = 12
        abilities.run(world)

        // lunge (pike thrust) against footman armor: 14 × (1 − 0.2)
        assertEquals(Damaged(1, 2, 14.0 * (1 - 0.2), DamageType.PIERCE, 120.0 - 14.0 * (1 - 0.2)), world.events.first())
    }

    @Test
    fun `an attacker dead before its impact deals nothing but still enters RECOVER`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 11.25, 10.0))
        windingUp(world.units[0], targetId = 2, stateTicks = 8).hp = -2.0

        abilities.run(world)

        assertEquals(120.0, world.units[1].hp)
        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(1, UnitStateKind.WINDUP, UnitStateKind.RECOVER)),
            world.events,
        )
    }

    @Test
    fun `impacts go by id, so a lower id can kill its attacker before the blow lands`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 11.25, 10.0))
        windingUp(world.units[0], targetId = 2, stateTicks = 8)
        windingUp(world.units[1], targetId = 1, stateTicks = 8).apply {
            hp = 10.0
            cooldowns[0] = 5
        }

        abilities.run(world)

        assertEquals(120.0, world.units[0].hp)
        assertEquals<List<BattleEvent>>(
            listOf(
                Damaged(1, 2, 12.8, DamageType.HACK, 10.0 - 12.8),
                StateChanged(1, UnitStateKind.WINDUP, UnitStateKind.RECOVER),
                StateChanged(2, UnitStateKind.WINDUP, UnitStateKind.RECOVER),
            ),
            world.events,
        )
        assertEquals(4, world.units[1].cooldowns[0]) // every cooldown went down before the first impact
    }

    @Test
    fun `a unit knocked back earlier in the tick loses its windup without refund`() {
        // troll (id 1) and footman (id 2) impact on the same tick; the troll comes first
        val world = CombatWorlds.world(red("troll", 10.0, 10.0), blue("footman", 12.0, 10.0))
        windingUp(world.units[0], targetId = 2, stateTicks = 14)
        val footman = windingUp(world.units[1], targetId = 1, stateTicks = 8).apply { cooldowns[0] = 13 }

        abilities.run(world)

        assertEquals(600.0, world.units[0].hp)
        assertEquals(UnitStateKind.KNOCKED_BACK, footman.state)
        assertEquals(12, footman.cooldowns[0])
        assertEquals(0, footman.pendingAbility)
        assertTrue(world.events.none { it is Damaged && it.sourceId == 2 })
    }

    @Test
    fun `a unit that is not winding up has no impact`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 11.25, 10.0))
        windingUp(world.units[0], targetId = 2, stateTicks = 8).state = UnitStateKind.RECOVER

        abilities.run(world)

        assertTrue(world.events.isEmpty())
        assertEquals(TestDefinitions.footman.hp, world.units[1].hp)
    }

    private fun windingUp(unit: UnitState, targetId: Int, stateTicks: Int): UnitState = unit.apply {
        state = UnitStateKind.WINDUP
        this.targetId = targetId
        pendingAbility = 0
        this.stateTicks = stateTicks
    }
}
