package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.ChargeParams
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.Goal
import fortlisa.battle.domain.nav.restingFootingAt
import fortlisa.battle.domain.tuning.Tuning

private fun World.footingAt(unit: UnitState, place: PlaceDef): Footing =
    nav.pathsOf(unit.def).grid.restingFootingAt(place.x, place.z)

private fun Goal.setTo(place: PlaceDef, footing: Footing): Goal =
    set(place.x, place.z, Tuning.ADVANCE_ARRIVED).between(footing.height, footing.height)

/** [unit] has nothing left to climb or to go down to be at [place]. */
internal fun World.hasFootingOf(unit: UnitState, place: PlaceDef): Boolean = footingAt(unit, place) == unit.footing

/** engine.md §5.1: a path leads [unit] to [place]. */
internal fun World.canGoTo(unit: UnitState, place: PlaceDef): Boolean {
    val goal = nav.goal.setTo(place, footingAt(unit, place))
    return nav.pathsOf(unit.def).leads(unit.x, unit.z, goal, unit.footing)
}

/**
 * [unit] perceives every enemy and can reach them all. When its behavior is HOLD, no enemy is left: it decides at every
 * tick, since that does not last.
 */
internal fun World.seesEveryWay(unit: UnitState): Boolean = unit.def.perception == null && reachesEveryone(unit)

/** Nothing on the ground nor in height keeps [unit] from any enemy. */
internal fun World.reachesEveryone(unit: UnitState): Boolean = !hasFlyingUnits && nav.pathsOf(unit.def).isOpen

/** engine.md §8, "Chemin": after each decision, the way to where the unit goes. AVOID runs straight away. */
internal fun World.planRoute(unit: UnitState) {
    val route = unit.route
    val target = if (unit.behavior == BehaviorKind.ENGAGE) livingTargetOf(unit) else null
    val place = if (unit.behavior == BehaviorKind.ADVANCE) unit.destination else null
    when {
        target != null -> {
            val ability = pendingAbility(unit)
            // A charge needs a clear way: the route leads to the target itself.
            val range = if (ability.params is ChargeParams) 0.0 else ability.range
            val distance = arrivalDistance(unit, target, range)
            route.goal.set(target.x, target.z, distance).inReach(unit, target, ability)
        }

        place != null -> route.goal.setTo(place, footingAt(unit, place))

        else -> return route.clear()
    }
    nav.pathsOf(unit.def).plan(route, unit.x, unit.z, unit.footing)
}

private fun pendingAbility(unit: UnitState): AbilityDef =
    unit.def.abilities[checkNotNull(unit.pendingAbility) { "unit ${unit.id} engages without ability" }]
