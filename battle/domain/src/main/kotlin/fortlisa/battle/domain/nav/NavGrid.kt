package fortlisa.battle.domain.nav

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/**
 * [cost]: tenths, per block; the ground costs 10. [floorY]: a unit there has its feet one block above, at the foot of
 * the ladder if it is one.
 */
data class NavCell(
    val walkable: Boolean,
    val floorY: Double,
    val cost: Int,
    val footing: Footing = Footing.GROUND,
    /** Whoever is there swims. */
    val isDeep: Boolean = false,
) {
    /** 1 on the ground. */
    val costPerBlock: Double get() = cost / COST_UNIT

    private companion object {
        const val COST_UNIT = 10.0
    }
}

/**
 * The arena as the units that cross the same terrains see it (engine.md §8, "Grille"). Cell (i, j) covers
 * [i, i+1) × [j, j+1); index = j * sizeX + i (engine.md §1).
 */
class NavGrid(val sizeX: Int, val sizeZ: Int, cells: Array<NavCell>) {
    private val cells: Array<NavCell> = cells.copyOf()

    init {
        require(cells.size == sizeX * sizeZ) { "expected ${sizeX * sizeZ} cells, got ${cells.size}" }
    }

    /**
     * Distance from the centre of each cell to the nearest square closed to who stands there, those beyond the grid
     * included: never overestimated, and exact up to MAX_CLEARANCE.
     */
    private val clearances = DoubleArray(sizeX * sizeZ) { index -> clearance(index % sizeX, index / sizeX) }

    fun cell(i: Int, j: Int): NavCell {
        require(i in 0 until sizeX && j in 0 until sizeZ) { "cell ($i, $j) outside the ${sizeX}x$sizeZ grid" }
        return cells[j * sizeX + i]
    }

    /**
     * engine.md §1, "Position valide": the centre's cell is open to a unit on [footing], and the distance from the
     * centre to every square that is not is ≥ radius. Outside the grid, everything is closed.
     *
     * Fast path: a point of the cell is at most half a diagonal from its centre, so every blocked square is at
     * least `clearance − HALF_DIAGONAL_BOUND` away (triangle inequality). On a ladder cell the clearance is that of
     * LADDER, the footing that fits the fewest cells: it holds for the others too.
     */
    fun isValid(x: Double, z: Double, radius: Double, footing: Footing = footingAt(x, z)): Boolean {
        val i = EngineMath.floor(x).toInt()
        val j = EngineMath.floor(z).toInt()
        return when {
            !isOpen(i, j, footing) -> false
            radius + HALF_DIAGONAL_BOUND <= clearances[j * sizeX + i] -> true
            else -> !blockedWithin(x, z, radius, footing)
        }
    }

    /** What a block costs at (x, z), 1 on the ground. The position must be in the grid. */
    fun costAt(x: Double, z: Double): Double = cellAt(x, z).costPerBlock

    /** What the cell of (x, z) offers. Outside the grid, the ground: nothing is open there. */
    fun footingAt(x: Double, z: Double): Footing {
        val isInside = x >= 0.0 && z >= 0.0 && x < sizeX && z < sizeZ
        return if (isInside) cellAt(x, z).footing else Footing.GROUND
    }

    /** The position must be in the grid. */
    fun cellAt(x: Double, z: Double): NavCell = cells[EngineMath.floor(z).toInt() * sizeX + EngineMath.floor(x).toInt()]

    /**
     * The walkable cells form a full rectangle, all on the ground and at its cost: every straight line between two
     * valid positions is valid, and no other way is cheaper. The other cells are as high, so that nobody stands on a
     * wall or in the water, out of reach.
     */
    fun isOpenGround(): Boolean {
        val walkable = cells.indices.filter { cells[it].walkable }
        if (walkable.isEmpty()) return true
        val isFlat = cells.all { it.floorY == cells[0].floorY }
        val width = walkable.maxOf { it % sizeX } - walkable.minOf { it % sizeX } + 1
        val depth = walkable.last() / sizeX - walkable.first() / sizeX + 1
        return walkable.size == width * depth && walkable.all { cells[it].isPlainGround() } && isFlat
    }

    /** Only squares that intersect the bounding box of the disc can be closer than radius. */
    private fun blockedWithin(x: Double, z: Double, radius: Double, footing: Footing): Boolean {
        for (j in EngineMath.floor(z - radius).toInt()..EngineMath.floor(z + radius).toInt()) {
            for (i in EngineMath.floor(x - radius).toInt()..EngineMath.floor(x + radius).toInt()) {
                if (!isOpen(i, j, footing) && distanceToSquare(x, z, i, j) < radius) return true
            }
        }
        return false
    }

