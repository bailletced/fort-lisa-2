package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.render.UnitRenderer
import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef

/**
 * Stand-in for stream F's RenderDriver until it merges (docs/roadmap.md §J1, row G): calls the renderer in the
 * order of contracts.md C4. Stream F's RenderDriverTest is the one that specifies this order.
 */
internal class SpikeRenderDriver(private val renderer: UnitRenderer, private val unitDefs: Map<String, UnitDef>) {
    private val shownIds = mutableSetOf<Int>()

    fun apply(output: TickOutput) {
        for (unit in output.units) {
            if (shownIds.add(unit.id)) renderer.spawn(unit, unitDefs.getValue(unit.type))
        }
        output.events.forEach(renderer::onEvent)
        output.units.forEach(renderer::update)
        val presentIds = output.units.map { it.id }.toSet()
        val vanishedIds = shownIds.filter { it !in presentIds }
        vanishedIds.forEach(renderer::despawn)
        shownIds.removeAll(vanishedIds.toSet())
    }

    fun reset() {
        shownIds.clear()
        renderer.clear()
    }
}
