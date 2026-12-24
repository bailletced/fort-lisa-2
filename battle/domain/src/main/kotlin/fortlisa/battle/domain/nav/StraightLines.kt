package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath

/** What going straight costs a unit of [radius], on its [grid] (engine.md §8, "Chemin"). */
internal class StraightLines(private val grid: NavGrid, private val radius: Double) {
    /** Read every [STEP]; infinite if the unit does not fit on the way. */
    fun cost(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Double {
        val length = distance(fromX, fromZ, toX, toZ)
        val steps = EngineMath.ceil(length / STEP).toInt()
        var cost = 0.0
        for (k in 0 until steps) {
            val t = (k + HALF) / steps
            val x = fromX + (toX - fromX) * t
            val z = fromZ + (toZ - fromZ) * t
            if (!grid.isValid(x, z, radius)) return Double.POSITIVE_INFINITY
            cost += costUnder(x, z)
        }
        return if (steps == 0) 0.0 else cost * length / steps
    }

    /** The costliest terrain under the body, not only under its centre: a route must not graze the water it avoids. */
    private fun costUnder(x: Double, z: Double): Double {
        val alongX = EngineMath.max(grid.costAt(x - radius, z), grid.costAt(x + radius, z))
        val alongZ = EngineMath.max(grid.costAt(x, z - radius), grid.costAt(x, z + radius))
        return EngineMath.max(alongX, alongZ)
    }

    private companion object {
        /** Blocks. */
        const val STEP = 0.25
        const val HALF = 0.5
    }
}

internal fun distance(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Double {
    val dx = toX - fromX
    val dz = toZ - fromZ
    return EngineMath.sqrt(dx * dx + dz * dz)
}
