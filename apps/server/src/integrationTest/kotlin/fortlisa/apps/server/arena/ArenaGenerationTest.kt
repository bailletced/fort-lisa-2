package fortlisa.apps.server.arena

import fortlisa.apps.server.ServerHarness
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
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
    fun `walls, ladders and towers rise on the floor and water replaces it`(env: Env) {
        fun column(x: Int) = CellRect(minX = x, maxX = x, minZ = 3, maxZ = 3)
        val terrain = listOf(Terrain.WALL, Terrain.LADDER, Terrain.WATER, Terrain.TOWER).mapIndexed { index, terrain ->
            TerrainZone(terrain, column(3 + index))
        }
        val instance = env.createEmptyInstance()

        ArenaGenerator.generate(instance, arena(sizeX = 12, sizeZ = 10).copy(terrain = terrain))

        fun blocks(x: Int) = (62..67).map { instance.getBlock(x, it, 3).name() }
        val (floor, wall, ladder) = listOf("minecraft:grass_block", "minecraft:stone_bricks", "minecraft:ladder")
        assertEquals(listOf(floor, floor, floor, wall, wall, "minecraft:air"), blocks(3))
        assertEquals(listOf(floor, floor, floor, ladder, ladder, "minecraft:air"), blocks(4))
        val water = "minecraft:water"
        assertEquals(listOf(floor, water, water, "minecraft:air", "minecraft:air", "minecraft:air"), blocks(5))
        // 8 blocks higher than the walls: no unit flies as high.
        val tower = (65..75).map { instance.getBlock(6, it, 3).name() }
        assertEquals(List(10) { wall } + "minecraft:air", tower)
    }

    @Test
    fun `a ladder faces away from the wall it leans on`(env: Env) {
        fun zone(terrain: Terrain, x: Int, z: Int) = TerrainZone(terrain, CellRect(x, x, z, z))
        val instance = env.createEmptyInstance()
        val walls = mapOf("east" to (4 to 5), "west" to (6 to 5), "south" to (5 to 4), "north" to (5 to 6))
        for ((facing, wall) in walls) {
            val terrain = listOf(zone(Terrain.LADDER, 5, 5), zone(Terrain.WALL, wall.first, wall.second))

            ArenaGenerator.generate(instance, arena(sizeX = 12, sizeZ = 10).copy(terrain = terrain))

            assertEquals(facing, instance.getBlock(5, 65, 5).getProperty("facing"), "wall at $wall")
        }
    }

    @Test
    fun `a wall and its ladder rise to the height of the wall, higher or lower than the border`(env: Env) {
        for (height in listOf(1, 5)) {
            val wall = TerrainZone(Terrain.WALL, CellRect(minX = 5, maxX = 5, minZ = 5, maxZ = 5), height)
            val ladder = TerrainZone(Terrain.LADDER, CellRect(minX = 6, maxX = 6, minZ = 5, maxZ = 5))
            val instance = env.createEmptyInstance()
            ArenaGenerator.generate(instance, arena(sizeX = 12, sizeZ = 10).copy(terrain = listOf(wall, ladder)))

            assertEquals("minecraft:stone_bricks", instance.getBlock(5, 64 + height, 5).name())
            assertEquals("minecraft:ladder", instance.getBlock(6, 64 + height, 5).name())
            for (x in 5..6) assertEquals("minecraft:air", instance.getBlock(x, 65 + height, 5).name())
        }
    }

    @Test
    fun `clear puts air back over the whole arena`(env: Env) {
        val wall = TerrainZone(Terrain.WALL, CellRect(minX = 5, maxX = 5, minZ = 3, maxZ = 6))
        val tower = TerrainZone(Terrain.TOWER, CellRect(minX = 7, maxX = 7, minZ = 3, maxZ = 6))
        val pond = TerrainZone(Terrain.WATER, CellRect(minX = 9, maxX = 9, minZ = 3, maxZ = 6))
        val large = arena(sizeX = 24, sizeZ = 20, floorY = 10, borderHeight = 3)
            .copy(terrain = listOf(wall, tower, pond))
        val small = arena(sizeX = 12, sizeZ = 10, floorY = 12, borderHeight = 1)
        val instance = env.createEmptyInstance()
        ArenaGenerator.generate(instance, large)

        ArenaGenerator.clear(instance, large)
        ArenaGenerator.generate(instance, small)

        assertEquals(emptyList(), mismatches(instance, small, scanned = large)) // only air left of the large one
    }

    @Test
    fun `loading a scenario on another arena replaces the old arena's blocks in the server`(env: Env) {
        val harness = ServerHarness(env)
        harness.type("scenario load mixed-20v20") // flat-small, 64 × 40
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }

        harness.type("scenario load stress-100v100") // flat-large, 128 × 80
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } == 2 }

        val small = harness.contentCatalog.resolve("mixed-20v20").definition.arena
        val large = harness.contentCatalog.resolve("stress-100v100").definition.arena
        assertEquals(emptyList(), mismatches(harness.server.instance, large, scanned = small))
    }

    @Test
    fun `an unknown block id fails the check and the generation, naming the block`(env: Env) {
        val instance = env.createEmptyInstance()
        val arena = arena(sizeX = 12, sizeZ = 10).copy(floorBlock = "grass_blok")

        val checked = assertThrows<IllegalArgumentException> { ArenaGenerator.check(arena) }
        val generated = assertThrows<IllegalArgumentException> { ArenaGenerator.generate(instance, arena) }

        assertEquals("unknown block 'grass_blok' in arena 'test-arena'", checked.message)
        assertEquals(checked.message, generated.message)
    }

    /**
     * Every position whose block differs from [arena], scanned over the volume of [scanned] and of [arena], one block
     * beyond on each side, from the lower floor to one block above the higher border.
     */
    private fun mismatches(instance: Instance, arena: ArenaDef, scanned: ArenaDef = arena): List<String> {
        val maxX = maxOf(arena.sizeX, scanned.sizeX)
        val maxZ = maxOf(arena.sizeZ, scanned.sizeZ)
        val minY = minOf(arena.floorY, scanned.floorY) - 2 // the bed of the water
        val maxY = maxOf(arena.floorY + arena.borderHeight, scanned.floorY + scanned.towerHeight) + 1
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
