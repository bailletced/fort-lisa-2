package fortlisa.battle.domain.spatial

import fortlisa.battle.domain.math.EngineMath

/**
 * Point indices bucketed by square cells over the arena, rebuilt in place: once its buffers fit, neither a rebuild
 * nor a query allocates. A query lists, in ascending order, every point whose bucket meets the square around the
 * query disc: a superset of the points within the radius, which the caller filters by exact distance. Points
 * outside the arena fall into the nearest edge bucket, so none is ever lost.
 */
class UniformGrid(sizeX: Int, sizeZ: Int) {
    private val cols = EngineMath.max(1.0, EngineMath.ceil(sizeX / CELL_SIZE)).toInt()
    private val rows = EngineMath.max(1.0, EngineMath.ceil(sizeZ / CELL_SIZE)).toInt()

    /** Bucket b holds `entries[bucketStart[b] until bucketStart[b + 1]]`. */
    private val bucketStart = IntArray(cols * rows + 1)
    private val cursor = IntArray(cols * rows)
    private var bucketOf = IntArray(0)
    private var entries = IntArray(0)
    private var candidates = IntArray(0)

    /** Buckets points 0 until count, skipping those not included; within a bucket, points stay in index order. */
    fun rebuild(xs: DoubleArray, zs: DoubleArray, included: BooleanArray, count: Int) {
        if (bucketOf.size < count) {
            bucketOf = IntArray(count)
            entries = IntArray(count)
            candidates = IntArray(count)
        }
        bucketStart.fill(0)
        for (p in 0 until count) {
            bucketOf[p] = if (included[p]) row(zs[p]) * cols + col(xs[p]) else -1
            if (included[p]) bucketStart[bucketOf[p] + 1] += 1
        }
        for (b in 0 until cols * rows) {
            bucketStart[b + 1] += bucketStart[b]
            cursor[b] = bucketStart[b]
        }
        for (p in 0 until count) {
            val b = bucketOf[p]
            if (b < 0) continue
            entries[cursor[b]] = p
            cursor[b] += 1
        }
    }

    /**
     * Collects the candidates for a disc of [radius] ≥ 0 around (x, z) and returns their number; read them with
     * [candidate], in ascending order, before the next query.
     */
    fun query(x: Double, z: Double, radius: Double): Int {
        var n = 0
        for (r in row(z - radius)..row(z + radius)) {
            for (c in col(x - radius)..col(x + radius)) {
                val b = r * cols + c
                for (e in bucketStart[b] until bucketStart[b + 1]) {
                    candidates[n] = entries[e]
                    n += 1
                }
            }
        }
        candidates.sort(0, n)
        return n
    }

    fun candidate(k: Int): Int = candidates[k]

    private fun col(x: Double): Int = EngineMath.floor(x / CELL_SIZE).toInt().coerceIn(0, cols - 1)

    private fun row(z: Double): Int = EngineMath.floor(z / CELL_SIZE).toInt().coerceIn(0, rows - 1)

    private companion object {
        /** Blocks per bucket side. Affects speed only, never results (queries return a superset); sized for J1. */
        const val CELL_SIZE = 2.0
    }
}
