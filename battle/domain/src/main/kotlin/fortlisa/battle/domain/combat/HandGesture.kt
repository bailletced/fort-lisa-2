package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AtHand
import fortlisa.battle.domain.api.HandAction
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.distance
import fortlisa.battle.domain.nav.restingFootingAt
import fortlisa.battle.domain.tuning.Tuning

/** What the hands of a hero would do (engine.md §12), and [act], which does it. */
internal class HandGesture(val view: AtHand, val act: () -> Unit)

internal fun handGesture(action: HandAction, subject: String? = null, isReady: Boolean = true, act: () -> Unit) =
    HandGesture(AtHand(action, subject, isReady), act)

/** What lies at [place] is on the ground, or on top of the wall there. */
internal fun World.reaches(unit: UnitState, place: PlaceDef): Boolean {
    val elevation = nav.pathsOf(unit.def).grid.restingFootingAt(place.x, place.z).height
    return distance(unit.x, unit.z, place.x, place.z) <= Tuning.HAND_REACH &&
        EngineMath.abs(unit.elevation - elevation) <= Tuning.HAND_REACH
}
