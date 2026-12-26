package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.UnitDef
import fortlisa.battle.domain.tuning.Tuning

/** engine.md §5.2: the perceived living enemy of lowest score; on a tie, the lowest id. */
internal class TargetChoice {
    /** Debug only: the best candidates of the last choice, by increasing score then id. */
    private val topIds = IntArray(TOP_CANDIDATES)
    private val topScores = DoubleArray(TOP_CANDIDATES)
    private var topCount = 0

    /** Of the choice being made. */
    private var best: UnitState? = null
    private var bestScore = Double.MAX_VALUE

    val topCandidates: List<ScoredId> get() = List(topCount) { ScoredId(topIds[it], topScores[it]) }

    fun clear() {
        topCount = 0
    }

    /**
     * [keepsTarget]: the current target is given up beyond the leash only, not beyond the radius. [approaches]: only an
     * enemy that a path leads to counts.
     */
    fun choose(world: World, unit: UnitState, keepsTarget: Boolean, approaches: Boolean): UnitState? {
        topCount = 0
        val needsWay = approaches && !world.reachesEveryone(unit)
        val recordTop = world.debug != null
        best = null
        bestScore = Double.MAX_VALUE
        startFromTarget(world, unit, keepsTarget, needsWay)
        // Only the enemies perceived, and near enough to beat the current target, are read. The debug top needs them
        // all.
        val candidates = if (recordTop) world.units else contenders(world, unit, bestScore)
        // Enemies of one type follow each other, by id: their preference is summed once per run, not once per enemy.
        var preferenceDef: UnitDef? = null
        var preference = 0.0
        for (i in 0 until candidates.size) {
            val enemy = candidates[i]
            if (enemy.team == unit.team || !notices(unit, enemy, keepsTarget)) continue
            if (enemy.def !== preferenceDef) {
                preferenceDef = enemy.def
                preference = preference(unit.def, enemy.def)
            }
            val score = score(unit, enemy, preference)
            val wins = beatsBest(enemy, score)
            // The way last, and only if it matters: it is the costly part.
            if ((wins || recordTop) && hasWay(world, unit, enemy, needsWay)) {
                if (recordTop) recordCandidate(enemy.id, score)
                if (wins) {
                    best = enemy
                    bestScore = score
                }
            }
        }
        return best
    }

    /** The current target, if it still counts, is the first to beat. */
    private fun startFromTarget(world: World, unit: UnitState, keepsTarget: Boolean, needsWay: Boolean) {
        val target = world.livingTargetOf(unit) ?: return
        if (unit.perceives(target, keepsTarget) && hasWay(world, unit, target, needsWay)) {
            best = target
            bestScore = score(unit, target, preference(unit.def, target.def))
        }
    }

    private fun beatsBest(enemy: UnitState, score: Double): Boolean {
        val best = best
        return score < bestScore || (score == bestScore && best != null && enemy.id < best.id)
    }

    private fun notices(unit: UnitState, enemy: UnitState, keepsTarget: Boolean): Boolean =
        enemy.alive && !enemy.isSheltered && unit.perceives(enemy, keepsTarget)

    private fun hasWay(world: World, unit: UnitState, enemy: UnitState, needsWay: Boolean): Boolean =
        !needsWay || world.canApproach(unit, enemy)

    /**
     * Every perceived enemy that may reach [scoreToBeat], whatever its type, among other units: sorted by id. The
     * current target may be missing beyond the radius: it is already the best.
     */
    private fun contenders(world: World, unit: UnitState, scoreToBeat: Double): List<UnitState> {
        // An enemy further than this scores higher.
        // Only a dwelling marks units: elsewhere, the search stays as narrow as without marks.
        val markPreference = if (world.siege?.dwelling == null) 0.0 else Tuning.MARK_PREFERENCE
        val contending = scoreToBeat + largestPreference(world, unit.def) + markPreference
        val perception = unit.def.perception
        val reach = if (perception == null) contending else minOf(contending, perception.radius)
        return if (reach > NEARBY_REACH) world.units else world.unitsNear(unit, maxOf(reach, 0.0))
    }

    private fun score(unit: UnitState, enemy: UnitState, preference: Double): Double {
        val hysteresis = if (unit.targetId == enemy.id) Tuning.HYSTERESIS else 0.0
        val markPreference = if (enemy.markedTicks > 0) Tuning.MARK_PREFERENCE else 0.0
        return edge(unit, enemy) - hysteresis - preference - markPreference
    }

    /** Σ preferTags of the tags of [enemyDef], in tag order. */
    private fun preference(unitDef: UnitDef, enemyDef: UnitDef): Double {
        val preferTags = unitDef.targeting.preferTags
        if (preferTags.isEmpty()) return 0.0
        var preference = 0.0
        for (k in 0 until tagOrder.size) {
            val tag = tagOrder[k]
            if (tag in enemyDef.tags) preference += preferTags[tag] ?: 0.0
        }
        return preference
    }

    private fun largestPreference(world: World, unitDef: UnitDef): Double {
        if (unitDef.targeting.preferTags.isEmpty()) return 0.0
        val unitTypes = world.definition.unitTypes
        var largest = Double.NEGATIVE_INFINITY
        for (i in 0 until unitTypes.size) largest = maxOf(largest, preference(unitDef, unitTypes[i]))
        return largest
    }

    /** Inserts a candidate in the top list; candidates come by increasing id, so an equal score goes after. */
    private fun recordCandidate(id: Int, score: Double) {
        var at = topCount
        while (at > 0 && topScores[at - 1] > score) at--
        if (at >= TOP_CANDIDATES) return
        for (k in minOf(topCount, TOP_CANDIDATES - 1) downTo at + 1) {
            topIds[k] = topIds[k - 1]
            topScores[k] = topScores[k - 1]
        }
        topIds[at] = id
        topScores[at] = score
        if (topCount < TOP_CANDIDATES) topCount++
    }

    private companion object {
        /** DecisionTrace.topCandidates holds at most 3 entries (contracts.md C1). */
        const val TOP_CANDIDATES = 3

        /**
         * Blocks. Beyond, reading every unit costs less than asking the index, even with a bounded perception: at
         * 12 blocks, a battle of 1 000 raiders is a third slower with the index.
         */
        const val NEARBY_REACH = 8.0
    }
}
