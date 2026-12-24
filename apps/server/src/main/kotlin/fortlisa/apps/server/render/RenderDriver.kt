package fortlisa.apps.server.render

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef

/**
 * The only caller of a [UnitRenderer] (contracts.md C4). For each TickOutput, in order: spawn the new units, forward
 * each event, update every unit by id, despawn the ids gone from the output. Each id is spawned once, then despawned
 * once; [reset] forgets them all.
 */
class RenderDriver(private val renderer: UnitRenderer) {
    private val shownIds = mutableSetOf<Int>()

    fun apply(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        for (unit in output.units) {
            if (shownIds.add(unit.id)) renderer.spawn(unit, unitTypes.getValue(unit.type))
        }
        output.events.forEach(renderer::onEvent)
        output.units.forEach(renderer::update)
        val presentIds = output.units.mapTo(HashSet()) { it.id }
        val vanishedIds = shownIds.filter { it !in presentIds }.sorted()
        vanishedIds.forEach(renderer::despawn)
        shownIds.removeAll(vanishedIds.toSet())
    }

    /** Forgets every shown id, then clears the renderer: the next [apply] spawns every unit again. */
    fun reset() {
        shownIds.clear()
        renderer.clear()
    }
}
