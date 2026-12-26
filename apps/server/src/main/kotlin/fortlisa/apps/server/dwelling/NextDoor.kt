package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.PlaceDef
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import kotlin.math.floor

/** The way out of a dwelling: the border beside the place `door` of its arena, which opens once the room is held. */
internal class NextDoor(private val instance: Instance, private val arena: ArenaDef) {
    private val taken = mutableMapOf<BlockVec, Block>()

    fun open() {
        val door = arena.places[PLACE] ?: return
        for (cell in cellsOf(door)) {
            taken[cell] = instance.getBlock(cell)
            instance.setBlock(cell, if (cell.blockY() == arena.floorY + HEIGHT) Block.LIGHT else Block.AIR)
        }
    }

    /** Puts back what was there. */
    fun close() {
        taken.forEach { (cell, block) -> instance.setBlock(cell, block) }
        taken.clear()
    }

    private fun cellsOf(door: PlaceDef): List<BlockVec> {
        val (x, z) = floor(door.x).toInt() to floor(door.z).toInt()
        val cells = (x - HALF_WIDTH..x + HALF_WIDTH).flatMap { i ->
            (z - HALF_WIDTH..z + HALF_WIDTH).map { j -> i to j }
        }
        return cells.filter { (i, j) -> isOnBorder(i, j) }
            .flatMap { (i, j) -> (1..HEIGHT).map { BlockVec(i, arena.floorY + it, j) } }
    }

    private fun isOnBorder(x: Int, z: Int): Boolean {
        val isInside = x in 0 until arena.sizeX && z in 0 until arena.sizeZ
        return isInside && (x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1)
    }

    private companion object {
        const val PLACE = "door"

        // Blocks.
        const val HALF_WIDTH = 1
        const val HEIGHT = 4
    }
}
