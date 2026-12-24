package fortlisa.apps.server.render

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.BattleStarted
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.Died
import fortlisa.battle.domain.api.Frightened
import fortlisa.battle.domain.api.KnockedBack
import fortlisa.battle.domain.api.MatchEnded
import fortlisa.battle.domain.api.ProjectileExpired
import fortlisa.battle.domain.api.ProjectileLaunched
import fortlisa.battle.domain.api.Removed
import fortlisa.battle.domain.api.StateChanged
import fortlisa.battle.domain.api.UnitSpawned
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/**
 * The bodies of the units (ADR 0015 §Conséquences): a unit whose model was converted is shown by [wseeRenderer], any
 * other by [placeholderRenderer]. With `requireModels=true` the content loader has already refused a missing model,
 * so every unit goes to WSEE; with `requireModels=false` the units without a model fall back to placeholders.
 * LayeredUnitRenderer drives this composite like any renderer; it calls its two renderers in RenderDriver's order.
 */
class FallbackRenderer(
    private val wseeRenderer: UnitRenderer,
    private val placeholderRenderer: UnitRenderer,
    private val hasModel: (UnitDef) -> Boolean,
) : UnitRenderer {
    private val rendererOf = mutableMapOf<Int, UnitRenderer>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        val renderer = if (hasModel(def)) wseeRenderer else placeholderRenderer
        renderer.spawn(unit, def)
        rendererOf[unit.id] = renderer
    }

    override fun update(unit: UnitView) = rendererOf.getValue(unit.id).update(unit)

    /** An event about a unit goes to that unit's renderer (Damaged: its target, which plays `hit`); others to both. */
    override fun onEvent(event: BattleEvent) {
        val unitId = subjectOf(event)
        if (unitId != null) return rendererOf.getValue(unitId).onEvent(event)
        wseeRenderer.onEvent(event)
        placeholderRenderer.onEvent(event)
    }

    override fun despawn(unitId: Int) {
        checkNotNull(rendererOf.remove(unitId)) { "unit $unitId is not shown" }.despawn(unitId)
    }

    override fun clear() {
        rendererOf.clear()
        wseeRenderer.clear()
        placeholderRenderer.clear()
    }

    /** The unit an event is about, null for the events about the battle or a projectile. */
    private fun subjectOf(event: BattleEvent): Int? = when (event) {
        is UnitSpawned -> event.unitId
        is StateChanged -> event.unitId
        is AttackStarted -> event.unitId
        is Damaged -> event.targetId
        is KnockedBack -> event.unitId
        is Frightened -> event.unitId
        is Died -> event.unitId
        is Removed -> event.unitId
        is BattleStarted, is ProjectileLaunched, is ProjectileExpired, is MatchEnded -> null
    }
}
