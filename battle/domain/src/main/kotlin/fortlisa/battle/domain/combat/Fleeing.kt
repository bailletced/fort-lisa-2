package fortlisa.battle.domain.combat

import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World

/** One tick of fear less, in the air too (engine.md §5.4 step 0). */
internal fun UnitState.calmDown() {
    val fear = fear ?: return
    fear.ticksRemaining -= 1
    if (fear.ticksRemaining == 0) this.fear = null
}

/** Sets the intent of a FLEEING [unit]: away from where the source is now, or was when it died (engine.md §5.5). */
internal fun World.fleeFromFear(unit: UnitState) {
    val fear = checkNotNull(unit.fear) { "unit ${unit.id} FLEEING without fear" }
    val source = unit(fear.sourceId)
    if (source != null && source.alive) {
        fear.x = source.x
        fear.z = source.z
    }
    unit.intent.flee(fear.x, fear.z)
}
