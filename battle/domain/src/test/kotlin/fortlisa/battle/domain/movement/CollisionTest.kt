package fortlisa.battle.domain.movement

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.fixtures.TestDefinitions
import fortlisa.battle.domain.fixtures.asciiArena
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.tuning.Tuning
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Named test of docs/test-strategy.md: the indexed collisions give, bit for bit, the positions of the exhaustive
 * walk over every pair in lexicographic (i, j) order (engine.md §8), on 200 units over 100 ticks.
 */
class CollisionTest {
    @Test
    fun `collisions give bit for bit the positions of the exhaustive pair walk, 200 units over 100 ticks`() {
        val arena = walledArena(sizeX = 64, sizeZ = 40)
        val rng = Rng(2026L)
        val units = List(200) { k -> crowdMember(k, rng) }
        val indexed = arena.world(units)
        val exhaustive = arena.world(units.map { UnitState(it.id, it.team, it.def).apply { hp = it.hp } })
        val movement = MovementSystem()
        val collisions = Collisions()
        var ticksWithOverlaps = 0

        repeat(100) { tick ->
            // The full phase 6 only evolves the crowd; the pass compared is a standalone one, run on both copies of
            // the same positions, so that any difference comes from collisions alone, not from steering.
            movement.run(indexed)
            copyPositions(from = indexed, to = exhaustive)
            collisions.run(indexed)
            if (exhaustivePairWalk(exhaustive)) ticksWithOverlaps += 1

            for (k in units.indices) {
                val expected = exhaustive.units[k]
                val actual = indexed.units[k]
                assertEquals(expected.x.toRawBits(), actual.x.toRawBits(), "x of ${actual.id} at tick $tick")
                assertEquals(expected.z.toRawBits(), actual.z.toRawBits(), "z of ${actual.id} at tick $tick")
            }
        }
        assertEquals(100, ticksWithOverlaps) // every tick exercised real pushes
    }

    /** The flat-small grid: open inside, walls on the ring. */
    private fun walledArena(sizeX: Int, sizeZ: Int) = asciiArena(
        List(sizeZ) { j ->
            List(sizeX) { i -> if (i in 1 until sizeX - 1 && j in 1 until sizeZ - 1) "." else "#" }.joinToString(" ")
        }.joinToString("\n"),
    )

    /** A dense crowd: half rushes to the middle, half to the west wall, so units overlap and hit walls. */
    private fun crowdMember(k: Int, rng: Rng): UnitState {
        val types = listOf(TestDefinitions.footman, TestDefinitions.archer, TestDefinitions.pikeman)
        val def = if (k % 25 == 0) TestDefinitions.troll else types[k % types.size]
        return UnitState(k + 1, if (k % 2 == 0) Team.RED else Team.BLUE, def).apply {
            x = 4.0 + rng.nextDouble() * 40.0
            z = 10.0 + rng.nextDouble() * 20.0
            when {
                k % 17 == 0 -> hp = 0.0
                k % 10 == 0 -> intent.separateOnly()
                k % 2 == 0 -> intent.approach(32.0, 20.0, radius = 0.5, stop = 0.0)
                else -> intent.approach(1.0, 20.0, radius = 0.5, stop = 0.0)
            }
        }
    }

    private fun copyPositions(from: World, to: World) {
        for (k in from.units.indices) {
            to.units[k].x = from.units[k].x
            to.units[k].z = from.units[k].z
        }
    }

    /** engine.md §8 read literally: every pair (i < j), no index. Returns true if any pair overlapped. */
    private fun exhaustivePairWalk(world: World): Boolean {
        val units = world.units
        var overlapped = false
        repeat(Tuning.COLLISION_ITERATIONS) { _ ->
            val xs = DoubleArray(units.size) { units[it].x }
            val zs = DoubleArray(units.size) { units[it].z }
            val accX = DoubleArray(units.size)
            val accZ = DoubleArray(units.size)
            for (i in units.indices) {
                for (j in i + 1 until units.size) {
                    if (!units[i].alive || !units[j].alive) continue
                    val ri = units[i].def.radius
                    val rj = units[j].def.radius
                    val dx = xs[j] - xs[i]
                    val dz = zs[j] - zs[i]
                    val dist = sqrt(dx * dx + dz * dz)
                    if (dist < ri + rj) {
                        overlapped = true
                        val o = ri + rj - dist
                        val mi = ri * ri
                        val mj = rj * rj
                        val ax = if (dist == 0.0) 1.0 else dx / dist
                        val az = if (dist == 0.0) 0.0 else dz / dist
                        accX[i] += -o * mj / (mi + mj) * ax
                        accZ[i] += -o * mj / (mi + mj) * az
                        accX[j] += o * mi / (mi + mj) * ax
                        accZ[j] += o * mi / (mi + mj) * az
                    }
                }
            }
            for (i in units.indices) {
                if (units[i].alive) moveWithFallback(world.nav.pathsOf(units[i].def), units[i], accX[i], accZ[i])
            }
        }
        return overlapped
    }
}
