package fortlisa.battle.domain.movement

import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.SteeringTrace
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.KnockbackMotion
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.tuning.Tuning
import kotlin.math.PI
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals

/** engine.md §8, steps 0 to 5. Footmen: radius 0.4, speed 4 blocks/s = 0.2 block/tick. */
class MovementSystemTest {
    // 12 x 8, walls on the ring: x in [1, 11) and z in [1, 7) are open.
    private val arena = asciiArena(
        """
        # # # # # # # # # # # #
        # . . . . . . . . . . #
        # . . . . . . . . . . #
        # . . . . . . . . . . #
        # . . . . . . . . . . #
        # . . . . . . . . . . #
        # . . . . . . . . . . #
        # # # # # # # # # # # #
        """,
    )

    private fun unit(id: Int, x: Double, z: Double, team: Team = Team.RED, def: UnitDef = TestDefinitions.footman) =
        UnitState(id, team, def).apply {
            this.x = x
            this.z = z
            y = 65.0
        }

    private fun move(vararg units: UnitState) = arena.world(units.toList()).also { MovementSystem().run(it) }

    @Test
    fun `a holding unit stays put and keeps its yaw, even with an ally within separation reach`() {
        // 0.9 apart: within 0.4 + 0.4 + 0.3, without overlap.
        val a = unit(1, 5.0, 4.0).apply {
            yaw = 1.0
            vx = 0.3
            intent.hold()
        }
        val b = unit(2, 5.9, 4.0).apply { intent.hold() }

        move(a, b)

        assertEquals(5.0, a.x)
        assertEquals(4.0, a.z)
        assertEquals(0.0, a.vx)
        assertEquals(0.0, a.vz)
        assertEquals(1.0, a.yaw)
        assertEquals(5.9, b.x)
    }

    @Test
    fun `allies too close push each other apart, symmetrically, from where they stood`() {
        val a = unit(1, 5.0, 4.0).apply { intent.separateOnly() }
        val b = unit(2, 5.9, 4.0).apply { intent.separateOnly() }

        move(a, b)

        // (1 − 0.9 / 1.1) × SEP_WEIGHT 0.5 × 0.2 = 0.0181818…
        assertEquals(-0.0181818181818, a.vx, 1e-12)
        assertEquals(0.0, a.vz)
        // b reads a's position from the photo, not where a has just moved: exactly the opposite push.
        assertEquals(-a.vx, b.vx)
        assertEquals(5.0 + a.vx, a.x)
        assertEquals(5.9 + b.vx, b.x)
        assertEquals(PI, a.yaw)
        assertEquals(0.0, b.yaw)
    }

    @Test
    fun `allies in the air push each other apart too, but not those on the ground`() {
        val flyer = TestDefinitions.footman.copy(altitude = 4.0)
        val a = unit(1, 5.0, 4.0, def = flyer).apply { intent.separateOnly() }
        val b = unit(2, 5.9, 4.0, def = flyer).apply { intent.separateOnly() }
        val onTheGround = unit(3, 5.0, 4.9).apply { intent.separateOnly() }

        move(a, b, onTheGround)

        assertEquals(-0.0181818181818, a.vx, 1e-12) // as between two units on the ground
        assertEquals(-a.vx, b.vx)
        assertEquals(0.0 to 0.0, a.vz to onTheGround.vz)
        assertEquals(0.0, onTheGround.vx)
    }

