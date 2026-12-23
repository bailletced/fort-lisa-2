package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.random.Rng
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertSame

class SpatialSystemTest {
    private fun openArena(sizeX: Int, sizeZ: Int) =
        asciiArena(List(sizeZ) { List(sizeX) { "." }.joinToString(" ") }.joinToString("\n"))

    private fun unitAt(id: Int, x: Double, z: Double) = UnitState(id, Team.RED, TestDefinitions.footman).apply {
        this.x = x
        this.z = z
    }

    @Test
    fun `after phase 2 the spatial query finds exactly what the brute-force reference finds`() {
        val rng = Rng(42L)
        // A crowd over a 64 x 40 arena, a few strays beyond its edges, one unit in five dead.
        val units = List(300) { k ->
            unitAt(k + 1, rng.nextDouble() * 70.0 - 3.0, rng.nextDouble() * 46.0 - 3.0).apply {
                if (k % 5 == 0) hp = 0.0
            }
        }
        val world = openArena(64, 40).world(units)
        val reference = BruteForceSpatialQuery(units)

        SpatialSystem().run(world)

        repeat(2_000) { _ ->
            val x = rng.nextDouble() * 74.0 - 5.0
            val z = rng.nextDouble() * 50.0 - 5.0
            val radius = rng.nextDouble() * rng.nextDouble() * 30.0
            val expected = reference.near(x, z, radius).map { it.id }

            assertEquals(expected, world.spatial.near(x, z, radius).map { it.id }, "near($x, $z, $radius)")
        }
    }

    @Test
    fun `near lists units by id even when they sit in different buckets`() {
        val world = openArena(20, 20).world(listOf(unitAt(1, 9.5, 9.5), unitAt(2, 3.5, 3.5), unitAt(3, 6.5, 6.5)))

        SpatialSystem().run(world)

        assertEquals(listOf(1, 2, 3), world.spatial.near(6.0, 6.0, 6.0).map { it.id })
        assertEquals(listOf(3), world.spatial.near(6.5, 6.5, 0.1).map { it.id })
        assertEquals(emptyList(), world.spatial.near(6.5, 6.5, 0.0).map { it.id })
    }

    @Test
    fun `a unit killed after phase 2 is no longer found`() {
        val world = openArena(10, 10).world(listOf(unitAt(1, 4.0, 4.0), unitAt(2, 5.0, 4.0)))
        SpatialSystem().run(world)

        world.units[0].hp = 0.0

        assertEquals(listOf(2), world.spatial.near(4.5, 4.0, 2.0).map { it.id })
    }

    @Test
    fun `the index is reused from tick to tick and follows the units to their new positions`() {
        val world = openArena(30, 10).world(listOf(unitAt(1, 2.5, 5.0)))
        val system = SpatialSystem()
        system.run(world)
        val first = world.spatial

        world.units[0].x = 25.5
        system.run(world)

        assertIs<GridSpatialQuery>(first)
        assertSame(first, world.spatial)
        assertEquals(emptyList(), world.spatial.near(2.5, 5.0, 1.0).map { it.id })
        assertEquals(listOf(1), world.spatial.near(25.5, 5.0, 1.0).map { it.id })
    }

    @Test
    fun `units added since the last rebuild are indexed by the next one`() {
        val world = openArena(30, 10).world(listOf(unitAt(1, 2.5, 5.0)))
        val system = SpatialSystem()
        system.run(world)

        world.units += unitAt(2, 3.5, 5.0)
        world.units += unitAt(3, 4.5, 5.0)
        system.run(world)

        assertEquals(listOf(1, 2, 3), world.spatial.near(3.5, 5.0, 1.5).map { it.id })
    }

    @Test
    fun `a system run on another world indexes that world's units`() {
        val system = SpatialSystem()
        val first = openArena(10, 10).world(listOf(unitAt(1, 4.0, 4.0)))
        val second = openArena(10, 10).world(listOf(unitAt(7, 4.0, 4.0)))
        system.run(first)

        system.run(second)

        assertNotSame(first.spatial, second.spatial)
        assertEquals(listOf(7), second.spatial.near(4.0, 4.0, 1.0).map { it.id })
    }
}
