package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.BehaviorKind

/** The clip of a unit on its way (engine.md §5.6). */
internal fun UnitState.movingClip(): String = clipOffTheGround() ?: when (behavior) {
    BehaviorKind.FLEE, BehaviorKind.AVOID -> def.animations.flee
    BehaviorKind.ENGAGE, BehaviorKind.ADVANCE, BehaviorKind.HOLD -> def.animations.move
}

/** The clip of a unit that stays where it is: it still holds on to its ladder, or floats. */
internal fun UnitState.waitingClip(): String = clipOffTheGround() ?: def.animations.idle

private fun UnitState.clipOffTheGround(): String? = when {
    footing.isLadder -> def.animations.climb
    isInWater -> def.animations.swim
    else -> null
}
