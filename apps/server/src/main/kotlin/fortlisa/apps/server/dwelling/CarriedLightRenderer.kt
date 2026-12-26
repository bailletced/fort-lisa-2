package fortlisa.apps.server.dwelling

import fortlisa.apps.server.render.UnitRenderer
import fortlisa.apps.server.render.subjectId
import fortlisa.apps.server.siege.SiegeRoster
import fortlisa.battle.domain.api.BattleEvent
import fortlisa.battle.domain.api.UnitView
import fortlisa.battle.domain.def.UnitDef
import kotlin.math.cos
import kotlin.math.sin

/**
 * The light of a dwelling, which the engine keeps at the centre of its bearer: shown before the chest of a companion,
 * and not at all when a player carries it, who has it in hand (HeroHands) and would see nothing else.
 */
internal class CarriedLightRenderer(private val unitRenderer: UnitRenderer, private val siegeRoster: SiegeRoster) :
    UnitRenderer {
    private var light: UnitDef? = null
    private var hiddenId: Int? = null
    private var bearerYaw = 0.0

    override fun spawn(unit: UnitView, def: UnitDef) {
        if (unit.type == siegeRoster.lightType) light = def
        unitRenderer.spawn(unit, def)
    }

    override fun update(unit: UnitView) {
        val dwelling = siegeRoster.dwelling
        if (unit.id == dwelling?.bearerId) bearerYaw = unit.yaw
        if (dwelling == null || unit.id != dwelling.lightId) return unitRenderer.update(unit)
        val isInHand = siegeRoster.heroPlayers.values.any {
            it.hero?.unitId != null &&
                it.hero?.unitId == dwelling.bearerId
        }
        if (isInHand) return hide(unit.id)
        val shown = if (dwelling.bearerId == null) unit else unit.beforeTheChest()
        if (hiddenId != null) {
            unitRenderer.spawn(
                shown,
                checkNotNull(light) { "the light was hidden before it spawned" },
            )
        }
        hiddenId = null
        unitRenderer.update(shown)
    }

    override fun onEvent(event: BattleEvent) {
        if (hiddenId == null || event.subjectId != hiddenId) unitRenderer.onEvent(event)
    }

    override fun despawn(unitId: Int) {
        if (unitId == hiddenId) hiddenId = null else unitRenderer.despawn(unitId)
    }

    override fun clear() {
        light = null
        hiddenId = null
        unitRenderer.clear()
    }

    private fun hide(unitId: Int) {
        if (hiddenId == null) unitRenderer.despawn(unitId)
        hiddenId = unitId
    }

    private fun UnitView.beforeTheChest(): UnitView =
        copy(x = x + cos(bearerYaw) * AHEAD, y = y + CHEST, z = z + sin(bearerYaw) * AHEAD)

    private companion object {
        // Blocks.
        const val AHEAD = 0.75
        const val CHEST = 0.5
    }
}
