package fortlisa.battle.domain.nav

/** Where a way must lead: within [arrivalDistance] of (x, z), between centres, in blocks. Mutated in place. */
class Goal {
    var x = 0.0
        private set
    var z = 0.0
        private set
    var arrivalDistance = 0.0
        private set

    /** Of what to stand on there, bounds included; everything by default, even the middle of a ladder. */
    private var lowest = Double.NEGATIVE_INFINITY
    private var highest = Double.POSITIVE_INFINITY

    /** At any height, until [between] says otherwise. */
    fun set(x: Double, z: Double, arrivalDistance: Double): Goal {
        this.x = x
        this.z = z
        this.arrivalDistance = arrivalDistance
        return between(Double.NEGATIVE_INFINITY, Double.POSITIVE_INFINITY)
    }

    /** On the ground or on top of a wall, from [lowest] to [highest] blocks above the ground. */
    fun between(lowest: Double, highest: Double): Goal {
        this.lowest = lowest
        this.highest = highest
        return this
    }

    fun accepts(footing: Footing): Boolean = when {
        lowest == Double.NEGATIVE_INFINITY && highest == Double.POSITIVE_INFINITY -> true
        footing.isLadder -> false
        else -> footing.height in lowest..highest
    }
}
