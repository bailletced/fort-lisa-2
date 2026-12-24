package fortlisa.battle.domain.nav

/** A binary heap of cells by increasing cost, then by index: the order never depends on how cells were added. */
internal class CellQueue(capacity: Int) {
    private var cells = IntArray(capacity)
    private var costs = DoubleArray(capacity)
    private var size = 0

    fun clear() {
        size = 0
    }

    fun isEmpty(): Boolean = size == 0

    fun add(cell: Int, cost: Double) {
        if (size == cells.size) {
            cells = cells.copyOf(size * 2)
            costs = costs.copyOf(size * 2)
        }
        var at = size++
        while (at > 0) {
            val parent = (at - 1) / 2
            if (!comesBefore(cell, cost, parent)) break
            cells[at] = cells[parent]
            costs[at] = costs[parent]
            at = parent
        }
        cells[at] = cell
        costs[at] = cost
    }

    /** Removes the first cell and returns it. */
    fun poll(): Int {
        val first = cells[0]
        size -= 1
        val cell = cells[size]
        val cost = costs[size]
        var at = 0
        while (at * 2 + 1 < size) {
            var child = at * 2 + 1
            if (child + 1 < size && comesBefore(cells[child + 1], costs[child + 1], child)) child += 1
            if (comesBefore(cell, cost, child)) break
            cells[at] = cells[child]
            costs[at] = costs[child]
            at = child
        }
        cells[at] = cell
        costs[at] = cost
        return first
    }

    private fun comesBefore(cell: Int, cost: Double, at: Int): Boolean =
        cost < costs[at] || (cost == costs[at] && cell < cells[at])
}
