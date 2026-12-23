package fortlisa.apps.server.render

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef

/**
 * The only caller of a [UnitRenderer] (contracts.md C4). It remembers which unit ids are shown, so that the renderer
 * only ever sees spawn → update… → despawn for each id.
 */
class RenderDriver(private val renderer: UnitRenderer) {
    private val shownIds = LinkedHashSet<Int>()
    private val presentIds = HashSet<Int>()
    private val vanishedIds = ArrayList<Int>()

    /** C4, in order: spawn the new units, forward each event, update every unit by id, despawn the vanished ids. */
    fun apply(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        for (unit in output.units) {
            if (shownIds.add(unit.id)) renderer.spawn(unit, unitTypes.getValue(unit.type))
        }
        for (event in output.events) renderer.onEvent(event)
        presentIds.clear()
        for (unit in output.units) {
            renderer.update(unit)
            presentIds.add(unit.id)
        }
        despawnVanished()
    }

    /** Forgets every shown id, then clears the renderer: the next [apply] spawns every unit again. */
    fun reset() {
        shownIds.clear()
        renderer.clear()
    }

    private fun despawnVanished() {
        if (shownIds.size == presentIds.size) return // every shown id is still present
        vanishedIds.clear()
        for (unitId in shownIds) {
            if (unitId !in presentIds) vanishedIds.add(unitId)
        }
        vanishedIds.sort()
        for (unitId in vanishedIds) {
            shownIds.remove(unitId)
            renderer.despawn(unitId)
        }
    }
}
