package fortlisa.apps.server.render

import fortlisa.apps.server.render.wsee.WseeRenderer
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import net.minestom.server.entity.Player

/**
 * The server's renderer (ADR 0015 §Conséquences): a unit whose model was converted by WseeModelPack is shown by
 * [wsee], any other by [placeholder]. With `requireModels=true` the content loader has already refused a missing
 * model, so every unit goes to WSEE; with `requireModels=false` the units without a model fall back to placeholders.
 */
class FallbackRenderer(
    private val wsee: WseeRenderer,
    private val placeholder: PlaceholderRenderer,
    private val hasModel: (UnitDef) -> Boolean,
) : UnitRenderer {
    private val rendererOf = mutableMapOf<Int, UnitRenderer>()

    /** WSEE bones are not auto-viewable: each player who must see them is registered (placeholders are). */
    fun addViewer(player: Player) = wsee.addViewer(player)

    fun removeViewer(player: Player) = wsee.removeViewer(player)

    override fun spawn(unit: UnitView, def: UnitDef) {
        val renderer = if (hasModel(def)) wsee else placeholder
        renderer.spawn(unit, def)
        rendererOf[unit.id] = renderer
    }

    override fun update(unit: UnitView) = rendererOf.getValue(unit.id).update(unit)

    /** `hit` plays on Damaged, on the target's renderer; WSEE refuses a Damaged for a unit it does not show. */
    override fun onEvent(event: BattleEvent) {
        if (event is Damaged) rendererOf.getValue(event.targetId).onEvent(event)
    }

    override fun despawn(unitId: Int) {
        checkNotNull(rendererOf.remove(unitId)) { "unit $unitId is not shown" }.despawn(unitId)
    }

    override fun clear() {
        rendererOf.clear()
        wsee.clear()
        placeholder.clear()
    }
}
