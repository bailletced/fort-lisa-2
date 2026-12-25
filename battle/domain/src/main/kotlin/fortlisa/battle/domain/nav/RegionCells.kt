package fortlisa.battle.domain.nav

/**
 * Tells at once whether a region has a cell near a given one. When a river cuts the arena in two, every unit asks this
 * for every enemy: reading the cells one by one would take most of the tick.
 */
internal class RegionCells(private val regions: IntArray, private val sizeX: Int, private val sizeZ: Int) {
    /** By region, a summed-area table filled when first asked: at (i, j), its cells of lower i and lower j. */
    private val cellsBefore = arrayOfNulls<IntArray>(regions.size)
    private val width = sizeX + 1

    /** [region] has a cell at most [around] cells aside from (i, j), diagonals included. */
    fun isAnyAround(region: Int, i: Int, j: Int, around: Int): Boolean {
        val before = cellsBefore[region] ?: countCells(region).also { cellsBefore[region] = it }
        val fromI = (i - around).coerceIn(0, sizeX)
        val toI = (i + around + 1).coerceIn(0, sizeX)
        val fromRow = (j - around).coerceIn(0, sizeZ) * width
        val toRow = (j + around + 1).coerceIn(0, sizeZ) * width
        return before[toRow + toI] - before[toRow + fromI] - before[fromRow + toI] + before[fromRow + fromI] > 0
    }

    private fun countCells(region: Int): IntArray {
        val before = IntArray(width * (sizeZ + 1))
        for (j in 0 until sizeZ) {
            var inRow = 0
            for (i in 0 until sizeX) {
                if (regions[j * sizeX + i] == region) inRow += 1
                before[(j + 1) * width + i + 1] = before[j * width + i + 1] + inRow
            }
        }
        return before
    }
}
