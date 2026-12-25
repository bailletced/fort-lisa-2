package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.tuning.Tuning

/** Step 4: the intent of the final state (engine.md §5.5, "Intent selon l'état"). */
internal fun World.updateIntent(unit: UnitState) {
    when (unit.state) {
        UnitStateKind.MOVING -> when (unit.behavior) {
            BehaviorKind.ENGAGE -> approach(unit)
            BehaviorKind.FLEE -> fleeFromFear(unit)
            BehaviorKind.AVOID -> avoid(unit)
            BehaviorKind.ADVANCE -> advance(unit)
            BehaviorKind.HOLD -> error("unit ${unit.id} moves while it holds")
        }

        UnitStateKind.IDLE -> unit.intent.separateOnly()

        else -> unit.intent.hold()
    }
}

private fun World.avoid(unit: UnitState) {
    val enemy = checkNotNull(livingTargetOf(unit)) { "unit ${unit.id} avoids no living enemy" }
    unit.intent.flee(enemy.x, enemy.z)
}

private fun World.advance(unit: UnitState) {
    val place = checkNotNull(unit.destination) { "unit ${unit.id} advances to no place" }
    // The distance to stop at is counted from the edge of the unit: here its centre must reach the place.
    unit.intent.approach(place.x, place.z, radius = 0.0, stop = -unit.def.radius)
    followRoute(unit)
}

/** Towards the target, and the clip of a unit waiting in range (engine.md §5.6). */
private fun World.approach(unit: UnitState) {
    val target = checkNotNull(livingTargetOf(unit)) { "unit ${unit.id} approaches no living target" }
    val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} approaches without ability" }
    val ability = unit.def.abilities[abilityIndex]
    val inRange = isInRange(unit)
    // In range, it comes closer only over the ground: its enemy is not worth a swim that a shot spares.
    val staysThere = inRange && !nav.pathsOf(unit.def).isGroundOnly(unit.x, unit.z, target.x, target.z, unit.footing)
    val stop = if (staysThere) ability.range else unit.def.preferredRange ?: (ability.range * Tuning.STOP_FACTOR)
    unit.intent.approach(target.x, target.z, target.def.radius, stop, facesTarget = inRange)
    switchClip(unit, if (inRange) unit.def.animations.idle else unit.def.animations.move)
    if (!inRange) followRoute(unit)
}
