package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.nav.Footing
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.rule.MatchDefinitionRules
import fortlisa.battle.domain.spatial.BruteForceSpatialQuery
import fortlisa.battle.domain.spatial.Formation

/** Used by Match, and by tests that draw their own grid. Applies engine.md §4, validation included. */
object WorldFactory {
    fun create(
        definition: MatchDefinition,
        seed: Long,
        debug: Boolean,
        nav: Navigation = Navigation.of(definition.arena),
    ): World {
        MatchDefinitionRules.checkAll(definition, nav)
        val unitDefs = definition.unitTypes.associateBy { it.id }
        val units = ArrayList<UnitState>()
        var nextId = 1
        for (team in Team.entries) { // red first, then blue (engine.md §4)
            val yaw = if (team == Team.RED) 0.0 else EngineMath.PI
            for (entry in definition.scenario.armies[team].orEmpty()) {
                val def = unitDefs.getValue(entry.unit)
                val destination = def.behaviors.filterIsInstance<BehaviorDef.Advance>().firstOrNull()
                    ?.let { Place.find(definition.arena, it.to, team) }
                for ((posX, posZ) in Formation.positions(entry, team)) {
                    units += UnitState(nextId++, team, def, destination).apply {
                        x = posX
                        z = posZ
                        val paths = nav.pathsOf(def)
                        footing = paths.grid.footingAt(posX, posZ).takeIf { it != Footing.LADDER } ?: Footing.GROUND
                        elevation = if (footing == Footing.TOP) definition.arena.borderHeight.toDouble() else 0.0
                        y = standingY(paths.grid)
                        this.yaw = yaw
                    }
                }
            }
        }
        return World(
            definition = definition,
            units = units,
            projectiles = ArrayList(),
            nav = nav,
            spatial = BruteForceSpatialQuery(units),
            rng = Rng(seed),
            events = ArrayList(),
            debug = if (debug) RecordingDebugCollector() else null,
            tick = -1,
            phase = MatchPhase.DEPLOY,
            battleStartTick = null,
            result = null,
        )
    }
}
