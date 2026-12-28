package fortlisa.apps.server.render

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/** Fake renderer: records each call as a line, in call order. */
internal class RecordingRenderer : UnitRenderer {
    val calls = mutableListOf<String>()

    /** The last one shown, by unit id. */
    val animations = mutableMapOf<Int, String>()

    override fun spawn(unit: UnitView, def: UnitDef) {
        calls += "spawn ${unit.id} ${def.id}"
    }

    override fun update(unit: UnitView) {
        calls += "update ${unit.id}"
        animations[unit.id] = unit.animation
    }

    override fun onEvent(event: BattleEvent) {
        calls += "event $event"
    }

    override fun despawn(unitId: Int) {
        calls += "despawn $unitId"
    }

    override fun clear() {
        calls += "clear"
    }
}
