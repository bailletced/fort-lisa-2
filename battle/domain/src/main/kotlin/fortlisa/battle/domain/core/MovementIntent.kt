package fortlisa.battle.domain.core

/** Written by DecisionSystem (phase 3), read by MovementSystem (phase 6). One per unit, mutated in place. */
class MovementIntent(
    var mode: Mode = Mode.HOLD,
    var targetX: Double = 0.0,
    var targetZ: Double = 0.0,
    var targetRadius: Double = 0.0,
    var stopDistance: Double = 0.0,
) {
    enum class Mode { HOLD, SEPARATE_ONLY, APPROACH }

    fun hold() {
        mode = Mode.HOLD
    }

    fun separateOnly() {
        mode = Mode.SEPARATE_ONLY
    }

    fun approach(x: Double, z: Double, radius: Double, stop: Double) {
        mode = Mode.APPROACH
        targetX = x
        targetZ = z
        targetRadius = radius
        stopDistance = stop
    }
}
