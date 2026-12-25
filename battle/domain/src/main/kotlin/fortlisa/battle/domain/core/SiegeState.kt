package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef

/** Where a siege is at (engine.md §11). */
class SiegeState(val def: SiegeDef) {
    /** Waves that have arrived. */
    var wavesSent: Int = 0

    /** Before the next wave; null while attackers live, or when no wave is left. */
    var restTicks: Int? = def.waves.firstOrNull()?.restTicks

    /** In the order the players joined. */
    val heroes: MutableList<Hero> = ArrayList()

    /** The last order given, by [orderedBy]; null until the first. */
    var order: ArmyOrder? = null
    var orderedBy: Hero? = null

    /** Where [order] leads the army; for RALLY, it follows the hero. */
    var orderPlace: PlaceDef? = null

    fun heroOf(playerId: Int): Hero? = heroes.firstOrNull { it.playerId == playerId }
}

/** A player in the siege: what they ask of their unit. */
class Hero(val playerId: Int) {
    /** Null while it is fallen. */
    var unitId: Int? = null

    /** Before it comes back; 0 while it lives. */
    var respawnTicks: Int = 0

    /** Where the player stands: a place where the unit can stand too. */
    var x: Double = 0.0
    var z: Double = 0.0
    var elevation: Double = 0.0

    /** Where the player looks. */
    var yaw: Double = 0.0

    /** Index of the ability asked for, until it starts or is given up. */
    var strike: Int? = null
}
