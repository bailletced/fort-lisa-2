package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.EnemyCondition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.TestDefinitions.hermit
import fortlisa.battle.domain.fixtures.TestDefinitions.raider
import fortlisa.battle.domain.fixtures.TestDefinitions.villager
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * engine.md §5.1–5.2: hostile, peaceful and neutral units, which differ only by their data. They see 8 blocks and give
 * up beyond 12, edge to edge (0.8 less than between centres). Both bases are at the centre of the floor, (32, 20).
 */
class TemperamentTest {
    private val unitTypes = TestDefinitions.allUnits + listOf(raider, villager, hermit)

    private fun world(vararg placements: Placement, types: List<UnitDef> = unitTypes, debug: Boolean = false): World =
        CombatWorlds.world(*placements, unitTypes = types, debug = debug)

    private fun decide(world: World): UnitState {
        DecisionSystem().run(world)
        return world.units[0]
    }

    private fun match(vararg placements: Placement): Match = CombatWorlds.match(*placements, unitTypes = unitTypes)

    private fun Match.run(ticks: Int): List<TickOutput> = List(ticks) { step() }

    // Hostile

    @Test
    fun `a hostile unit attacks the enemy it sees`() {
        val unit = decide(world(red("raider", 10.0, 10.0), blue("footman", 18.8, 10.0))) // edge 8.0 = radius

        assertEquals(BehaviorKind.ENGAGE to 2, unit.behavior to unit.targetId)
        assertEquals(MovementIntent.Mode.APPROACH to 18.8, unit.intent.mode to unit.intent.targetX)
    }

    @Test
    fun `a hostile unit that sees no one marches on the enemy base`() {
        val unit = decide(world(red("raider", 10.0, 10.0), blue("footman", 18.9, 10.0))) // edge 8.1

        assertEquals(UnitStateKind.MOVING to BehaviorKind.ADVANCE, unit.state to unit.behavior)
        assertNull(unit.targetId)
        assertNull(unit.pendingAbility)
        assertEquals("walk", unit.animation)
        assertEquals(32.0 to 20.0, unit.intent.targetX to unit.intent.targetZ)
    }

    @Test
    fun `a target is given up beyond the leash, not before`() {
        // edge 12.0, then 12.1
        for ((enemyX, expected) in listOf(22.8 to BehaviorKind.ENGAGE, 22.9 to BehaviorKind.ADVANCE)) {
            val world = world(red("raider", 10.0, 10.0), blue("footman", enemyX, 10.0))
            world.units[0].apply {
                state = UnitStateKind.MOVING
                fights(targetId = 2)
            }
            world.tick = 4 // (4 + 1) % 5 = 0

            assertEquals(expected, decide(world).behavior, "enemy at $enemyX")
        }
    }

    @Test
    fun `an advancing unit looks around on its cadence only`() {
        val world = world(red("raider", 10.0, 10.0), blue("footman", 40.0, 10.0))
        val unit = decide(world)
        world.units[1].x = 15.0
        world.tick = 3

        assertEquals(BehaviorKind.ADVANCE, decide(world).behavior)

        world.tick = 4 // (4 + 1) % 5 = 0
        decide(world)
        assertEquals(BehaviorKind.ENGAGE, unit.behavior)
    }

    @Test
    fun `a unit that has arrived holds, and sets off again only once pushed away`() {
        val world = world(red("raider", 30.0, 20.0), blue("footman", 60.0, 5.0)) // 2.0 from its place: arrived
        val unit = world.units[0].apply { chosenBehavior = BehaviorKind.ADVANCE }

        assertEquals(BehaviorKind.HOLD to UnitStateKind.IDLE, decide(world).let { it.behavior to it.state })

        world.tick = 4
        unit.x = 28.0 // 4.0 away
        assertEquals(BehaviorKind.HOLD, decide(world).behavior)

        unit.x = 27.9
        assertEquals(BehaviorKind.ADVANCE, decide(world).behavior)
    }

    @Test
    fun `a holding unit looks around on its cadence only`() {
        val world = world(red("raider", 32.0, 20.0), blue("footman", 60.0, 5.0)) // on its place already
        val unit = decide(world)
        world.units[1].apply {
            x = 35.0
            z = 20.0
        }
        world.tick = 3

        assertEquals(BehaviorKind.HOLD, decide(world).behavior)

        world.tick = 4 // (4 + 1) % 5 = 0
        decide(world)
        assertEquals(BehaviorKind.ENGAGE, unit.behavior)
    }

