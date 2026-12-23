package fortlisa.apps.server.render

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/** Write-only display of units (contracts.md C4). Only RenderDriver calls it. */
interface UnitRenderer {
    fun spawn(unit: UnitView, def: UnitDef)

    fun update(unit: UnitView)

    /** Plays the `hit` clip on Damaged. */
    fun onEvent(event: BattleEvent)

    fun despawn(unitId: Int)

    fun clear()
}
