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
import fortlisa.battle.domain.nav.NavCell
import fortlisa.battle.domain.nav.NavGrid
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.spatial.BruteForceSpatialQuery
import kotlin.math.sqrt

/** An arena drawn in text and its grid (docs/test-strategy.md §Arènes ASCII). */
data class AsciiArena(val arena: ArenaDef, val nav: NavGrid) {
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
            nav = nav,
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

/**
 * Builds an [ArenaDef] and its [NavGrid] from [text]: `.` walkable, `#` not walkable; one line per z (0 at the
 * top), one token per x, separated by spaces. Blank lines and surrounding indentation are ignored. Both deploy
 * zones cover the whole arena, so units may start anywhere valid. Each cell's clearance is the exact distance
 * from its centre to the nearest non-walkable square, squares beyond the grid included (engine.md §8, "Grille").
 */
fun asciiArena(text: String, floorY: Int = 64): AsciiArena {
    val rows = text.lines().map { it.trim() }.filter { it.isNotEmpty() }.map { it.split(Regex("\\s+")) }
    require(rows.isNotEmpty()) { "empty arena" }
    val sizeX = rows.first().size
    val sizeZ = rows.size
    require(rows.all { it.size == sizeX }) { "every line needs $sizeX cells" }
    val walkable = BooleanArray(sizeX * sizeZ) { index ->
        when (val token = rows[index / sizeX][index % sizeX]) {
            "." -> true
            "#" -> false
            else -> throw IllegalArgumentException("unknown cell '$token': use '.' or '#'")
        }
    }
    val cells = Array(sizeX * sizeZ) { index ->
        val i = index % sizeX
        val j = index / sizeX
        val clearance = if (walkable[index]) clearance(i, j, sizeX, sizeZ, walkable) else 0.0
        NavCell(walkable = walkable[index], floorY = floorY.toDouble(), cost = 10, clearance = clearance)
    }
    val whole = CellRect(minX = 0, maxX = sizeX - 1, minZ = 0, maxZ = sizeZ - 1)
    val arena = ArenaDef(
        id = "ascii",
        sizeX = sizeX,
        sizeZ = sizeZ,
        floorY = floorY,
        floorBlock = "grass_block",
        borderBlock = "stone_bricks",
        borderHeight = 2,
        deployZones = mapOf(Team.RED to whole, Team.BLUE to whole),
    )
    return AsciiArena(arena, NavGrid(sizeX, sizeZ, cells))
}

private fun clearance(i: Int, j: Int, sizeX: Int, sizeZ: Int, walkable: BooleanArray): Double {
    val cx = i + 0.5
    val cz = j + 0.5
    // The squares just beyond each side of the grid.
    var best = minOf(cx, sizeX - cx, cz, sizeZ - cz)
    for (index in walkable.indices) {
        if (walkable[index]) continue
        val dx = maxOf(index % sizeX - cx, cx - (index % sizeX + 1), 0.0)
        val dz = maxOf(index / sizeX - cz, cz - (index / sizeX + 1), 0.0)
        best = minOf(best, sqrt(dx * dx + dz * dz))
    }
    return best
}