    @Test
    fun `the widest unit arrives too`() {
        val giant = raider.copy(radius = 3.0)
        val match = CombatWorlds.match(
            red("raider", 20.0, 20.0),
            blue("footman", 60.0, 5.0),
            unitTypes = listOf(giant, TestDefinitions.footman.copy(perception = raider.perception)),
        )

        assertEquals(BehaviorKind.HOLD, match.run(150).last().units[0].behavior)
    }

    // Peaceful

    @Test
    fun `a peaceful unit runs from the enemy it sees`() {
        val unit = decide(world(red("villager", 10.0, 10.0), blue("footman", 15.0, 10.0)))

        assertEquals(UnitStateKind.MOVING to BehaviorKind.AVOID, unit.state to unit.behavior)
        assertEquals("flee", unit.animation)
        assertEquals(MovementIntent.Mode.FLEE to 15.0, unit.intent.mode to unit.intent.targetX)
        assertNull(unit.pendingAbility)
    }

    @Test
    fun `a peaceful unit never attacks, even cornered`() {
        val outputs = match(red("villager", 1.5, 1.5), blue("footman", 3.0, 3.0)).run(200)

        val events = outputs.flatMap { it.events }
        assertTrue(events.any { it is Damaged && it.targetId == 1 }, "the footman should have struck it")
        assertTrue(events.none { it is AttackStarted && it.unitId == 1 })
    }

    @Test
    fun `a peaceful unit left alone goes home and stays there`() {
        val villager = match(red("villager", 20.0, 20.0), blue("hermit", 60.0, 5.0)).run(200).last().units[0]

        assertEquals(UnitStateKind.IDLE to BehaviorKind.HOLD, villager.state to villager.behavior)
        assertTrue(abs(villager.x - 32.0) <= 2.0, "at ${villager.x}")
    }

    @Test
    fun `a peaceful unit whose pursuer dies goes on its way at once`() {
        val world = world(red("villager", 10.0, 10.0), blue("footman", 15.0, 10.0))
        decide(world)
        world.units[1].hp = 0.0
        world.tick = 1 // off cadence

        val villager = decide(world)

        assertEquals(BehaviorKind.ADVANCE to null, villager.behavior to villager.targetId)
    }

    // Neutral

    @Test
    fun `a neutral unit ignores an enemy within reach`() {
        val outputs = match(red("hermit", 10.0, 10.0), blue("hermit", 11.0, 10.0)).run(100)

        assertTrue(outputs.flatMap { it.events }.none { it is AttackStarted })
    }

    @Test
    fun `a neutral unit strikes back at its attacker, not at its nearest enemy`() {
        val world = world(red("hermit", 10.0, 10.0), blue("footman", 11.0, 10.0), blue("archer", 16.0, 10.0))
        val sting = TestDefinitions.archer.abilities[0]

        Damage.deal(world, sourceId = 3, sting, world.units[0])

        assertEquals(BehaviorKind.ENGAGE to 3, decide(world).let { it.behavior to it.targetId })
    }

    @Test
    fun `an attacker is kept until it dies, then the next one to strike replaces it`() {
        val world = world(red("hermit", 10.0, 10.0), blue("footman", 11.0, 10.0), blue("footman", 10.0, 11.0))
        val hermit = world.units[0]
        val slash = TestDefinitions.footman.abilities[0]

        Damage.deal(world, sourceId = 2, slash, hermit)
        Damage.deal(world, sourceId = 3, slash, hermit)
        assertEquals(2, hermit.attackerId)

        world.units[1].hp = 0.0
        Damage.deal(world, sourceId = 3, slash, hermit)
        assertEquals(3, hermit.attackerId)
    }

    @Test
    fun `an attacker that is dead or beyond the leash is forgotten`() {
        for ((attackerX, attackerHp) in listOf(11.0 to 0.0, 22.9 to 120.0)) { // dead; edge 12.1
            val world = world(red("hermit", 10.0, 10.0), blue("footman", attackerX, 10.0), blue("footman", 30.0, 10.0))
            world.units[1].hp = attackerHp
            world.units[0].attackerId = 2

            val hermit = decide(world)

            assertEquals(BehaviorKind.HOLD to null, hermit.behavior to hermit.attackerId, "attacker at $attackerX")
        }
    }

    @Test
    fun `a blow from near replaces an attacker beyond the leash`() {
        val world = world(red("hermit", 10.0, 10.0), blue("footman", 22.9, 10.0), blue("footman", 11.0, 10.0))
        world.units[0].attackerId = 2 // edge 12.1

        Damage.deal(world, sourceId = 3, TestDefinitions.footman.abilities[0], world.units[0])

        assertEquals(3, world.units[0].attackerId)
    }

    // The list

