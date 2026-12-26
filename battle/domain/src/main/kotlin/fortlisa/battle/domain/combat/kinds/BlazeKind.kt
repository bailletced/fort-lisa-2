package fortlisa.battle.domain.combat.kinds

import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.combat.hasGift
import fortlisa.battle.domain.core.Blaze
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.def.BlazeParams
import fortlisa.battle.domain.def.KindParams
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/** `blaze` (engine.md §6.6): launches a fire that runs where the attacker looks. BlazeSystem moves it. */
class BlazeKind : AbilityKind {
    override val id: String = "blaze"

    override fun accepts(params: KindParams): Boolean = params is BlazeParams

    /** Who will stand on its way is not known yet (engine.md §5.3). */
    override fun extraTargets(world: World, attacker: UnitState, target: UnitState, ability: AbilityDef): Int = 0

    /** With COURAGE, three fires open like a fan (engine.md §12). */
    override fun impact(world: World, attacker: UnitState, abilityIndex: Int) {
        world.launchBlaze(attacker, abilityIndex, attacker.yaw)
        if (!world.hasGift(attacker, Gift.COURAGE)) return
        world.launchBlaze(attacker, abilityIndex, attacker.yaw - Tuning.BLAZE_FAN)
        world.launchBlaze(attacker, abilityIndex, attacker.yaw + Tuning.BLAZE_FAN)
    }
}

/** The fire of the first `blaze` ability of [attacker], if it has one, besides its blow. */
internal fun World.blazeAhead(attacker: UnitState) {
    val ability = attacker.def.abilities.indexOfFirst { it.params is BlazeParams }
    if (ability >= 0) launchBlaze(attacker, ability, attacker.yaw)
}

private fun World.launchBlaze(attacker: UnitState, ability: Int, yaw: Double) {
    blazes += Blaze(attacker, ability, attacker.x, attacker.z, EngineMath.cos(yaw), EngineMath.sin(yaw))
}
