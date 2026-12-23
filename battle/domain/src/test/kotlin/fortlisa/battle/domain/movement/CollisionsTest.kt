package fortlisa.battle.domain.movement

import fortlisa.battle.domain.api.Team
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
    fun `a push into a wall corner keeps the part along the open axis`() {
        val a = unit(1, 1.45, 4.0)
        val b = unit(2, 1.75, 4.3) // overlap 0.8 − 0.424 = 0.376 along (0.707, 0.707)

        collide(a, b)

        // Pass 1 pushes a by (−0.133, −0.133): x would cross the wall, so a only slides along it.
        assertEquals(true, a.z < 3.9, "a.z = ${a.z}")
        assertEquals(true, a.x >= 1.4, "a.x = ${a.x}")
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
