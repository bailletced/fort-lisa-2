package fortlisa.battle.domain.movement

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import kotlin.test.Test
import kotlin.test.assertEquals

/** engine.md §8 "Collisions". Footmen have radius 0.4, so two of them overlap below 0.8. */
class CollisionsTest {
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
        }

    private fun collide(vararg units: UnitState) = Collisions().run(arena.world(units.toList()))

    @Test
    fun `two overlapping units of equal size each take half the overlap, enemies included`() {
        val a = unit(1, 5.0, 4.0)
        val b = unit(2, 5.0, 4.5, team = Team.BLUE)

        collide(a, b)

        assertEquals(3.85, a.z, 1e-12) // overlap 0.3, half each along the axis a → b (+Z)
        assertEquals(4.65, b.z, 1e-12)
        assertEquals(5.0, a.x)
        assertEquals(5.0, b.x)
    }

    @Test
    fun `a unit in the air and one on the ground pass each other, two in the air do not`() {
        val flyer = TestDefinitions.footman.copy(altitude = 4.0)
        val onTheGround = unit(1, 5.0, 4.0)
        val inTheAir = unit(2, 5.0, 4.5, def = flyer)
        val alsoInTheAir = unit(3, 5.0, 5.0, def = flyer)

        collide(onTheGround, inTheAir, alsoInTheAir)

        assertEquals(4.0, onTheGround.z)
        assertEquals(4.35, inTheAir.z, 1e-12) // overlap 0.3 with the other flyer, half each
        assertEquals(5.15, alsoInTheAir.z, 1e-12)
    }

    @Test
    fun `units push each other only if their bodies meet in height`() {
        for ((elevation, z) in listOf(1.79 to 3.85, 1.8 to 4.0)) { // BODY_HEIGHT = 1.8
            val below = unit(1, 5.0, 4.0)
            val above = unit(2, 5.0, 4.5).apply { this.elevation = elevation }

            collide(below, above)

            assertEquals(z, below.z, 1e-12, "elevation $elevation")
        }
    }

    @Test
    fun `at a ladder, only allies let each other by, and only if one is on its way`() {
        fun zAfterMeeting(state: UnitStateKind, other: Team, behavior: BehaviorKind, inRange: Boolean = false): Double {
            val atTheLadder = unit(1, 5.0, 4.0).apply {
                isAtALadder = true
                this.state = state
                this.behavior = behavior
                intent.facesTarget = inRange
            }
            collide(atTheLadder, unit(2, 5.0, 4.5, team = other))
            return atTheLadder.z
        }

        assertEquals(4.0, zAfterMeeting(UnitStateKind.MOVING, Team.RED, BehaviorKind.ENGAGE))
        val passing = unit(1, 5.0, 4.0).apply { state = UnitStateKind.MOVING }
        collide(passing, unit(2, 5.0, 4.5).apply { isAtALadder = true })
        assertEquals(4.0, passing.z, "the other one is at the ladder")
        val farFromLadders = unit(1, 5.0, 4.0).apply { state = UnitStateKind.MOVING }
        collide(farFromLadders, unit(2, 5.0, 4.5))
        assertEquals(3.85, farFromLadders.z, 1e-12) // overlap 0.3, half each
        assertEquals(3.85, zAfterMeeting(UnitStateKind.MOVING, Team.BLUE, BehaviorKind.ENGAGE), 1e-12)
        assertEquals(3.85, zAfterMeeting(UnitStateKind.IDLE, Team.RED, BehaviorKind.HOLD), 1e-12)
        assertEquals(3.85, zAfterMeeting(UnitStateKind.MOVING, Team.RED, BehaviorKind.ENGAGE, inRange = true), 1e-12)
    }

    @Test
    fun `the larger unit moves less, in proportion to the squared radii`() {
        val footman = unit(1, 5.0, 4.0)
        val troll = unit(2, 6.0, 4.0, def = TestDefinitions.troll)

        collide(footman, troll)

        // Overlap 0.4 + 1.2 − 1 = 0.6; the footman takes 1.44 / 1.6 of it, the troll 0.16 / 1.6.
        assertEquals(4.46, footman.x, 1e-12)
        assertEquals(6.06, troll.x, 1e-12)
    }

    @Test
    fun `units on the same spot split along +X, the lower id towards −X`() {
        val a = unit(1, 5.0, 4.0)
        val b = unit(2, 5.0, 4.0)

        collide(a, b)

        assertEquals(4.6, a.x, 1e-12)
        assertEquals(5.4, b.x, 1e-12)
        assertEquals(4.0, a.z)
    }

    @Test
    fun `pushes are summed before they are applied, then a second pass resolves what the first created`() {
        // Pass 1: a −0.1, b +0.1 − 0.1, c +0.1. Pass 2 (gaps of 0.7): a −0.05, b 0, c +0.05.
        val a = unit(1, 5.0, 4.0)
        val b = unit(2, 5.6, 4.0)
        val c = unit(3, 6.2, 4.0)

        collide(a, b, c)

        assertEquals(4.85, a.x, 1e-12)
        assertEquals(5.6, b.x, 1e-12)
        assertEquals(6.35, c.x, 1e-12)
    }

    @Test
    fun `exactly COLLISION_ITERATIONS passes run, each on a fresh photo`() {
        // Pass 1 pushes b into c (a −0.2, b +0.2); pass 2 splits b and c (b −0.1, c +0.1); a third would split a, b.
        val a = unit(1, 5.0, 4.0)
        val b = unit(2, 5.4, 4.0)
        val c = unit(3, 6.2, 4.0)

        collide(a, b, c)

        assertEquals(4.8, a.x, 1e-12)
        assertEquals(5.5, b.x, 1e-12)
        assertEquals(6.3, c.x, 1e-12)
    }

    @Test
    fun `a push into a wall falls back like integration`() {
        // The west wall stops x at 1.4: a cannot take its share, b takes its own on each pass.
        val a = unit(1, 1.45, 4.0)
        val b = unit(2, 1.85, 4.0)

        collide(a, b)

        assertEquals(1.45, a.x)
        assertEquals(2.15, b.x, 1e-12) // pass 1: +0.2; pass 2, gap 0.6: +0.1
    }

    @Test
    fun `a push that would cross a wall keeps only its part along the wall`() {
        // The west wall stops x at 1.4. Pass 1: 0.4243 apart, overlap 0.3757, half each along (0.707, 0.707):
        // a's x would reach 1.277, so a only slides along z, by −0.1328; b takes its full share. Pass 2: 0.7123
        // apart, overlap 0.0877 along the new axis: a's x would reach 1.383, so a slides along z again.
        val a = unit(1, 1.41, 4.0)
        val b = unit(2, 1.71, 4.3)

        collide(a, b)

        assertEquals(1.41, a.x)
        assertEquals(3.832327263718625, a.z, 1e-12)
        assertEquals(1.869493429136489, b.x, 1e-12)
        assertEquals(4.467672736281375, b.z, 1e-12)
    }

    @Test
    fun `dead units take no part in collisions`() {
        val dead = unit(1, 5.0, 4.0).apply { hp = 0.0 }
        val alive = unit(2, 5.2, 4.0)

        collide(dead, alive)

        assertEquals(5.0, dead.x)
        assertEquals(5.2, alive.x)
    }

    @Test
    fun `touching units do not push each other`() {
        // Radius 0.5: the sum and the distance are both exactly 1.
        val a = unit(1, 5.0, 3.0, def = TestDefinitions.footman.copy(radius = 0.5))
        val b = unit(2, 5.0, 4.0, def = TestDefinitions.footman.copy(radius = 0.5))

        collide(a, b)

        assertEquals(3.0, a.z)
        assertEquals(4.0, b.z)
    }
}
