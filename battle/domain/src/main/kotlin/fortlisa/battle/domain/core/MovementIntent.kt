package fortlisa.battle.domain.core

import fortlisa.battle.domain.nav.Footing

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

    /** Where to climb, or go down to, once on the ladder it approaches; null if it does not climb. */
    var climb: Footing? = null

    /** SEPARATE_ONLY for an ally that goes first up or down a ladder. */
    var givesWayAtALadder: Boolean = false
        private set

    fun hold() {
        mode = Mode.HOLD
        givesWayAtALadder = false
    }

    fun separateOnly(atALadder: Boolean = false) {
        mode = Mode.SEPARATE_ONLY
        givesWayAtALadder = atALadder
    }

    /** Away from (x, z). */
    fun flee(x: Double, z: Double) {
        mode = Mode.FLEE
        givesWayAtALadder = false
        targetX = x
        targetZ = z
    }

    /** [facesTarget]: the unit looks at its target wherever separation pushes it (engine.md §8 step 3). */
    fun approach(x: Double, z: Double, radius: Double, stop: Double, facesTarget: Boolean = false) {
        mode = Mode.APPROACH
        givesWayAtALadder = false
        targetX = x
        targetZ = z
        targetRadius = radius
        stopDistance = stop
        this.facesTarget = facesTarget
        climb = null
    }
}
