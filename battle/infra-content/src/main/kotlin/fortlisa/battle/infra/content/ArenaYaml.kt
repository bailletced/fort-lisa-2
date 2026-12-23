package fortlisa.battle.infra.content

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect

/** `data/arenas/<id>.yaml` → [ArenaDef] (data-formats.md §Arène). */
internal object ArenaYaml {
    val ID = Regex("[a-z0-9-]+")

    /** Minecraft block ids are written without the `minecraft:` namespace. */
    private val BLOCK = Regex("[a-z0-9_]+")
    private const val BLOCK_TEXT = "a block id without namespace ([a-z0-9_]+)"
    private const val MIN_SIZE = 8.0
    private const val MAX_SIZE = 512.0
    private const val MIN_FLOOR_Y = -64.0
    private const val MAX_FLOOR_Y = 300.0
    private const val DEFAULT_BORDER_HEIGHT = 2
    private const val MAX_BORDER_HEIGHT = 10.0

    fun read(fields: YamlFields): ArenaDef {
        fields.allowOnly(listOf("id", "size", "floorY", "floorBlock", "border", "deployZones"))
        val id = fields.required("id").string(ID)
        val size = fields.required("size").fields()
        size.allowOnly(listOf("x", "z"))
        val sizeX = size.required("x").int(Bound.between(MIN_SIZE, MAX_SIZE))
        val sizeZ = size.required("z").int(Bound.between(MIN_SIZE, MAX_SIZE))
        val floorY = fields.required("floorY").int(Bound.between(MIN_FLOOR_Y, MAX_FLOOR_Y))
        val floorBlock = fields.required("floorBlock").string(BLOCK, BLOCK_TEXT)
        val border = fields.required("border").fields()
        border.allowOnly(listOf("block", "height"))
        val borderBlock = border.required("block").string(BLOCK, BLOCK_TEXT)
        val borderHeight =
            border.optional("height")?.int(Bound.between(1.0, MAX_BORDER_HEIGHT)) ?: DEFAULT_BORDER_HEIGHT
        val zones = fields.required("deployZones").fields()
        zones.allowOnly(Team.entries.map { it.name.lowercase() })
        val red = readZone(zones.required("red").fields(), sizeX, sizeZ)
        val blue = readZone(zones.required("blue").fields(), sizeX, sizeZ)
        if (overlap(red, blue)) fields.fail(fields.keyPath("deployZones"), "the red and blue zones overlap")
        return ArenaDef(
            id = id,
            sizeX = sizeX,
            sizeZ = sizeZ,
            floorY = floorY,
            floorBlock = floorBlock,
            borderBlock = borderBlock,
            borderHeight = borderHeight,
            deployZones = mapOf(Team.RED to red, Team.BLUE to blue),
        )
    }

    /** `1 ≤ min ≤ max ≤ size − 2`: the zone stays off the border ring. */
    private fun readZone(zone: YamlFields, sizeX: Int, sizeZ: Int): CellRect {
        zone.allowOnly(listOf("minX", "maxX", "minZ", "maxZ"))
        val maxCellX = (sizeX - 2).toDouble()
        val maxCellZ = (sizeZ - 2).toDouble()
        val minX = zone.required("minX").int(Bound.between(1.0, maxCellX))
        val maxX = zone.required("maxX").int(Bound.between(minX.toDouble(), maxCellX))
        val minZ = zone.required("minZ").int(Bound.between(1.0, maxCellZ))
        val maxZ = zone.required("maxZ").int(Bound.between(minZ.toDouble(), maxCellZ))
        return CellRect(minX = minX, maxX = maxX, minZ = minZ, maxZ = maxZ)
    }

    /** Bounds are inclusive cells. */
    private fun overlap(a: CellRect, b: CellRect): Boolean {
        val acrossX = a.minX <= b.maxX && b.minX <= a.maxX
        val acrossZ = a.minZ <= b.maxZ && b.minZ <= a.maxZ
        return acrossX && acrossZ
    }
}
