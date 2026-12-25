package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.ScoredAbility
import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.CleaveParams
import fortlisa.battle.domain.def.KnockbackDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.def.UtilityDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Choice of the ability after the target (engine.md §5.3), and the DecisionTrace that records both. */
class AbilityChoiceTest {
    private val jab = TestDefinitions.footman.abilities[0].copy(id = "jab", range = 1.0)
    private val sweep = TestDefinitions.troll.abilities[0].copy(
        id = "sweep",
        range = 1.0,
        utility = UtilityDef(base = 0.5, perExtraTarget = 0.4),
        params = CleaveParams(arcDegrees = 360.0, maxTargets = 3, knockback = KnockbackDef(1.0, 0.0, 4)),
    )

    /** Radius 0.5: footmen (radius 0.4) within 1.9 of its centre are in reach of both abilities. */
    private val brute = TestDefinitions.footman.copy(id = "brute", radius = 0.5, abilities = listOf(jab, sweep))

    @Test
    fun `the ready ability of highest utility wins`() {
        // target 2; one extra enemy in reach: sweep 0.5 + 0.4 × 1 = 0.9 < jab 1.0
        val one = bruteAmong(blue("footman", 11.25, 10.0), blue("footman", 10.0, 11.5))
        DecisionSystem().run(one)
        assertEquals(0, one.units[0].pendingAbility)

        // two extra enemies: sweep 0.5 + 0.4 × 2 = 1.3 > 1.0
        val two = bruteAmong(blue("footman", 11.25, 10.0), blue("footman", 10.0, 11.5), blue("footman", 10.0, 8.5))
        DecisionSystem().run(two)
        assertEquals(1, two.units[0].pendingAbility)
    }

    @Test
    fun `a decision on cadence switches to an ability that became better`() {
        val world = bruteAmong(blue("footman", 11.25, 10.0), blue("footman", 10.0, 11.5), blue("footman", 10.0, 8.5))
        world.units[0].apply {
            state = UnitStateKind.MOVING
            fights(targetId = 2)
        }
        world.tick = 4 // (4 + 1) % 5 == 0

        DecisionSystem().run(world)

        // both ready: sweep 0.5 + 0.4 × 2 = 1.3 beats jab 1.0, and is engaged at once
        assertEquals(1, world.units[0].pendingAbility)
        assertEquals(AttackStarted(1, 2, "sweep"), world.events[1])
    }

    @Test
    fun `on equal utilities the first ability wins`() {
        val even = sweep.copy(utility = UtilityDef(base = 1.0, perExtraTarget = 0.0))
        val jabFirst = bruteAmong(blue("footman", 11.25, 10.0), abilities = listOf(jab, even))
        val sweepFirst = bruteAmong(blue("footman", 11.25, 10.0), abilities = listOf(even, jab))

        DecisionSystem().run(jabFirst)
        DecisionSystem().run(sweepFirst)

        assertEquals(0, jabFirst.units[0].pendingAbility)
        assertEquals(0, sweepFirst.units[0].pendingAbility)
    }

    @Test
    fun `only ready abilities compete, whatever their utility`() {
        val world = bruteAmong(blue("footman", 11.25, 10.0), debug = true)
        world.units[0].cooldowns[0] = 2

        DecisionSystem().run(world)

        assertEquals(1, world.units[0].pendingAbility)
        assertEquals(listOf(ScoredAbility("sweep", 0.5)), decisionOf(world, unitId = 1).abilityUtilities)
    }

    @Test
    fun `an ability that does not reach the target in height is left out, whatever its utility`() {
        val shot = TestDefinitions.archer.abilities[0].copy(utility = UtilityDef(0.5, 0.0))
        val crow = TestDefinitions.footman.copy(id = "crow", altitude = 6.0)
        for ((enemy, chosen) in listOf("footman" to 0, "crow" to 1)) {
            val world = CombatWorlds.world(
                red("brute", 10.0, 10.0),
                blue(enemy, 11.25, 10.0),
                unitTypes = TestDefinitions.allUnits + brute.copy(abilities = listOf(jab, shot)) + crow,
            )

            DecisionSystem().run(world)

            assertEquals(chosen, world.units[0].pendingAbility, enemy)
        }
    }

    @Test
    fun `when every ability recharges, the one ready first is chosen, the first on a tie`() {
        val world = bruteAmong(blue("footman", 11.25, 10.0))
        world.units[0].cooldowns.apply {
            this[0] = 5
            this[1] = 3
        }
        DecisionSystem().run(world)
        assertEquals(1, world.units[0].pendingAbility)

        val tie = bruteAmong(blue("footman", 11.25, 10.0))
        tie.units[0].cooldowns.apply {
            this[0] = 4
            this[1] = 4
        }
        DecisionSystem().run(tie)
        assertEquals(0, tie.units[0].pendingAbility)
    }

    @Test
    fun `a charge is chosen only with room for a run-up, even when nothing else is ready`() {
        // The rider's charge needs an edge of 5: 1 + 0.4 + 5 = 6.4 between centres.
        val far = riderAgainst(footmanX = 16.5)
        val near = riderAgainst(footmanX = 16.3)
        val nearAndRecharging = riderAgainst(footmanX = 16.3).apply {
            // sword, charge, terror: the charge would be ready first
            intArrayOf(9, 3, 12).copyInto(units[0].cooldowns)
        }

        for (world in listOf(far, near, nearAndRecharging)) DecisionSystem().run(world)

        assertEquals(1, far.units[0].pendingAbility)
        assertEquals(0, near.units[0].pendingAbility)
        assertEquals(0, nearAndRecharging.units[0].pendingAbility)
    }

