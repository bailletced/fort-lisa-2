package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitTag
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.MovementIntent
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DecisionSystemTest {
    private val decisions = DecisionSystem()

    /** Radius 0.5 and range 0.5: edges are exact in binary, so range bounds can be tested with ≤. */
    private val duelist = TestDefinitions.footman.copy(
        id = "duelist",
        radius = 0.5,
        abilities = listOf(TestDefinitions.footman.abilities[0].copy(range = 0.5)),
    )
    private val withDuelist = TestDefinitions.allUnits + duelist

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
    fun `an idle unit targets the nearest living enemy and starts approaching`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 20.0, 10.0),
            blue("footman", 15.0, 10.0),
        )
        world.units[2].hp = 0.0 // a dead enemy is no candidate, even nearer
        world.units[2].x = 11.0

        decisions.run(world)

        val unit = world.units[0]
        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals(2, unit.targetId)
        assertEquals(0, unit.pendingAbility)
        assertEquals(StateChanged(1, UnitStateKind.IDLE, UnitStateKind.APPROACH), world.events.first())
    }

    @Test
    fun `on equal scores the lowest id wins`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 10.0, 15.0),
            blue("footman", 10.0, 5.0),
        )

        decisions.run(world)

        assertEquals(2, world.units[0].targetId)
    }

    @Test
    fun `the current target keeps its HYSTERESIS bonus against a slightly nearer enemy`() {
        // edge to 3: 4 − 0.8 = 3.2, score 3.2 − 2 = 1.2; edge to 2: 2.5 − 0.8 = 1.7
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 12.5, 10.0),
            blue("footman", 14.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.tick = 4 // (4 + 1) % 5 == 0: unit 1 decides

        decisions.run(world)

        assertEquals(3, unit.targetId)
    }

    @Test
    fun `an enemy nearer by more than HYSTERESIS takes over the current target`() {
        // edge to 2: 1.5 − 0.8 = 0.7 < 1.2
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 11.5, 10.0),
            blue("footman", 14.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.tick = 4

        decisions.run(world)

        assertEquals(2, unit.targetId)
    }

    @Test
    fun `a pikeman prefers a large target`() {
        // footman: edge 2 − 0.8 = 1.2; troll: edge 5 − 1.6 = 3.4, score 3.4 − 4 = −0.6
        val world = CombatWorlds.world(
            red("pikeman", 10.0, 10.0),
            blue("footman", 12.0, 10.0),
            blue("troll", 15.0, 10.0),
        )

        decisions.run(world)

        assertEquals(3, world.units[0].targetId)
    }

    @Test
    fun `preferences of several tags add up`() {
        val picky = TestDefinitions.pikeman.copy(
            id = "picky",
            targeting = TestDefinitions.pikeman.targeting.copy(
                preferTags = mapOf(
                    UnitTag.INFANTRY to 1.0,
                    UnitTag.RANGED to 1.5,
                ),
            ),
        )
        // footman: 1.2 − 1 = 0.2; archer: edge 3.5 − 0.75 = 2.75, score 2.75 − 1 − 1.5 = 0.25: 0.05 too far to win
        val world = CombatWorlds.world(
            red("picky", 10.0, 10.0),
            blue("footman", 12.0, 10.0),
            blue("archer", 13.5, 10.0),
            unitTypes = TestDefinitions.allUnits + picky,
        )

        decisions.run(world)

        assertEquals(2, world.units[0].targetId)

        val nearer = CombatWorlds.world(
            red("picky", 10.0, 10.0),
            blue("footman", 12.0, 10.0),
            blue("archer", 13.25, 10.0),
            unitTypes = TestDefinitions.allUnits + picky,
        )
        decisions.run(nearer) // archer: 2.5 − 2.5 = 0.0 < 0.2

        assertEquals(3, nearer.units[0].targetId)
    }

    @Test
    fun `reading the nearby enemies only chooses the same targets as reading them all`() {
        val types = listOf("footman", "archer", "pikeman", "troll")
        val random = Random(SEED)
        var changes = 0
        repeat(BATTLES) { battle ->
            val placements = Array(UNITS) { i ->
                val team = if (i < UNITS / 2) Team.RED else Team.BLUE
                // Half-block steps, so that some scores are equal.
                Placement(team, types.random(random), 10 + random.nextInt(40) / 2.0, 10 + random.nextInt(40) / 2.0)
            }
            val targets = List(UNITS) { i -> if (i < UNITS / 2) random.nextInt(UNITS / 2, UNITS) + 1 else null }
            // With a debug collector, every enemy is scored.
            val (nearby, all) = listOf(false, true).map { debug ->
                val world = CombatWorlds.world(*placements, debug = debug)
                for (i in 0 until UNITS / 2) approaching(world.units[i], checkNotNull(targets[i]))
                for (tick in 0 until Tuning.DECISION_PERIOD) decisions.run(world.apply { this.tick = tick })
                world.units.map { unit -> unit.targetId }
            }

            assertEquals(all, nearby, "battle $battle")
            // Further away, the target would not bound the search: every enemy is read.
            changes += (0 until UNITS / 2).count { i ->
                val target = placements[checkNotNull(targets[i]) - 1]
                nearby[i] != targets[i] && hypot(target.x - placements[i].x, target.z - placements[i].z) < NEAR
            }
        }
        assertTrue(changes > BATTLES, "only $changes targets changed: the comparison proves little")
    }

    @Test
    fun `off cadence a unit keeps a living target even when a nearer enemy appears`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 11.5, 10.0),
            blue("footman", 30.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.tick = 5 // (5 + 1) % 5 != 0

        decisions.run(world)

        assertEquals(3, unit.targetId)
        assertTrue(world.events.none { it is StateChanged && it.unitId == 1 })
    }

    @Test
    fun `a dead target forces a decision off cadence`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 11.5, 10.0),
            blue("footman", 30.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.units[2].hp = -1.0
        world.tick = 5

        decisions.run(world)

        assertEquals(2, unit.targetId)
    }

    @Test
    fun `a removed target forces a decision off cadence`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 11.5, 10.0),
            blue("footman", 30.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.units.removeAt(2)
        world.tick = 5

        decisions.run(world)

        assertEquals(2, unit.targetId)
    }

    @Test
    fun `units in WINDUP, RECOVER or KNOCKED_BACK keep their target and ability frozen`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            red("footman", 10.0, 12.0),
            red("footman", 10.0, 14.0),
            blue("footman", 11.0, 30.0),
            blue("footman", 30.0, 30.0),
        )
        world.units[3].hp = 0.0 // their target, unit 4, is dead: a deciding unit would switch to 5
        val frozen = listOf(UnitStateKind.WINDUP, UnitStateKind.RECOVER, UnitStateKind.KNOCKED_BACK)
        for ((i, state) in frozen.withIndex()) {
            world.units[i].apply {
                this.state = state
                targetId = 4
                pendingAbility = 0
                if (state == UnitStateKind.KNOCKED_BACK) {
                    knockback = KnockbackMotion(1.0, 0.0, 0.25, 0.0, 8, elapsed = 0)
                }
            }
        }
        world.tick = 4 // unit 1 is on cadence too

        decisions.run(world)

        for (i in 0..2) assertEquals(4 to 0, world.units[i].targetId to world.units[i].pendingAbility)
        assertEquals(frozen, world.units.take(3).map { it.state })
    }

    @Test
    fun `an approaching unit without any living enemy goes idle and forgets target and ability`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        val unit = approaching(world.units[0], targetId = 2)
        world.units[1].hp = 0.0

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE, unit.state)
        assertNull(unit.targetId)
        assertNull(unit.pendingAbility)
        assertEquals<List<BattleEvent>>(
            listOf(StateChanged(1, UnitStateKind.APPROACH, UnitStateKind.IDLE)),
            world.events,
        )
        assertEquals(MovementIntent.Mode.SEPARATE_ONLY, unit.intent.mode)
    }

    @Test
    fun `an idle unit without any living enemy stays idle silently`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.units[1].hp = 0.0

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE, world.units[0].state)
        assertNull(world.units[0].targetId)
        assertTrue(world.events.isEmpty())
    }

    @Test
    fun `an approaching unit engages a target exactly at range`() {
        // edge = 1.5 − 0.5 − 0.5 = 0.5 = range
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 10.0, 11.5), unitTypes = withDuelist)
        val unit = approaching(world.units[0], targetId = 2)
        unit.intent.approach(10.0, 11.5, 0.5, 0.45) // as set by the previous tick
        world.tick = 3

        decisions.run(world)

        assertEquals(UnitStateKind.WINDUP, unit.state)
        assertEquals(20, unit.cooldowns[0])
        assertEquals(EngineMath.PI / 2, unit.yaw) // towards +Z
        assertEquals("slash" to 3, unit.animation to unit.animationStartTick)
        assertEquals(
            listOf(StateChanged(1, UnitStateKind.APPROACH, UnitStateKind.WINDUP), AttackStarted(1, 2, "sword_slash")),
            world.events.take(2),
        )
        assertEquals(MovementIntent.Mode.HOLD, unit.intent.mode)
    }

    @Test
    fun `engagement uses the range and cooldown of the pending ability`() {
        // edge = 2.5 − 0.5 − 0.5 = 1.5: in reach of the lunge (1.5), not of the jab (0.5)
        val lunging = CombatWorlds.world(
            red("lancer", 10.0, 10.0),
            blue("duelist", 12.5, 10.0),
            unitTypes = withDuelist + lancer,
        )
        val unit = approaching(lunging.units[0], targetId = 2).apply { pendingAbility = 1 }
        lunging.tick = 3

        decisions.run(lunging)

        assertEquals(UnitStateKind.WINDUP, unit.state)
        assertEquals(listOf(0, 40), unit.cooldowns.toList())
        assertEquals("thrust", unit.animation)
        assertEquals(AttackStarted(1, 2, "lunge"), lunging.events[1])

        val jabbing = CombatWorlds.world(
            red("lancer", 10.0, 10.0),
            blue("duelist", 12.5, 10.0),
            unitTypes = withDuelist + lancer,
        )
        approaching(jabbing.units[0], targetId = 2)
        jabbing.tick = 3

        decisions.run(jabbing)

        assertEquals(UnitStateKind.APPROACH, jabbing.units[0].state)
    }

    @Test
    fun `an approaching unit stops short of the range of its pending ability`() {
        val world = CombatWorlds.world(
            red("lancer", 10.0, 10.0),
            blue("duelist", 20.0, 10.0),
            unitTypes = withDuelist + lancer,
        )
        val unit = approaching(world.units[0], targetId = 2).apply { pendingAbility = 1 }
        world.tick = 3

        decisions.run(world)

        assertEquals(1.5 * 0.9, unit.intent.stopDistance) // range of the lunge × STOP_FACTOR
    }

    @Test
    fun `a target just beyond range is not engaged`() {
        val world = CombatWorlds.world(
            red("duelist", 10.0, 10.0),
            blue("duelist", 10.0, 11.5625),
            unitTypes = withDuelist,
        )
        val unit = approaching(world.units[0], targetId = 2)
        world.tick = 3

        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals(0, unit.cooldowns[0])
    }

    @Test
    fun `an ability still recharging is not engaged`() {
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 11.0, 10.0), unitTypes = withDuelist)
        val unit = approaching(world.units[0], targetId = 2).apply { cooldowns[0] = 1 }
        world.tick = 3

        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals(1, unit.cooldowns[0])
    }

    @Test
    fun `an approaching unit waiting in range for its cooldown plays idle, and walks again once out of range`() {
        // edge = 1.5 − 0.5 − 0.5 = 0.5 = range: in range, but the ability recharges
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 10.0, 11.5), unitTypes = withDuelist)
        val unit = approaching(world.units[0], targetId = 2).apply {
            cooldowns[0] = 10
            animation = "walk"
            animationStartTick = 0
        }
        world.tick = 2

        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals("idle" to 2, unit.animation to unit.animationStartTick)

        world.nextTick()
        decisions.run(world)

        assertEquals("idle" to 2, unit.animation to unit.animationStartTick) // still waiting: the clip goes on

        world.units[1].z = 11.5625 // edge = 0.5625 > range
        world.nextTick()
        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals("walk" to 4, unit.animation to unit.animationStartTick)
    }

    @Test
    fun `an archer whose recover ends in range before its cooldown waits idle, not walking in place`() {
        // edge = 9 − 0.35 − 0.35 = 8.3 ≤ range 10; cooldown 30 > windup 12 + recover 8
        val world = CombatWorlds.world(red("archer", 10.0, 10.0), blue("archer", 19.0, 10.0))
        val unit = approaching(world.units[0], targetId = 2).apply {
            state = UnitStateKind.RECOVER
            stateTicks = 8 // recoverTicks = 8
            cooldowns[0] = 10
            animation = "shoot"
        }
        world.tick = 21

        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals("idle" to 21, unit.animation to unit.animationStartTick)
        assertEquals(MovementIntent.Mode.APPROACH, unit.intent.mode)
        assertTrue(unit.intent.facesTarget)
    }

    @Test
    fun `an approaching unit out of range plays its walk clip from the tick it started approaching`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.tick = 3

        decisions.run(world)
        world.nextTick()
        decisions.run(world)

        val unit = world.units[0]
        assertEquals(UnitStateKind.APPROACH, unit.state)
        assertEquals("walk" to 3, unit.animation to unit.animationStartTick)
    }

    @Test
    fun `engaging a target on the same centre keeps the yaw`() {
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 10.0, 10.0), unitTypes = withDuelist)
        val unit = approaching(world.units[0], targetId = 2).apply { yaw = 1.0 }
        world.tick = 3

        decisions.run(world)

        assertEquals(UnitStateKind.WINDUP, unit.state)
        assertEquals(1.0, unit.yaw)
    }

    @Test
    fun `a unit that just started approaching does not engage in the same tick`() {
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 11.0, 10.0), unitTypes = withDuelist)

        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, world.units[0].state)
    }

    @Test
    fun `an approaching unit that switches target on cadence may engage the new one in the same tick`() {
        val world = CombatWorlds.world(
            red("duelist", 10.0, 10.0),
            blue("duelist", 11.0, 10.0),
            blue("duelist", 30.0, 10.0),
            unitTypes = withDuelist,
        )
        val unit = approaching(world.units[0], targetId = 3)
        world.tick = 4

        decisions.run(world)

        assertEquals(UnitStateKind.WINDUP, unit.state)
        assertEquals(AttackStarted(1, 2, "sword_slash"), world.events[1])
    }

    @Test
    fun `recover ends after recoverTicks towards a living target, without engaging in the same tick`() {
        val world = CombatWorlds.world(red("duelist", 10.0, 10.0), blue("duelist", 11.0, 10.0), unitTypes = withDuelist)
        val unit = approaching(world.units[0], targetId = 2).apply {
            state = UnitStateKind.RECOVER
            stateTicks = 5 // recoverTicks = 6
        }

        decisions.run(world)
        assertEquals(UnitStateKind.RECOVER, unit.state)

        world.nextTick()
        decisions.run(world)

        assertEquals(UnitStateKind.APPROACH, unit.state) // in range and ready, yet one transition per tick
        assertEquals(StateChanged(1, UnitStateKind.RECOVER, UnitStateKind.APPROACH), world.events.first())
        assertEquals(MovementIntent.Mode.APPROACH, unit.intent.mode)
    }

    @Test
    fun `recover ends idle when the target died`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            blue("footman", 11.0, 10.0),
            blue("footman", 30.0, 10.0),
        )
        val unit = approaching(world.units[0], targetId = 2).apply {
            state = UnitStateKind.RECOVER
            stateTicks = 6
        }
        world.units[1].hp = 0.0

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE, unit.state) // the decision waits for the next tick
        assertEquals(2, unit.targetId)
        assertEquals(MovementIntent.Mode.SEPARATE_ONLY, unit.intent.mode)
    }

    @Test
    fun `a knockback ends when its motion is over, towards the target if alive`() {
        val world = CombatWorlds.world(
            red("footman", 10.0, 10.0),
            red("footman", 10.0, 12.0),
            blue("footman", 30.0, 10.0),
        )
        val stillFlying = knockedBack(world.units[0], targetId = 3, elapsed = 7)
        val landed = knockedBack(world.units[1], targetId = 3, elapsed = 8)

        decisions.run(world)

        assertEquals(UnitStateKind.KNOCKED_BACK, stillFlying.state)
        assertEquals(7, stillFlying.knockback?.elapsed)
        assertEquals(MovementIntent.Mode.HOLD, stillFlying.intent.mode)
        assertEquals(UnitStateKind.APPROACH, landed.state)
        assertNull(landed.knockback)
    }

    @Test
    fun `a knockback ends idle when the target died`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        val unit = knockedBack(world.units[0], targetId = 2, elapsed = 8)
        world.units[1].hp = 0.0

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE, unit.state)
        assertNull(unit.knockback)
    }

    @Test
    fun `an approaching unit moves towards the current position of its target and stops short of its range`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), red("archer", 10.0, 14.0), blue("troll", 30.0, 12.0))

        decisions.run(world)

        val footman = world.units[0].intent
        assertEquals(MovementIntent.Mode.APPROACH, footman.mode)
        assertEquals(listOf(30.0, 12.0, 1.2), listOf(footman.targetX, footman.targetZ, footman.targetRadius))
        assertEquals(0.6 * 0.9, footman.stopDistance) // range × STOP_FACTOR
        assertFalse(footman.facesTarget) // out of range
        assertEquals(9.0, world.units[1].intent.stopDistance) // preferredRange
    }

    @Test
    fun `a unit with hp at zero takes no decision before phase 7 makes it dead`() {
        val world = CombatWorlds.world(red("footman", 10.0, 10.0), blue("footman", 30.0, 10.0))
        world.units[0].hp = 0.0

        decisions.run(world)

        assertEquals(UnitStateKind.IDLE, world.units[0].state)
        assertNull(world.units[0].targetId)
        assertEquals(MovementIntent.Mode.HOLD, world.units[0].intent.mode)
    }

    private fun approaching(unit: UnitState, targetId: Int): UnitState = unit.apply {
        state = UnitStateKind.APPROACH
        this.targetId = targetId
        pendingAbility = 0
    }

    private fun knockedBack(unit: UnitState, targetId: Int, elapsed: Int): UnitState = unit.apply {
        state = UnitStateKind.KNOCKED_BACK
        this.targetId = targetId
        pendingAbility = 0
        knockback = KnockbackMotion(1.0, 0.0, 0.375, 1.5, totalTicks = 8, elapsed = elapsed)
    }

    private companion object {
        const val SEED = 7
        const val NEAR = 6.0 // blocks between the centres
        const val BATTLES = 50
        const val UNITS = 40
    }
}
