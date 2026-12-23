package fortlisa.battle.domain.api

data class DebugInfo(val decisions: List<DecisionTrace>, val steering: List<SteeringTrace>)

data class DecisionTrace(
    val unitId: Int,
    val chosenTargetId: Int?,
    /** At most 3, by increasing score then id. */
    val topCandidates: List<ScoredId>,
    val chosenAbilityId: String?,
    /** Ready abilities only, in def.abilities order. */
    val abilityUtilities: List<ScoredAbility>,
)

data class ScoredId(val id: Int, val score: Double)

data class ScoredAbility(val abilityId: String, val utility: Double)

/** Velocities in blocks per tick. */
data class SteeringTrace(
    val unitId: Int,
    val desiredX: Double,
    val desiredZ: Double,
    val separationX: Double,
    val separationZ: Double,
)