    @Test
    fun `separation adds every ally in reach and ignores enemies, the dead and allies beyond reach`() {
        val a = unit(1, 5.0, 4.0).apply { intent.separateOnly() }
        val enemy = unit(2, 5.5, 4.0, team = Team.BLUE).apply { intent.hold() } // overlaps: collisions only
        val dead = unit(3, 5.0, 4.6).apply {
            hp = 0.0
            intent.hold()
        }
        val beyond = unit(4, 3.8, 4.0).apply { intent.hold() } // 1.2 away, beyond 1.1
        val above = unit(5, 5.0, 3.45).apply { intent.hold() } // 0.55 away along −Z
        val below = unit(6, 5.0, 4.9).apply { intent.hold() } // 0.9 away along +Z
        val world = arena.world(listOf(a, enemy, dead, beyond, above, below), debug = true)

        MovementSystem().run(world)

        val trace = (world.debug as RecordingDebugCollector).drain().steering.first { it.unitId == 1 }
        // ((1 − 0.55 / 1.1) − (1 − 0.9 / 1.1)) × 0.1 = (0.5 − 0.181818…) × 0.1
        assertEquals(0.0318181818181, trace.separationZ, 1e-12)
        assertEquals(0.0, trace.separationX)
    }

    @Test
    fun `in a crowd, each unit's separation is the literal sum over its living allies by id`() {
        val rng = Rng(5L)
        val types = listOf(TestDefinitions.footman, TestDefinitions.archer, TestDefinitions.troll)
        val crowd = List(150) { k ->
            UnitState(k + 1, if (k % 3 == 0) Team.BLUE else Team.RED, types[k % types.size]).apply {
                x = 5.0 + rng.nextDouble() * 14.0
                z = 5.0 + rng.nextDouble() * 10.0
                if (k % 11 == 0) hp = 0.0
                intent.separateOnly()
            }
        }
        crowd[40].x = crowd[43].x // two allies on the same spot
        crowd[40].z = crowd[43].z
        val photoX = crowd.map { it.x }
        val photoZ = crowd.map { it.z }
        val world = asciiArena(List(20) { List(24) { "." }.joinToString(" ") }.joinToString("\n"))
            .world(crowd, debug = true)

        MovementSystem().run(world)

        val steering = (world.debug as RecordingDebugCollector).drain().steering.associateBy { it.unitId }
        for (p in crowd.indices.filter { crowd[it].alive }) {
            val u = crowd[p]
            val (sumX, sumZ) = literalSeparation(crowd, photoX, photoZ, p)
            val weight = Tuning.SEP_WEIGHT * (u.def.speed / Tuning.TICKS_PER_SECOND)
            val trace = steering.getValue(u.id)
            assertEquals((sumX * weight).toRawBits(), trace.separationX.toRawBits(), "separationX of ${u.id}")
            assertEquals((sumZ * weight).toRawBits(), trace.separationZ.toRawBits(), "separationZ of ${u.id}")
        }
    }

    /** engine.md §8 step 2, read literally: every living ally, by ascending id, unweighted. */
    private fun literalSeparation(
        crowd: List<UnitState>,
        xs: List<Double>,
        zs: List<Double>,
        p: Int,
    ): Pair<Double, Double> {
        val u = crowd[p]
        var sumX = 0.0
        var sumZ = 0.0
        for (a in crowd.indices.filter { it != p && crowd[it].alive && crowd[it].team == u.team }) {
            val reach = u.def.radius + crowd[a].def.radius + Tuning.SEP_MARGIN
            val dx = xs[p] - xs[a]
            val dz = zs[p] - zs[a]
            val dist = sqrt(dx * dx + dz * dz)
            val falloff = 1.0 - dist / reach
            when {
                dist >= reach -> Unit

                dist == 0.0 -> sumX += if (u.id > crowd[a].id) falloff else -falloff

                else -> {
                    sumX += dx / dist * falloff
                    sumZ += dz / dist * falloff
                }
            }
        }
        return sumX to sumZ
    }

    @Test
    fun `allies on the same spot split along X, the larger id towards +X`() {
        val a = unit(1, 5.0, 4.0).apply { intent.separateOnly() }
        val b = unit(2, 5.0, 4.0).apply { intent.separateOnly() }
        val world = arena.world(listOf(a, b), debug = true)

        MovementSystem().run(world)

        val steering = (world.debug as RecordingDebugCollector).drain().steering
        // Falloff 1 × SEP_WEIGHT 0.5 × 0.2.
        assertEquals(listOf(-0.1, 0.1), steering.map { it.separationX })
        assertEquals(listOf(0.0, 0.0), steering.map { it.separationZ })
    }

