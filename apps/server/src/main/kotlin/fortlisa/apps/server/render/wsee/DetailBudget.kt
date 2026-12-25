package fortlisa.apps.server.render.wsee

/** The units that show their full model, at most [size] of them: the nearest to a viewer (ADR 0026). */
internal class DetailBudget(private val size: Int) {
    private val detailedIds = mutableSetOf<Int>()

    /** Whether the new unit [unitId] is detailed: as long as there is room, until the next choice. */
    fun claim(unitId: Int): Boolean = detailedIds.size < size && detailedIds.add(unitId)

    fun release(unitId: Int) {
        detailedIds.remove(unitId)
    }

    fun clear() = detailedIds.clear()

    /**
     * Chooses the detailed units again every [PERIOD] ticks. One unit in [PERIOD] takes its model at each tick: a
     * player who jumps to the other army changes a hundred of them, too many for one tick.
     */
    fun spend(serverTick: Int, shownUnits: Map<Int, ShownUnit>) {
        if (serverTick % PERIOD == 0) choose(shownUnits)
        for ((id, shownUnit) in shownUnits) {
            if ((serverTick - id) % PERIOD == 0) shownUnit.showDetailed(id in detailedIds)
        }
    }

    private fun choose(shownUnits: Map<Int, ShownUnit>) {
        val nearestFirst = shownUnits.map { (id, shownUnit) -> id to shownUnit.detailRank() }
            .sortedBy { (_, rank) -> rank }
        detailedIds.clear()
        nearestFirst.take(size).mapTo(detailedIds) { (id, _) -> id }
    }

    private companion object {
        const val PERIOD = 10
    }
}
