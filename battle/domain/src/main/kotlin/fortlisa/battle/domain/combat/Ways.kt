package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.1: a path leads [unit] to where one of its abilities reaches [enemy]. */
internal fun World.canApproach(unit: UnitState, enemy: UnitState): Boolean =
    canReach(unit, enemy, largestRange(unit.def))

/** A path leads [unit] to where [enemy] is within [range], edge to edge. */
internal fun World.canReach(unit: UnitState, enemy: UnitState, range: Double): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, enemy.x, enemy.z, arrivalDistance(unit, enemy, range))

/** engine.md §5.1: a path leads [unit] to [place]. */
internal fun World.canGoTo(unit: UnitState, place: PlaceDef): Boolean =
    nav.pathsOf(unit.def).leads(unit.x, unit.z, place.x, place.z, Tuning.ADVANCE_ARRIVED)

/** [unit] perceives every enemy and can reach them all: if it holds, none is left, which does not last. */
internal fun World.seesEveryWay(unit: UnitState): Boolean = unit.def.perception == null && nav.pathsOf(unit.def).isOpen

/** engine.md §8, "Chemin": after each decision, the way to where the unit goes. AVOID runs straight away. */
internal fun World.planRoute(unit: UnitState) {
    val route = unit.route
    when (unit.behavior) {
        BehaviorKind.ENGAGE -> {
            val target = checkNotNull(livingTargetOf(unit)) { "unit ${unit.id} engages no living target" }
            route.headTo(target.x, target.z, arrivalDistance(unit, target, largestRange(unit.def)))
        }

        BehaviorKind.ADVANCE -> {
            val place = checkNotNull(unit.destination) { "unit ${unit.id} advances to no place" }
            route.headTo(place.x, place.z, Tuning.ADVANCE_ARRIVED)
        }

        else -> {
            route.clear()
            return
        }
    }
    nav.pathsOf(unit.def).plan(route, unit.x, unit.z)
}

/** The unit attacks a living target, within the range of its pending ability. */
internal fun World.isInRange(unit: UnitState): Boolean {
    val abilityIndex = unit.pendingAbility
    val target = livingTargetOf(unit)
    if (unit.behavior != BehaviorKind.ENGAGE || abilityIndex == null || target == null) return false
    return edge(unit, target) <= unit.def.abilities[abilityIndex].range
}

/** Between centres. */
private fun arrivalDistance(unit: UnitState, enemy: UnitState, range: Double): Double =
    unit.def.radius + range + enemy.def.radius

/** A charge does not count: it needs a clear way. */
private fun largestRange(unitDef: UnitDef): Double {
    var largest = 0.0
    for (i in 0 until unitDef.abilities.size) {
        val ability = unitDef.abilities[i]
        if (ability.params !is ChargeParams) largest = maxOf(largest, ability.range)
    }
    return largest
}