    @Test
    fun `an approaching unit far from its target walks straight at full speed and faces it`() {
        val a = unit(1, 5.0, 4.0).apply { intent.approach(5.0, 1.5, radius = 0.4, stop = 0.54) }

        move(a)

        assertEquals(0.0, a.vx, 1e-15)
        assertEquals(-0.2, a.vz, 1e-15)
        assertEquals(3.8, a.z, 1e-12)
        assertEquals(-PI / 2, a.yaw)
    }

    @Test
    fun `a fleeing unit runs straight away from the source, kept apart from its allies`() {
        val fleeing = unit(1, 5.0, 4.0).apply { intent.flee(2.0, 0.0) }
        val ally = unit(2, 4.1, 4.0).apply { intent.hold() }

        move(fleeing, ally)

        // Away from the source: (3, 4) / 5 × 0.2 = (0.12, 0.16); separation: (1 − 0.9 / 1.1) × 0.1 on X; capped to 0.2.
        val pushedX = 0.12 + (1 - 0.9 / 1.1) * 0.1
        val magnitude = sqrt(pushedX * pushedX + 0.16 * 0.16)
        assertEquals(pushedX / magnitude * 0.2, fleeing.vx, 1e-12)
        assertEquals(0.16 / magnitude * 0.2, fleeing.vz, 1e-12)
    }

    @Test
    fun `a unit waiting in range faces its target even when an ally pushes it the other way`() {
        val waiting = unit(1, 5.0, 4.0).apply {
            yaw = 1.0
            intent.approach(9.0, 4.0, radius = 0.4, stop = 5.0, facesTarget = true)
        }
        val pushing = unit(2, 5.9, 4.0).apply { intent.hold() }

        move(waiting, pushing)

        assertEquals(-0.0181818181818, waiting.vx, 1e-12) // pushed away from the target
        assertEquals(0.0, waiting.yaw)
    }

    @Test
    fun `a unit waiting on the centre of its target keeps its yaw`() {
        val waiting = unit(1, 5.0, 4.0).apply {
            yaw = 1.0
            intent.approach(5.0, 4.0, radius = 0.4, stop = 5.0, facesTarget = true)
        }

        move(waiting)

        assertEquals(1.0, waiting.yaw)
    }

    @Test
    fun `an approaching unit slows down over the arrive zone and stops at its stop distance`() {
        // d = 2 − 0.4 − 0.4 = 1.2; (1.2 − 0.7) / ARRIVE_ZONE 1.0 = 0.5 of full speed.
        val slowing = unit(1, 5.0, 2.0).apply { intent.approach(7.0, 2.0, radius = 0.4, stop = 0.7) }
        val arrived = unit(2, 5.0, 5.0).apply {
            yaw = 2.0
            intent.approach(7.0, 5.0, radius = 0.4, stop = 1.5)
        }

        move(slowing, arrived)

        assertEquals(0.1, slowing.vx, 1e-12)
        assertEquals(5.1, slowing.x, 1e-12)
        assertEquals(0.0, arrived.vx)
        assertEquals(5.0, arrived.x)
        assertEquals(2.0, arrived.yaw)
    }

    @Test
    fun `a target right on the centre gives no direction`() {
        val a = unit(1, 5.0, 4.0).apply {
            yaw = 2.0
            intent.approach(5.0, 4.0, radius = 0.0, stop = -5.0)
        }

        move(a)

        assertEquals(0.0, a.vx)
        assertEquals(0.0, a.vz)
        assertEquals(5.0, a.x)
        assertEquals(4.0, a.z)
        assertEquals(2.0, a.yaw)
    }

