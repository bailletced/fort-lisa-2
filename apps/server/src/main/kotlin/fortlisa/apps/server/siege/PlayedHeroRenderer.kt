package fortlisa.apps.server.siege

import fortlisa.apps.server.render.UnitRenderer
import fortlisa.apps.server.render.subjectId
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/** Leaves out the heroes that players of the server control: their own body shows them. A replay shows its heroes. */
class PlayedHeroRenderer(private val unitRenderer: UnitRenderer, private val siegeRoster: SiegeRoster) : UnitRenderer {
    private val hiddenIds = mutableSetOf<Int>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        if (siegeRoster.isPlayed(unit.type)) hiddenIds += unit.id else unitRenderer.spawn(unit, def)
    }

    override fun update(unit: UnitView) {
        if (unit.id !in hiddenIds) unitRenderer.update(unit)
    }

    override fun onEvent(event: BattleEvent) {
        if (event.subjectId !in hiddenIds) unitRenderer.onEvent(event)
    }

    override fun despawn(unitId: Int) {
        if (!hiddenIds.remove(unitId)) unitRenderer.despawn(unitId)
    }

    override fun clear() {
        hiddenIds.clear()
        unitRenderer.clear()
    }
}
