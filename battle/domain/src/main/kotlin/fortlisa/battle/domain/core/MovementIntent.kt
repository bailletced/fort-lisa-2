package fortlisa.battle.domain.core

/** Written by DecisionSystem (phase 3), read by MovementSystem (phase 6). One per unit, mutated in place. */
class MovementIntent(
    var mode: Mode = Mode.HOLD,
    var targetX: Double = 0.0,
    var targetZ: Double = 0.0,
    var targetRadius: Double = 0.0,
    var stopDistance: Double = 0.0,
    var facesTarget: Boolean = false,
) {
    enum class Mode { HOLD, SEPARATE_ONLY, APPROACH, FLEE }

    fun hold() {
        mode = Mode.HOLD
    }

    fun separateOnly() {
        mode = Mode.SEPARATE_ONLY
    }

    /** Away from (x, z). */
    fun flee(x: Double, z: Double) {
        mode = Mode.FLEE
        targetX = x
        targetZ = z
    }

    /** [facesTarget]: the unit looks at its target wherever separation pushes it (engine.md §8 step 3). */
    fun approach(x: Double, z: Double, radius: Double, stop: Double, facesTarget: Boolean = false) {
        mode = Mode.APPROACH
        targetX = x
        targetZ = z
        targetRadius = radius
        stopDistance = stop
        this.facesTarget = facesTarget
    }
}
