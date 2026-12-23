package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.Match
import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.StartBattle
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.core.WorldFactory
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.CellRect
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.ScenarioDef
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.fixtures.TestDefinitions

/** One unit to deploy. Units do not move before stream B lands: combat tests put them where the fight happens. */
data class Placement(val team: Team, val unit: String, val x: Double, val z: Double)

fun red(unit: String, x: Double, z: Double) = Placement(Team.RED, unit, x, z)

fun blue(unit: String, x: Double, z: Double) = Placement(Team.BLUE, unit, x, z)

/**
 * Combat test matches and worlds: flat-small with both deploy zones opened to the whole floor.
 * Ids follow engine.md §4: the red placements in the given order from 1, then the blue ones.
 */
object CombatWorlds {
    private val wholeFloor = CellRect(minX = 1, maxX = 62, minZ = 1, maxZ = 38)
    private val arena = TestDefinitions.flatSmall.copy(
        deployZones = mapOf(Team.RED to wholeFloor, Team.BLUE to wholeFloor),
    )

    fun definition(
        placements: List<Placement>,
        unitTypes: List<UnitDef> = TestDefinitions.allUnits,
        maxTicks: Int = 6000,
    ): MatchDefinition {
        fun army(team: Team) = placements.filter { it.team == team }
            .map { ArmyEntry(it.unit, atX = it.x, atZ = it.z, count = 1, rows = 1, spacing = 1.0) }
        return MatchDefinition(
            arena = arena,
            unitTypes = unitTypes.sortedBy { it.id },
            scenario = ScenarioDef(
                id = "combat",
                arenaId = arena.id,
                seed = 1L,
                maxTicks = maxTicks,
                armies = mapOf(Team.RED to army(Team.RED), Team.BLUE to army(Team.BLUE)),
            ),
        )
    }

    /** A match whose StartBattle is already submitted: its first step() is tick 0, in BATTLE. */
    fun match(
        vararg placements: Placement,
        unitTypes: List<UnitDef> = TestDefinitions.allUnits,
        debug: Boolean = false,
    ) = Match(definition(placements.toList(), unitTypes), seed = 1, debug = debug).apply { submit(StartBattle(0)) }

    /** A world in BATTLE at tick 0, as after phases 0 and 1 of tick 0; tests run one system on it. */
    fun world(
        vararg placements: Placement,
        unitTypes: List<UnitDef> = TestDefinitions.allUnits,
        debug: Boolean = false,
    ) = WorldFactory.create(definition(placements.toList(), unitTypes), seed = 1, debug = debug).apply {
        tick = 0
        phase = MatchPhase.BATTLE
        battleStartTick = 0
    }
}

/** Phase 0 of the next tick (engine.md §2): events cleared, tick + 1, stateTicks + 1. */
fun World.nextTick() {
    events.clear()
    tick += 1
    for (u in units) u.stateTicks += 1
}
