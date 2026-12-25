package fortlisa.battle.domain.nav

import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** What going straight costs a unit of [radius] (engine.md §8, "Chemin"). */
internal class StraightLines(private val cells: UnitCells, private val radius: Double) {
    private val grid = cells.grid

    /** Between the centres of two cells. A line does not climb: at the ladder where it starts, the unit has climbed. */
    fun costBetween(from: Int, to: Int): Double {
        val footing = if (cells.footing(from) == Footing.LADDER) cells.footing(to) else cells.footing(from)
        return cost(cells.centreX(from), cells.centreZ(from), cells.centreX(to), cells.centreZ(to), footing)
    }

    /**
     * For a unit on [footing], read every [Tuning.LINE_STEP]; infinite if it does not fit on the way, or could not leave
     * it.
     */
    fun cost(fromX: Double, fromZ: Double, toX: Double, toZ: Double, footing: Footing): Double {
        val length = distance(fromX, fromZ, toX, toZ)
        val steps = EngineMath.ceil(length / Tuning.LINE_STEP).toInt()
        var cost = 0.0
        for (k in 0 until steps) {
            val t = (k + HALF) / steps
            val x = fromX + (toX - fromX) * t
            val z = fromZ + (toZ - fromZ) * t
            if (!grid.isValid(x, z, radius, footing) || !cells.canLeave(x, z)) return Double.POSITIVE_INFINITY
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

    companion object {
        /** Two costs this near are the same: rounding only. */
        const val ROUNDING = 1e-6
        private const val HALF = 0.5
    }
}

internal fun distance(fromX: Double, fromZ: Double, toX: Double, toZ: Double): Double {
    val dx = toX - fromX
    val dz = toZ - fromZ
    return EngineMath.sqrt(dx * dx + dz * dz)
}
