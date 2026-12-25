package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.ArmyEntry
import fortlisa.battle.domain.def.BehaviorDef
import fortlisa.battle.domain.def.Place
import fortlisa.battle.domain.def.SiegeDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.spatial.Formation

/** Adds the units of [entry] in formation, facing the enemy, with the next ids (engine.md §4). */
internal fun World.deploy(entry: ArmyEntry, team: Team, hero: Hero? = null) {
    val def = definition.unitTypes.first { it.id == entry.unit }
    val destination = def.behaviors.filterIsInstance<BehaviorDef.Advance>().firstOrNull()
        ?.let { Place.find(definition.arena, it.to, team) }
    val isBanner = team == SiegeDef.DEFENDERS && siege?.def?.banner == entry.unit
    for ((x, z) in Formation.positions(entry, team)) {
        units += UnitState(nextUnitId(), team, def, destination, hero, isBanner).apply {
            standAt(x, z, nav.pathsOf(def).grid)
            yaw = if (team == Team.RED) 0.0 else EngineMath.PI
        }
    }
}
