package fortlisa.battle.domain.nav

/** Where a way must lead: within [arrivalDistance] of (x, z), between centres, in blocks. Reused, never kept. */
class Goal {
    var x = 0.0
        private set
    var z = 0.0
        private set
    var arrivalDistance = 0.0
        private set

    /** What to stand on there; null if it does not matter. */
    var footing: Footing? = null
        private set

    fun set(x: Double, z: Double, arrivalDistance: Double, footing: Footing? = null): Goal {
        this.x = x
        this.z = z
        this.arrivalDistance = arrivalDistance
        this.footing = footing
        return this
    }

    fun accepts(footing: Footing): Boolean = this.footing == null || this.footing == footing
}