    @Test
    fun `separation adds to the desired velocity while under the cap`() {
        // d = 3 − 0.8 = 2.2; (2.2 − 1.7) / ARRIVE_ZONE 1.0 = half speed towards −Z, and the ally behind pushes the
        // same way: −0.1 − (1 − 0.9 / 1.1) × 0.1.
        val a = unit(1, 5.0, 4.0).apply { intent.approach(5.0, 1.0, radius = 0.4, stop = 1.7) }
        val behind = unit(2, 5.0, 4.9).apply { intent.hold() }

        move(a, behind)

        assertEquals(-0.1181818181818, a.vz, 1e-12)
        assertEquals(0.0, a.vx)
    }

    @Test
    fun `units that still overlap after moving are pushed apart in the same phase`() {
        val a = unit(1, 5.0, 4.0).apply { intent.hold() }
        val b = unit(2, 5.5, 4.0).apply { intent.hold() }

        move(a, b)

        assertEquals(4.85, a.x, 1e-12)
        assertEquals(5.65, b.x, 1e-12)
    }

    @Test
    fun `desired speed plus separation is capped at the unit's speed`() {
        // The ally behind pushes towards +X, the way a already goes at full speed.
        val a = unit(1, 5.0, 4.0).apply { intent.approach(10.0, 4.0, radius = 0.4, stop = 0.5) }
        val behind = unit(2, 4.1, 4.0).apply { intent.hold() }
        val world = arena.world(listOf(a, behind), debug = true)

        MovementSystem().run(world)

        assertEquals(0.2, a.vx, 1e-15)
        val trace = (world.debug as RecordingDebugCollector).drain().steering.first()
        // desired before separation and cap; separation already weighted: (1 − 0.9 / 1.1) × 0.1.
        assertEquals(SteeringTrace(1, 0.2, 0.0, trace.separationX, 0.0), trace)
        assertEquals(0.0181818181818, trace.separationX, 1e-12)
    }

    @Test
    fun `a speed too small to see keeps the yaw but still moves`() {
        // 1.0999999 apart: the push is about 1e-8 block per tick, below YAW_EPSILON.
        val a = unit(1, 5.0, 4.0).apply {
            yaw = 2.0
            intent.separateOnly()
        }
        val b = unit(2, 6.0999999, 4.0).apply { intent.hold() }

        move(a, b)

        assertEquals(2.0, a.yaw)
        assertEquals(-9.09e-9, a.vx, 1e-10)
        assertEquals(5.0 + a.vx, a.x)
    }

    @Test
    fun `a unit blocked diagonally by a wall slides along it, or stays in a corner`() {
        // The west wall stops x at 1.4 for a radius of 0.4.
        val alongZ = unit(1, 1.45, 3.0).apply { intent.approach(0.0, 8.0, radius = 0.0, stop = 0.0) }
        // The north wall stops z at 1.4.
        val alongX = unit(2, 6.0, 1.45).apply { intent.approach(11.0, 0.0, radius = 0.0, stop = 0.0) }
        val corner = unit(3, 10.55, 6.55).apply { intent.approach(12.0, 8.0, radius = 0.0, stop = 0.0) }

        move(alongZ, alongX, corner)

        assertEquals(1.45, alongZ.x)
        assertEquals(3.0 + alongZ.vz, alongZ.z)
        // The velocity is kept even if the wall stopped it: normalize(−1.45, 5) × 0.2.
        assertEquals(-1.45 / sqrt(1.45 * 1.45 + 25.0) * 0.2, alongZ.vx, 1e-15)
        assertEquals(6.0 + alongX.vx, alongX.x)
        assertEquals(1.45, alongX.z)
        assertEquals(10.55, corner.x)
        assertEquals(6.55, corner.z)
    }

