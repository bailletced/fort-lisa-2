package fortlisa.battle.domain.fixtures

import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.ArenaDef
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.Terrain
import fortlisa.battle.domain.def.TerrainZone
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.spatial.BruteForceSpatialQuery

/** An arena drawn in text and its grid (docs/test-strategy.md §Arènes ASCII). */
data class AsciiArena(val arena: ArenaDef) {
    /** Unlike the grid of a real arena, its outer ring is walkable. */
    val navigation = Navigation(arena.borderHeight, ::gridFor)

    /** For a unit that only walks. */
    val walkerGrid: NavGrid = gridFor(emptyMap())

    fun gridFor(crossings: Map<Terrain, Double>): NavGrid = NavGrid(
        arena.sizeX,
        arena.sizeZ,
        Array(arena.sizeX * arena.sizeZ) { index ->
            val terrain = arena.terrainAt(index % arena.sizeX, index / arena.sizeX)
            NavGrid.cellOf(terrain, arena, crossings)
        },
    )

    /**
     * A world in BATTLE at tick 0 holding [units] (sorted by id), for tests that run one system on it.
     * Its spatial query is the brute-force reference; the scenario has no army.
     */
    fun world(units: List<UnitState>, debug: Boolean = false): World {
        require(units.zipWithNext().all { (a, b) -> a.id < b.id }) { "units must be sorted by id" }
        val unitList = units.toMutableList()
        return World(
            definition = MatchDefinition(
                arena = arena,
                unitTypes = TestDefinitions.allUnits,
                scenario = ScenarioDef(
                    id = "ascii",
                    arenaId = arena.id,
                    seed = 0L,
                    maxTicks = 6000,
                    armies = mapOf(Team.RED to emptyList(), Team.BLUE to emptyList()),
                ),
            ),
            units = unitList,
            projectiles = ArrayList(),
            nav = navigation,
            spatial = BruteForceSpatialQuery(unitList),
            rng = Rng(0L),
            events = ArrayList(),
            debug = if (debug) RecordingDebugCollector() else null,
            tick = 0,
            phase = MatchPhase.BATTLE,
            battleStartTick = 0,
            result = null,
        )
    }
}

private val TERRAINS = mapOf(
    "." to Terrain.GROUND,
    "#" to Terrain.WALL,
    "~" to Terrain.WATER,
    "H" to Terrain.LADDER,
    "T" to Terrain.TOWER,
)

/**
 * Builds an [ArenaDef] from [text]: `.` ground, `#` wall, `~` water, `H` ladder, `T` tower; one line per z (0 at the
 * top), one token per x, separated by spaces. Blank lines and surrounding indentation are ignored. Both deploy zones
 * cover the whole arena, so units may start anywhere valid.
 */
fun asciiArena(text: String, floorY: Int = 64): AsciiArena {
    val rows = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+")) }
    require(rows.isNotEmpty()) { "empty arena" }
    val sizeX = rows.first().size
    val sizeZ = rows.size
    require(rows.all { it.size == sizeX }) { "every line needs $sizeX cells" }
    val zones = rows.flatMapIndexed { j, row ->
        row.mapIndexed { i, token ->
            val terrain = requireNotNull(TERRAINS[token]) { "unknown cell '$token': use one of ${TERRAINS.keys}" }
            TerrainZone(terrain, CellRect(minX = i, maxX = i, minZ = j, maxZ = j))
        }
    }
    val whole = CellRect(minX = 0, maxX = sizeX - 1, minZ = 0, maxZ = sizeZ - 1)
    return AsciiArena(
        ArenaDef(
            id = "ascii",
            sizeX = sizeX,
            sizeZ = sizeZ,
            floorY = floorY,
            floorBlock = "grass_block",
            borderBlock = "stone_bricks",
            borderHeight = 2,
            deployZones = mapOf(Team.RED to whole, Team.BLUE to whole),
            terrain = zones.filter { it.terrain != Terrain.GROUND },
        ),
    )
}
