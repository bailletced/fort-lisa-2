package fortlisa.apps.server.dwelling

import fortlisa.apps.server.siege.DwellingWords
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.DwellingDef
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.server.item.Material
import kotlin.math.abs
import kotlin.math.floor

/**
 * The way out of a dwelling: the border beside the place `door` of its arena, which opens once the room is held onto a
 * small lit chamber, closed on every side, so that nobody walks into the void.
 */
internal class NextDoor(private val instance: Instance, private val arena: ArenaDef) {
    private var sign: Sight? = null
    private val replaced = mutableMapOf<BlockVec, Block>()

    fun open() {
        val door = checkNotNull(arena.places[DwellingDef.DOOR]) { "DwellingsAreCompleteRule checked the door" }
        sign = Sight.seenFromAfar(instance, arena.standingAt(door), Material.LANTERN, DwellingWords.NEXT_DOOR)
        val stone = checkNotNull(Block.fromKey(arena.borderBlock)) { "ArenaGenerator checked ${arena.borderBlock}" }
        val (x, z) = floor(door.x).toInt() to floor(door.z).toInt()
        val out = outwards(x, z)
        // From the border, 0 deep, to the back of the chamber.
        for (depth in 0..DEPTH) {
            for (side in -HALF_WIDTH..HALF_WIDTH) {
                for (y in 0..HEIGHT) {
                    val isShell = abs(side) == HALF_WIDTH || depth == DEPTH || y == 0 || y == HEIGHT
                    val at = BlockVec(out.x(side, depth), arena.floorY + y, out.z(side, depth))
                    place(at, if (isShell) stone else inside(side, y))
                }
            }
        }
    }

    /** Puts back what was there. */
    fun close() {
        sign?.remove()
        sign = null
        replaced.forEach { (at, block) -> instance.setBlock(at, block) }
        replaced.clear()
    }

    private fun place(at: BlockVec, block: Block) {
        if (!instance.isChunkLoaded(at)) instance.loadChunk(at).join()
        replaced[at] = instance.getBlock(at)
        instance.setBlock(at, block)
    }

    private fun inside(side: Int, y: Int): Block = if (side == 0 && y == HEIGHT - 1) Block.LIGHT else Block.AIR

    /** From the border nearest to the cell (x, z). */
    private fun outwards(x: Int, z: Int): Way {
        val ways = listOf(
            x to Way(0, z, outX = -1, outZ = 0),
            arena.sizeX - 1 - x to Way(arena.sizeX - 1, z, outX = 1, outZ = 0),
            z to Way(x, 0, outX = 0, outZ = -1),
            arena.sizeZ - 1 - z to Way(x, arena.sizeZ - 1, outX = 0, outZ = 1),
        )
        return ways.minBy { (distance, _) -> distance }.second
    }

    /** From the border cell (x, z), towards the outside. */
    private class Way(private val x: Int, private val z: Int, private val outX: Int, private val outZ: Int) {
        fun x(side: Int, depth: Int): Int = x + outX * depth + outZ * side

        fun z(side: Int, depth: Int): Int = z + outZ * depth + outX * side
    }

    private companion object {
        // Blocks, shell included.
        const val HALF_WIDTH = 2
        const val HEIGHT = 5
        const val DEPTH = 5
    }
}
