package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.Team
import fortlisa.battle.domain.def.UnitDef

/** Keeps the owner's team and definition: a projectile outlives the removal of its shooter (engine.md §6). */
class Projectile(
    val id: Int,
    val ownerId: Int,
    val ownerTeam: Team,
    val ownerDef: UnitDef,
    val targetId: Int,
    val abilityIndex: Int,
    var x: Double,
    var y: Double,
    var z: Double,
    var ticksRemaining: Int,
)
