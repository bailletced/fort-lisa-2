package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.ArmyOrder
import fortlisa.battle.domain.api.Gift
import fortlisa.battle.domain.api.HeroStrike
import fortlisa.battle.domain.def.PlaceDef
import fortlisa.battle.domain.def.SiegeDef

/** Where a siege is at (engine.md §11). */
class SiegeState(val def: SiegeDef) {
    /** Waves that have arrived. */
    var wavesSent: Int = 0

    /** Before the next wave; null before the battle, while attackers live, or when no wave is left. */
    var restTicks: Int? = null

    /** In the order the players joined. */
    val heroes: MutableList<Hero> = ArrayList()

    /** The last order given, by [orderedBy]; null until the first. */
    var order: ArmyOrder? = null
    var orderedBy: Hero? = null

    /** Where [order] leads the army; for RALLY, it follows the hero. */
    var orderPlace: PlaceDef? = null

    /** Null for a siege that starts at once. */
    val dwelling: DwellingState? = def.dwelling?.let(::DwellingState)

    fun heroOf(playerId: Int): Hero? = heroes.firstOrNull { it.playerId == playerId }
}

/** A player in the siege: what they ask of their unit. */
class Hero(val playerId: Int) {
    /** Null until it first appears, and while it is fallen. */
    var unitId: Int? = null

    /** Before it comes back; 0 while it lives. */
    var respawnTicks: Int = 0

    /** Where the player stands, as last accepted. */
    var x: Double = 0.0
    var z: Double = 0.0
    var elevation: Double = 0.0

    /** Where the player looks. */
    var yaw: Double = 0.0

    /** [HeroStrike.BLOW] or [HeroStrike.SHOCKWAVE], asked for until it starts or is given up. */
    var strike: Int? = null

    /** Asked for by its player, or by the engine for the companion. */
    var usesHands: Boolean = false

    /** Index of the ability that a weapon gives in place of the basic blow; null until it finds one. */
    var weapon: Int? = null

    /** In the order received. */
    val gifts: MutableList<Gift> = ArrayList()

    /** The gifts to choose from, one per altar; empty without an offer. */
    var offer: List<Gift> = emptyList()

    /** The engine drives it: no player does. */
    val isCompanion: Boolean get() = playerId == COMPANION_ID

    /** Index of the ability behind a strike. */
    fun abilityOf(strike: Int): Int = if (strike == HeroStrike.BLOW) weapon ?: HeroStrike.BLOW else strike

    companion object {
        const val COMPANION_ID = -1
    }
}
