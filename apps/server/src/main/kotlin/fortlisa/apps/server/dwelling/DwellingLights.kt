package fortlisa.apps.server.dwelling

import fortlisa.battle.domain.def.ArenaDef
import net.minestom.server.coordinate.BlockVec
import net.minestom.server.coordinate.Point
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import kotlin.math.hypot

/**
 * The light that the light of a dwelling sheds: around it while it moves, then, once set, in the whole room, wave after
 * wave from the hearth. Invisible blocks of light, only where there is air.
 */
internal class DwellingLights(private val instance: Instance, private val arena: ArenaDef) {
    private val placed = mutableSetOf<BlockVec>()
    private var moving: BlockVec? = null
    private var ticksSinceMove = 0
    private var unlit = emptyList<BlockVec>()
    private var wokenAt: Point? = null
    private var ticksAwake = 0

    /** A change of light is a relighting of its chunks: seldom enough for the client, often enough for the eye. */
    fun follow(position: Point) {
        ticksSinceMove++
        val next = position.asBlockVec().add(0, 1, 0)
        if (next == moving || (moving != null && ticksSinceMove < MOVE_TICKS)) return
        ticksSinceMove = 0
        // The new one first: who follows it is never in the dark.
        val before = moving
        if (light(next)) moving = next
        if (before != null && before != moving) darken(before)
    }

    fun wake(hearth: Point) {
        wokenAt = hearth
        val y = arena.floorY + LAMP_HEIGHT
        unlit = (LAMP_STEP / 2 until arena.sizeX step LAMP_STEP).flatMap { x ->
            (LAMP_STEP / 2 until arena.sizeZ step LAMP_STEP).map { z -> BlockVec(x, y, z) }
        }
    }

    fun tick() {
        val hearth = wokenAt ?: return
        ticksAwake++
        val (reached, left) = unlit.partition {
            hypot(it.x() - hearth.x(), it.z() - hearth.z()) <= ticksAwake * WAVE_SPEED
        }
        reached.forEach(::light)
        unlit = left
    }

    fun remove() = placed.toList().forEach(::darken)

    private fun light(at: BlockVec): Boolean {
        val isFree = instance.getBlock(at).air()
        if (isFree) {
            instance.setBlock(at, Block.LIGHT)
            placed += at
        }
        return isFree
    }

    /** A raised ruin may have taken its place. */
    private fun darken(at: BlockVec) {
        placed -= at
        if (instance.getBlock(at).compare(Block.LIGHT)) instance.setBlock(at, Block.AIR)
    }

    private companion object {
        const val MOVE_TICKS = 5

        // Blocks.
        const val LAMP_HEIGHT = 4

        /** Light loses 1 per block, along each axis: between four lamps, the floor still gets 8 of 15. */
        const val LAMP_STEP = 5

        /** Per tick: a room of 48 blocks is lit in under 2.5 seconds. */
        const val WAVE_SPEED = 1.0
    }
}
