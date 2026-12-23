package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block

/**
 * Places the blocks of an [ArenaDef] in an instance (ADR 0009: the ArenaDef is the only source of both the engine's
 * grid and the blocks shown). architecture.md §Serveur: the floor at `floorY` on `[0, sizeX) × [0, sizeZ)`, and the
 * border on the outer ring, from `floorY + 1` to `floorY + borderHeight`.
 */
object ArenaGenerator {
    /** Throws IllegalArgumentException for a block id Minecraft does not know (CLAUDE.md rule 7). */
    fun generate(instance: Instance, arena: ArenaDef) {
        val floor = blockOf(arena.floorBlock, arena)
        val border = blockOf(arena.borderBlock, arena)
        fill(instance, arena) { y, onRing ->
            when {
                y == arena.floorY -> floor
                onRing -> border
                else -> null
            }
        }
    }

    /** Puts air back wherever [generate] placed a block of this arena. */
    fun clear(instance: Instance, arena: ArenaDef) {
        fill(instance, arena) { y, onRing -> if (y == arena.floorY || onRing) Block.AIR else null }
    }

    private inline fun fill(instance: Instance, arena: ArenaDef, blockAt: (y: Int, onRing: Boolean) -> Block?) {
        for (x in 0 until arena.sizeX) {
            for (z in 0 until arena.sizeZ) {
                val onRing = x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1
                val top = if (onRing) arena.floorY + arena.borderHeight else arena.floorY
                for (y in arena.floorY..top) {
                    val block = blockAt(y, onRing) ?: continue
                    instance.setBlock(x, y, z, block)
                }
            }
        }
    }

    private fun blockOf(blockId: String, arena: ArenaDef): Block =
        requireNotNull(Block.fromKey(blockId)) { "unknown block '$blockId' in arena '${arena.id}'" }
}
