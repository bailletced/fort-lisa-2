package fortlisa.apps.server.render

import fortlisa.battle.domain.api.TickOutput
import fortlisa.battle.domain.def.UnitDef

/**
 * The only caller of a [UnitRenderer] (contracts.md C4): for each id the renderer sees spawn, then updates, then one
 * despawn. TickOutput.units is sorted by id (C1), so the ids shown at the previous tick, kept sorted, are merged with
 * the new ones in one pass, in id order, without a set of boxed ids. The renderers' own maps by id still box, which
 * is negligible next to their entity updates.
 */
class RenderDriver(private val renderer: UnitRenderer) {
    private var shownIds = IntArray(INITIAL_CAPACITY)
    private var shownCount = 0
    private var nextShownIds = IntArray(INITIAL_CAPACITY)
    private var vanishedIds = IntArray(INITIAL_CAPACITY)

    /** C4, in order: spawn the new units, forward each event, update every unit by id, despawn the vanished ids. */
    fun apply(output: TickOutput, unitTypes: Map<String, UnitDef>) {
        val units = output.units
        if (nextShownIds.size < units.size) nextShownIds = IntArray(units.size)
        if (vanishedIds.size < shownCount) vanishedIds = IntArray(shownCount)
        var vanishedCount = 0
        var shown = 0
        for (i in units.indices) {
            val unit = units[i]
            while (shown < shownCount && shownIds[shown] < unit.id) vanishedIds[vanishedCount++] = shownIds[shown++]
            if (shown < shownCount && shownIds[shown] == unit.id) {
                shown++
            } else {
                renderer.spawn(unit, unitTypes.getValue(unit.type))
            }
            nextShownIds[i] = unit.id
        }
        while (shown < shownCount) vanishedIds[vanishedCount++] = shownIds[shown++]
        for (i in output.events.indices) renderer.onEvent(output.events[i])
        for (i in units.indices) renderer.update(units[i])
        for (i in 0 until vanishedCount) renderer.despawn(vanishedIds[i])
        nextShownIds = shownIds.also { shownIds = nextShownIds }
        shownCount = units.size
    }

    /** Forgets every shown id, then clears the renderer: the next [apply] spawns every unit again. */
    fun reset() {
        shownCount = 0
        renderer.clear()
    }

    private companion object {
        const val INITIAL_CAPACITY = 256
    }
}