    @Test
    fun `a pending charge is not started on a target that came too close`() {
        val world = riderAgainst(footmanX = 16.3)
        world.units[0].apply {
            state = UnitStateKind.MOVING
            fights(targetId = 2, ability = 1)
        }

        DecisionSystem().run(world)

        assertEquals(UnitStateKind.MOVING, world.units[0].state)
    }

    @Test
    fun `when no ability is usable, the first is pending and never starts`() {
        val rider = TestDefinitions.rider
        val chargeOnly = rider.copy(abilities = rider.abilities.filter { it.kind == "charge" })
        val world = riderAgainst(footmanX = 12.0, rider = chargeOnly)

        DecisionSystem().run(world)
        world.nextTick()
        DecisionSystem().run(world)

        assertEquals(0, world.units[0].pendingAbility)
        assertEquals(UnitStateKind.MOVING, world.units[0].state)
    }

    /** At tick 0 unit 1 only decides for want of a target. */
    private fun riderAgainst(footmanX: Double, rider: UnitDef = TestDefinitions.rider): World = CombatWorlds.world(
        red("rider", 10.0, 10.0),
        blue("footman", footmanX, 10.0),
        unitTypes = TestDefinitions.allUnits + rider,
    )

    @Test
    fun `a decision records its three best candidates by score then id, and the chosen ability`() {
        // edges by id: 2 → 3.2, 3 → 2.2, 4 → 1.2, 5 → 1.2, 6 → 4.2; each better one arrives later, and 4 and 5
        // tie: the lower id comes first
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 14.0, 10.0),
            blue("footman", 13.0, 10.0),
            blue("footman", 12.0, 10.0),
            blue("footman", 10.0, 12.0),
            blue("footman", 15.0, 10.0), // comes last and worst: left out
            debug = true,
        )

        DecisionSystem().run(world)

        assertEquals(
            DecisionTrace(
                unitId = 1,
                chosenTargetId = 4,
                topCandidates = listOf(
                    ScoredId(4, 2.0 - 0.4 - 0.4),
                    ScoredId(5, 2.0 - 0.4 - 0.4),
                    ScoredId(3, 3.0 - 0.4 - 0.4),
                ),
                chosenAbilityId = "sword_slash",
                abilityUtilities = listOf(ScoredAbility("sword_slash", 1.0)),
            ),
            decisionOf(world, unitId = 1),
        )
    }

    @Test
    fun `a unit close to its target still records the enemies too far to replace it`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 12.0, 10.0),
            blue("footman", 40.0, 10.0),
            debug = true,
        )
        world.units[0].apply {
            state = UnitStateKind.MOVING
            fights(targetId = 2)
        }
        world.tick = 4 // (4 + 1) % 5 == 0: unit 1 decides

        DecisionSystem().run(world)

        assertEquals(listOf(2, 3), decisionOf(world, unitId = 1).topCandidates.map { it.id })
    }

    @Test
    fun `a decision without any enemy records an empty trace`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0), debug = true)
        world.units[1].hp = 0.0

        DecisionSystem().run(world)

        assertEquals(DecisionTrace(1, null, emptyList(), null, emptyList()), decisionOf(world, unitId = 1))
    }

    @Test
    fun `fewer than three candidates are all recorded, afresh for each decision`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 13.0, 10.0), debug = true)

        DecisionSystem().run(world)

        val traces = drain(world)
        assertEquals(listOf(ScoredId(2, 3.0 - 0.4 - 0.4)), traces.single { it.unitId == 1 }.topCandidates)
        assertEquals(listOf(ScoredId(1, 3.0 - 0.4 - 0.4)), traces.single { it.unitId == 2 }.topCandidates)
        assertEquals(listOf(ScoredAbility("sword_slash", 1.0)), traces.single { it.unitId == 2 }.abilityUtilities)
    }

    @Test
    fun `a decision that finds no enemy records no utility left from an earlier one`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 13.0, 10.0), debug = true)
        val decisions = DecisionSystem()
        decisions.run(world)
        drain(world)
        world.units[1].hp = 0.0
        world.nextTick()

        decisions.run(world)

        assertEquals(DecisionTrace(1, null, emptyList(), null, emptyList()), decisionOf(world, unitId = 1))
    }

    @Test
    fun `a unit that does not decide records no trace`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0), debug = true)
        world.units[0].apply {
            state = UnitStateKind.MOVING
            fights(targetId = 2)
        }
        world.tick = 1 // (1 + 1) % 5 != 0 and the target lives

        DecisionSystem().run(world)

        assertTrue(drain(world).none { it.unitId == 1 })
    }

    private fun bruteAmong(
        vararg enemies: Placement,
        abilities: List<AbilityDef> = brute.abilities,
        debug: Boolean = false,
    ): World = CombatWorlds.world(
        red("brute", 10.0, 10.0),
        *enemies,
        unitTypes = TestDefinitions.allUnits + brute.copy(abilities = abilities),
        debug = debug,
    )

    private fun drain(world: World): List<DecisionTrace> = (world.debug as RecordingDebugCollector).drain().decisions

    private fun decisionOf(world: World, unitId: Int): DecisionTrace = drain(world).single { it.unitId == unitId }
}
