package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.MatchPhase
import fortlisa.battle.domain.api.RecordingDebugCollector
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.random.Rng
import fortlisa.battle.domain.rule.MatchDefinitionRules
import fortlisa.battle.domain.spatial.BruteForceSpatialQuery

/** Used by Match, and by tests that draw their own grid. Applies engine.md §4, validation included. */
object WorldFactory {
    fun create(
        definition: MatchDefinition,
        seed: Long,
        debug: Boolean,
        nav: Navigation = Navigation.of(definition.arena),
    ): World {
        MatchDefinitionRules.checkAll(definition, nav)
        val units = ArrayList<UnitState>()
        val world = World(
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
        for (team in Team.entries) { // red first, then blue (engine.md §4)
            for (entry in definition.scenario.firstUnits(team)) world.deploy(entry, team)
        }
        world.siege?.dwelling?.lastLurkerId = units.lastOrNull()?.id ?: 0
        return world
    }
}
