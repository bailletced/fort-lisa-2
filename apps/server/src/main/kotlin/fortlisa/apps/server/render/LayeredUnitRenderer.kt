package fortlisa.apps.server.render

import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef

/** The server's unit renderer: several renderers of the same units, one over the other, called in [layers] order. */
class LayeredUnitRenderer(private val layers: List<UnitRenderer>) : UnitRenderer {
    override fun spawn(unit: UnitView, def: UnitDef) = layers.forEach { it.spawn(unit, def) }

    override fun update(unit: UnitView) = layers.forEach { it.update(unit) }

    override fun onEvent(event: BattleEvent) = layers.forEach { it.onEvent(event) }

    override fun despawn(unitId: Int) = layers.forEach { it.despawn(unitId) }

    override fun clear() = layers.forEach(UnitRenderer::clear)
}