    @Test
    fun `the order of the list decides`() {
        val attack = BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED)
        val run = BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED)
        for ((behaviors, expected) in listOf(
            listOf(attack, run) to BehaviorKind.ENGAGE,
            listOf(run, attack) to BehaviorKind.AVOID,
            listOf(BehaviorDef.Advance(Place.ENEMY_BASE), attack) to BehaviorKind.ADVANCE,
        )) {
            val types = TestDefinitions.allUnits + raider.copy(behaviors = behaviors)

            val unit = decide(world(red("raider", 10.0, 10.0), blue("footman", 15.0, 10.0), types = types))

            assertEquals(expected, unit.behavior, "$behaviors")
        }
    }

    @Test
    fun `a unit that defends its place does not hesitate when it leaves it`() {
        val defend = listOf(
            BehaviorDef.Advance(Place.ENEMY_BASE),
            BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED),
        )
        val types = TestDefinitions.allUnits + raider.copy(behaviors = defend)
        // The place is (32, 20): the unit has arrived, then follows its enemy 3 blocks away from it.
        val world = world(red("raider", 32.0, 20.0), blue("footman", 40.0, 20.0), types = types)
        val unit = decide(world)
        assertEquals(BehaviorKind.ENGAGE, unit.behavior)
        unit.x = 35.0
        world.tick = 4 // (4 + 1) % 5 = 0

        assertEquals(BehaviorKind.ENGAGE, decide(world).behavior)
    }

    @Test
    fun `an attacker too far to be noticed does not change the behavior it caused`() {
        val fightWhatItSees = BehaviorDef.Engage(EnemyCondition.ENEMY_PERCEIVED)
        val avoidWhatItSees = BehaviorDef.Avoid(EnemyCondition.ENEMY_PERCEIVED)
        for ((behaviors, expected) in listOf(
            listOf(fightWhatItSees, BehaviorDef.Avoid(EnemyCondition.ATTACKED)) to BehaviorKind.AVOID,
            listOf(avoidWhatItSees, BehaviorDef.Engage(EnemyCondition.ATTACKED)) to BehaviorKind.ENGAGE,
        )) {
            val types = TestDefinitions.allUnits + raider.copy(behaviors = behaviors)
            // Edge 10: beyond the radius, 8, within the leash, 12.
            val world = world(red("raider", 10.0, 10.0), blue("footman", 20.8, 10.0), types = types)
            world.units[0].attackerId = 2
            assertEquals(expected, decide(world).behavior, "$behaviors")
            world.tick = 4 // (4 + 1) % 5 = 0

            assertEquals(expected, decide(world).behavior, "$behaviors, next decision")
        }
    }

    @Test
    fun `a timid unit fights only once struck`() {
        val timid = villager.copy(
            behaviors = listOf(BehaviorDef.Engage(EnemyCondition.ATTACKED)) + villager.behaviors,
        )
        val types = TestDefinitions.allUnits + timid
        val world = world(red("villager", 10.0, 10.0), blue("footman", 12.0, 10.0), types = types)

        assertEquals(BehaviorKind.AVOID, decide(world).behavior)

        Damage.deal(world, sourceId = 2, TestDefinitions.footman.abilities[0], world.units[0])
        world.tick = 4
        assertEquals(BehaviorKind.ENGAGE to 0, decide(world).let { it.behavior to it.pendingAbility })
        assertEquals("walk" to 4, world.units[0].animation to world.units[0].animationStartTick)
    }

    @Test
    fun `after a fright a peaceful unit goes back to its own behavior`() {
        val world = world(red("villager", 10.0, 10.0), blue("footman", 40.0, 10.0))
        val villager = decide(world)
        assertEquals(BehaviorKind.ADVANCE, villager.behavior)
        villager.behavior = BehaviorKind.FLEE // its fear has just ended
        world.tick = 1

        assertEquals(UnitStateKind.MOVING to BehaviorKind.ADVANCE, decide(world).let { it.state to it.behavior })
    }

    @Test
    fun `a decision records only the enemies perceived`() {
        val world = world(
            red("raider", 10.0, 10.0),
            blue("footman", 15.0, 10.0),
            blue("footman", 30.0, 10.0),
            debug = true,
        )

        decide(world)

        val decision = (world.debug as RecordingDebugCollector).drain().decisions.first { it.unitId == 1 }
        assertEquals(listOf(2), decision.topCandidates.map { it.id })
    }

    @Test
    fun `a decision without a search records no enemy`() {
        val world = world(
            red("raider", 10.0, 10.0),
            red("hermit", 10.0, 12.0),
            blue("footman", 15.0, 10.0),
            debug = true,
        )

        decide(world)

        val decisions = (world.debug as RecordingDebugCollector).drain().decisions
        assertEquals(emptyList(), decisions.first { it.unitId == 2 }.topCandidates)
    }
}
