package fortlisa.battle.domain.rule

import fortlisa.battle.domain.api.InvalidMatchDefinition
import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.MatchDefinition
import fortlisa.battle.domain.nav.Navigation
import fortlisa.battle.domain.spatial.Formation

/**
 * Every deployed position lies in [minX, maxX+1) × [minZ, maxZ+1) of its team's zone. Lurkers lie in wait anywhere.
 */
class UnitsDeployInsideTheirZoneRule : MatchDefinitionRule {
    override fun check(definition: MatchDefinition, nav: Navigation) {
        for (team in Team.entries) {
            val scenario = definition.scenario
            val entries = scenario.armies[team].orEmpty() + scenario.siege?.reinforcements(team).orEmpty()
            if (entries.isEmpty()) continue
            val zone = definition.arena.deployZones[team] ?: throw InvalidMatchDefinition(
                rule = "UnitsDeployInsideTheirZoneRule",
                message = "no deploy zone for the ${team.name.lowercase()} army",
            )
            for (entry in entries) {
                val outside = Formation.positions(entry, team).firstOrNull { p ->
                    p.x < zone.minX || p.x >= zone.maxX + 1 || p.z < zone.minZ || p.z >= zone.maxZ + 1
                } ?: continue
                throw InvalidMatchDefinition(
                    rule = "UnitsDeployInsideTheirZoneRule",
                    message = "${entry.unit} at (${outside.x}, ${outside.z}) is outside the " +
                        "${team.name.lowercase()} zone",
                )
            }
        }
    }
}
