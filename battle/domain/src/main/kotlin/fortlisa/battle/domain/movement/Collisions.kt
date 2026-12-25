package fortlisa.battle.domain.movement

import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.spatial.Photo
import fortlisa.battle.domain.tuning.Tuning

/**
 * engine.md §8 "Collisions": COLLISION_ITERATIONS times, on a fresh photo, every overlapping pair of living units
 * (i < j) adds its push to both, then each unit applies its sum by id with the fallback of step 4.
 *
 * Bit-identical to the exhaustive pair walk: pairs are visited in lexicographic (i, j) order (i ascending, then the
 * grid's candidates j > i ascending), so each unit's sum receives the same terms in the same order; the pairs the
 * grid skips do not overlap and add nothing.
 */
class Collisions(private val photo: Photo = Photo()) {
    private var accX = DoubleArray(0)
    private var accZ = DoubleArray(0)

    fun run(world: World) {
        val units = world.units
        val count = units.size
        if (accX.size < count) {
            accX = DoubleArray(count)
            accZ = DoubleArray(count)
        }
        repeat(Tuning.COLLISION_ITERATIONS) {
            photo.take(world)
            accX.fill(0.0, 0, count)
            accZ.fill(0.0, 0, count)
            for (i in 0 until count) {
                if (photo.alive[i]) accumulatePairsOf(world, i)
            }
            for (i in 0 until count) {
                if (photo.alive[i]) moveWithFallback(world.nav.pathsOf(units[i].def), units[i], accX[i], accZ[i])
            }
        }
    }

    /** Pairs (i, j > i) in ascending j, that push each other. */
    private fun accumulatePairsOf(world: World, i: Int) {
        val ri = world.units[i].def.radius
        val n = photo.neighbours(i, ri + photo.maxRadius)
        for (k in 0 until n) {
            val j = photo.neighbour(k)
            val other = world.units[j]
            if (j > i && other.pushes(world.units[i])) accumulatePair(world, i, j)
        }
    }

    private fun accumulatePair(world: World, i: Int, j: Int) {
        val ri = world.units[i].def.radius
        val rj = world.units[j].def.radius
        val dx = photo.x[j] - photo.x[i]
        val dz = photo.z[j] - photo.z[i]
        val dist = EngineMath.sqrt(dx * dx + dz * dz)
        if (dist >= ri + rj) return
        val overlap = ri + rj - dist
        // The other one makes all the way for a banner, which nothing moves.
        val mi = if (world.units[j].isBanner) 0.0 else ri * ri
        val mj = if (world.units[i].isBanner) 0.0 else rj * rj
        // Axis i → j; +X when the centres coincide.
        val axisX = if (dist == 0.0) 1.0 else dx / dist
        val axisZ = if (dist == 0.0) 0.0 else dz / dist
        val pushI = -overlap * mj / (mi + mj)
        val pushJ = overlap * mi / (mi + mj)
        accX[i] += pushI * axisX
        accZ[i] += pushI * axisZ
        accX[j] += pushJ * axisX
        accZ[j] += pushJ * axisZ
    }
}
