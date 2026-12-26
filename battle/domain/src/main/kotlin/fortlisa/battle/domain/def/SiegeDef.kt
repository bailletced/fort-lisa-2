package fortlisa.battle.domain.def

import fortlisa.battle.domain.api.Team

/** The defenders keep their banner standing against waves of attackers (engine.md §11, ADR 0031). */
data class SiegeDef(
    /** The unit type whose loss loses the siege: one stands in the army of the defenders. */
    val banner: String,
    val hero: HeroDef,
    val waves: List<WaveDef>,
    /** Null for a siege that starts at once. */
    val dwelling: DwellingDef? = null,
) {
    /** The units of [team] that arrive during the battle. */
    fun reinforcements(team: Team): List<ArmyEntry> =
        if (team == ATTACKERS) waves.flatMap { it.army } else listOf(hero.entry) + dwelling?.reinforcements.orEmpty()

    companion object {
        val DEFENDERS = Team.BLUE
        val ATTACKERS = Team.RED
    }
}

/** The unit that each player controls. */
data class HeroDef(
    val unit: String,
    /** Where a hero appears, and comes back. */
    val at: PlaceDef,
    /** From its fall to its return. */
    val respawnTicks: Int,
) {
    val entry: ArmyEntry get() = ArmyEntry(unit, at.x, at.z, count = 1, rows = 1, spacing = 1.0)
}

data class WaveDef(
    /** From the start of the battle, or from the death of the last attacker, to the arrival of this wave. */
    val restTicks: Int,
    val army: List<ArmyEntry>,
)
