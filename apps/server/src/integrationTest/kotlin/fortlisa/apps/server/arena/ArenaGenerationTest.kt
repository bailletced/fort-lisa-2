package fortlisa.apps.server.arena

import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.infra.content.YamlContentCatalog
import net.minestom.server.instance.Instance
import net.minestom.server.instance.block.Block
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.nio.file.Path
import kotlin.test.assertEquals

/** ADR 0009 and architecture.md §Serveur: the instance blocks come from the ArenaDef, and from nothing else. */
@EnvTest
internal class ArenaGenerationTest {
    @Test
    fun `the floor covers the arena and the border rises on its outer ring`(env: Env) {
        val arena = YamlContentCatalog(Path.of("data")).resolve("mixed-20v20").definition.arena // flat-small
        val instance = env.createEmptyInstance()

        ArenaGenerator.generate(instance, arena)

        assertEquals(emptyList(), mismatches(instance, arena))
    }

    @Test
    fun `generating another arena first removes the blocks of the previous one`(env: Env) {
        val large = arena(sizeX = 24, sizeZ = 20, floorY = 10, borderHeight = 3)
        val small = arena(sizeX = 12, sizeZ = 10, floorY = 12, borderHeight = 1)
        val instance = env.createEmptyInstance()
        ArenaGenerator.generate(instance, large)

        ArenaGenerator.clear(instance, large)
        ArenaGenerator.generate(instance, small)

        assertEquals(emptyList(), mismatches(instance, small, scanned = large)) // only air left of the large one
    }

    @Test
    fun `an unknown block id fails, naming the block`(env: Env) {
        val instance = env.createEmptyInstance()

        val error = assertThrows<IllegalArgumentException> {
            ArenaGenerator.generate(instance, arena(sizeX = 12, sizeZ = 10).copy(floorBlock = "grass_blok"))
        }

        assertEquals("unknown block 'grass_blok' in arena 'test-arena'", error.message)
    }

    /**
     * Every position whose block differs from [arena], scanned over the volume of [scanned] and of [arena], one block
     * beyond on each side, from the lower floor to one block above the higher border.
     */
    private fun mismatches(instance: Instance, arena: ArenaDef, scanned: ArenaDef = arena): List<String> {
        val maxX = maxOf(arena.sizeX, scanned.sizeX)
        val maxZ = maxOf(arena.sizeZ, scanned.sizeZ)
        val minY = minOf(arena.floorY, scanned.floorY)
        val maxY = maxOf(arena.floorY + arena.borderHeight, scanned.floorY + scanned.borderHeight) + 1
        for (chunkX in Math.floorDiv(-1, CHUNK_SIZE)..maxX / CHUNK_SIZE) {
            for (chunkZ in Math.floorDiv(-1, CHUNK_SIZE)..maxZ / CHUNK_SIZE) {
                instance.loadChunk(chunkX, chunkZ).join() // reading an unloaded chunk fails
            }
        }
        val found = mutableListOf<String>()
        for (x in -1..maxX) {
            for (z in -1..maxZ) {
                for (y in minY..maxY) {
                    val expected = expectedBlock(arena, x, y, z)
                    val actual = instance.getBlock(x, y, z)
                    if (actual.compare(expected)) continue
                    found += "($x, $y, $z): ${actual.name()} instead of ${expected.name()}"
                }
            }
        }
        return found
    }

    /** The floor inside the arena, the border on its outer ring, air everywhere else. */
    private fun expectedBlock(arena: ArenaDef, x: Int, y: Int, z: Int): Block {
        val inside = x in 0 until arena.sizeX && z in 0 until arena.sizeZ
        val onRing = inside && (x == 0 || z == 0 || x == arena.sizeX - 1 || z == arena.sizeZ - 1)
        return when {
            inside && y == arena.floorY -> checkNotNull(Block.fromKey(arena.floorBlock))

            onRing && y in arena.floorY + 1..arena.floorY + arena.borderHeight ->
                checkNotNull(Block.fromKey(arena.borderBlock))

            else -> Block.AIR
        }
    }

    private fun arena(sizeX: Int, sizeZ: Int, floorY: Int = 64, borderHeight: Int = 2) = ArenaDef(
        id = "test-arena",
        sizeX = sizeX,
        sizeZ = sizeZ,
        floorY = floorY,
        floorBlock = "grass_block",
        borderBlock = "stone_bricks",
        borderHeight = borderHeight,
        deployZones = emptyMap(),
    )

    private companion object {
        const val CHUNK_SIZE = 16
    }
}