    private fun isOpen(i: Int, j: Int, footing: Footing): Boolean {
        if (i !in 0 until sizeX || j !in 0 until sizeZ) return false
        val cell = cells[j * sizeX + i]
        return cell.walkable && footing.fits(cell.footing)
    }

    private fun NavCell.isPlainGround(): Boolean = cost == DEFAULT_COST && footing == Footing.GROUND

    /**
     * Distance from the centre of (i, j) to the nearest square closed to who stands there, at most MAX_CLEARANCE. Only
     * the squares that close are read: reading every blocked one would cost cells × blocked cells, too much on a large
     * arena.
     */
    private fun clearance(i: Int, j: Int): Double {
        val footing = cells[j * sizeX + i].footing
        if (!isOpen(i, j, footing)) return 0.0
        var nearest = MAX_CLEARANCE
        for (blockedJ in j - CLEARANCE_CELLS..j + CLEARANCE_CELLS) {
            for (blockedI in i - CLEARANCE_CELLS..i + CLEARANCE_CELLS) {
                if (isOpen(blockedI, blockedJ, footing)) continue
                nearest = EngineMath.min(nearest, distanceToSquare(i + CENTRE, j + CENTRE, blockedI, blockedJ))
            }
        }
        return nearest
    }

    private fun distanceToSquare(x: Double, z: Double, i: Int, j: Int): Double {
        val dx = EngineMath.max(EngineMath.max(i - x, x - (i + 1)), 0.0)
        val dz = EngineMath.max(EngineMath.max(j - z, z - (j + 1)), 0.0)
        return EngineMath.sqrt(dx * dx + dz * dz)
    }

    companion object {
        private const val DEFAULT_COST = 10
        private const val CENTRE = 0.5
        private const val ROUND_HALF = 0.5

        /** Cells read on each side of a cell: enough for the fast path to serve the largest radius, 3 blocks. */
        private const val CLEARANCE_CELLS = 4

        /** From the centre of a cell to the nearest square not read. */
        private const val MAX_CLEARANCE = CLEARANCE_CELLS + CENTRE

        /**
         * Half a cell diagonal, √0.5 = 0.70710678…, rounded up: the 9e-5 margin dwarfs any rounding error, so the fast
         * path of isValid answers exactly as the square-by-square scan would.
         */
        private const val HALF_DIAGONAL_BOUND = 0.7072

        /**
         * engine.md §8, "Grille": the outer ring, closed like a tower so that no unit flies out, and the terrains
         * missing from [crossings] are not walkable; the others cost what [crossings] says. Whoever climbs a ladder
         * also walks on top of the walls.
         */
        fun of(arena: ArenaDef, crossings: Map<Terrain, Double> = emptyMap()): NavGrid {
            val sizeX = arena.sizeX
            val sizeZ = arena.sizeZ
            val cells = Array(sizeX * sizeZ) { index ->
                val i = index % sizeX
                val j = index / sizeX
                val ring = i == 0 || j == 0 || i == sizeX - 1 || j == sizeZ - 1
                if (ring) cellOf(Terrain.TOWER, 0, arena, crossings) else cellOf(arena, i, j, crossings)
            }
            return NavGrid(sizeX, sizeZ, cells)
        }

        fun cellOf(arena: ArenaDef, i: Int, j: Int, crossings: Map<Terrain, Double>): NavCell =
            cellOf(arena.terrainAt(i, j), arena.wallHeightAt(i, j), arena, crossings)

        private fun cellOf(
            terrain: Terrain,
            wallHeight: Int,
            arena: ArenaDef,
            crossings: Map<Terrain, Double>,
        ): NavCell {
            // Who crosses the walls flies: for it, nothing is high.
            val flies = Terrain.WALL in crossings
            val footing = when {
                flies -> Footing.GROUND
                terrain == Terrain.LADDER -> Footing.ladder(wallHeight.toDouble())
                terrain == Terrain.WALL -> Footing.top(wallHeight.toDouble())
                else -> Footing.GROUND
            }
            val isDeep = terrain == Terrain.WATER && !flies
            val height = when {
                footing.isTop -> footing.height
                isDeep -> -Tuning.SWIM_DEPTH
                else -> 0.0
            }
            val isFree = terrain == Terrain.GROUND || (footing.isTop && Terrain.LADDER in crossings)
            val cost = if (isFree) 1.0 else crossings[terrain]
            return NavCell(
                walkable = cost != null,
                floorY = arena.floorY + height,
                // Not walkable: the cost of the ground, so that a body touching a wall costs no more.
                cost = if (cost == null) DEFAULT_COST else EngineMath.floor(cost * DEFAULT_COST + ROUND_HALF).toInt(),
                footing = footing,
                isDeep = isDeep,
            )
        }
    }
}