    @Test
    fun `when the full step is blocked, the move along X alone is tried before the move along Z alone`() {
        val pillar = asciiArena(
            """
            . . . . . . . . . .
            . . . . . . . . . .
            . . . . . . . . . .
            . . . . . # . . . .
            . . . . . . . . . .
            . . . . . . . . . .
            """,
        )
        // 0.495 from the corner (5, 3) of the pillar; one step of 0.1414 along each axis: the diagonal step ends
        // 0.297 from the corner, each single-axis step 0.408 from it.
        val a = unit(1, 4.65, 2.65).apply { intent.approach(10.0, 8.0, radius = 0.0, stop = 0.0) }

        MovementSystem().run(pillar.world(listOf(a)))

        assertEquals(4.65 + a.vx, a.x)
        assertEquals(2.65, a.z)
        assertEquals(0.1414213562373095, a.vx, 1e-12)
    }

    @Test
    fun `a knocked back unit flies along its motion on a parabola, ignoring its intent`() {
        val a = unit(1, 5.0, 4.0).apply {
            yaw = 2.0
            vx = 0.2
            vz = 0.1
            intent.approach(1.5, 1.5, radius = 0.0, stop = 0.0)
            knockback = KnockbackMotion(
                dirX = 0.6,
                dirZ = 0.8,
                perTick = 0.375,
                height = 1.5,
                totalTicks = 8,
                elapsed = 0,
            )
        }

        move(a)

        assertEquals(5.225, a.x, 1e-12) // 0.6 × 0.375
        assertEquals(4.3, a.z, 1e-12) // 0.8 × 0.375
        assertEquals(1, a.knockback?.elapsed)
        assertEquals(65.65625, a.y, 1e-12) // 64 + 1 + 4 × 1.5 × 1/8 × 7/8
        assertEquals(0.0, a.vx)
        assertEquals(0.0, a.vz)
        assertEquals(2.0, a.yaw)
    }

    @Test
    fun `a knockback lands back on the floor on its last tick and slides along walls`() {
        val a = unit(1, 1.45, 4.0).apply {
            knockback = KnockbackMotion(
                dirX = -0.6,
                dirZ = 0.8,
                perTick = 0.5,
                height = 1.5,
                totalTicks = 8,
                elapsed = 7,
            )
        }

        move(a)

        assertEquals(1.45, a.x)
        assertEquals(4.4, a.z, 1e-12)
        assertEquals(8, a.knockback?.elapsed)
        assertEquals(65.0, a.y)
    }

    @Test
    fun `a knocked back unit records no steering, the others record theirs by id`() {
        val flying = unit(1, 5.0, 4.0).apply {
            knockback = KnockbackMotion(1.0, 0.0, 0.1, 1.0, 8, 0)
        }
        val holding = unit(2, 8.0, 4.0).apply { intent.hold() }
        val walking = unit(3, 8.0, 2.0).apply { intent.approach(8.0, 6.0, radius = 0.0, stop = 0.0) }
        val dead = unit(4, 3.0, 2.0).apply { hp = 0.0 }
        val world = arena.world(listOf(flying, holding, walking, dead), debug = true)

        MovementSystem().run(world)

        val steering = (world.debug as RecordingDebugCollector).drain().steering
        assertEquals(
            listOf(SteeringTrace(2, 0.0, 0.0, 0.0, 0.0), SteeringTrace(3, 0.0, 0.2, 0.0, 0.0)),
            steering,
        )
    }

    @Test
    fun `a dead unit neither moves nor pushes`() {
        val dead = unit(1, 5.0, 4.0).apply {
            hp = 0.0
            vx = 0.3
            intent.approach(9.0, 4.0, radius = 0.0, stop = 0.0)
        }
        val alive = unit(2, 5.2, 4.0).apply { intent.hold() }

        move(dead, alive)

        assertEquals(5.0, dead.x)
        assertEquals(0.3, dead.vx)
        assertEquals(5.2, alive.x)
    }
}
