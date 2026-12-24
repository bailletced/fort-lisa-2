package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.ScoredAbility
import fortlisa.battle.domain.api.ScoredId
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.combat.kinds.AbilityKinds
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/**
 * Phase 3: timed transitions, decisions (target then ability), engagement and intents (engine.md §5.1–5.5).
 * At most one transition per unit and per tick.
 */
class DecisionSystem : TickSystem {
    private val abilityKinds = AbilityKinds()

    /** Debug only: the best candidates of the current decision, by increasing score then id. */
    private val topIds = IntArray(TOP_CANDIDATES)
    private val topScores = DoubleArray(TOP_CANDIDATES)
    private var topCount = 0
    private val utilities = ArrayList<ScoredAbility>()

    override fun run(world: World) {
        for (i in 0 until world.units.size) {
            val unit = world.units[i]
            if (!unit.alive) continue
            // engine.md §5.4: step 1, else step 2, else step 3; step 4 always.
            if (!timedTransition(world, unit) && !decide(world, unit)) engage(world, unit)
            updateIntent(world, unit)
        }
    }

    /** Step 1: the end of RECOVER or of KNOCKED_BACK. True if a transition happened. */
    private fun timedTransition(world: World, unit: UnitState): Boolean {
        val over = when (unit.state) {
            UnitStateKind.RECOVER -> {
                val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} in RECOVER without ability" }
                unit.stateTicks == unit.def.abilities[abilityIndex].recoverTicks
            }

            UnitStateKind.KNOCKED_BACK -> {
                val knockback = checkNotNull(unit.knockback) { "unit ${unit.id} KNOCKED_BACK without motion" }
                knockback.elapsed == knockback.totalTicks
            }

            else -> false
        }
        if (over) {
            unit.knockback = null
            val next = if (world.livingTargetOf(unit) != null) UnitStateKind.APPROACH else UnitStateKind.IDLE
            world.enterState(unit, next)
        }
        return over
    }

    /** Step 2 (engine.md §5.1–5.3). True if the decision caused IDLE↔APPROACH. */
    private fun decide(world: World, unit: UnitState): Boolean {
        val decides = (unit.state == UnitStateKind.IDLE || unit.state == UnitStateKind.APPROACH) &&
            ((world.tick + unit.id) % Tuning.DECISION_PERIOD == 0 || world.livingTargetOf(unit) == null)
        if (!decides) return false
        val target = chooseTarget(world, unit)
        if (target == null) {
            unit.targetId = null
            unit.pendingAbility = null
            utilities.clear()
        } else {
            if (unit.targetId != target.id) unit.targetId = target.id // no boxing when the target is kept
            chooseAbility(world, unit, target)
        }
        world.debug?.decision(trace(unit))
        val next = when (unit.state) {
            UnitStateKind.IDLE if target != null -> UnitStateKind.APPROACH
            UnitStateKind.APPROACH if target == null -> UnitStateKind.IDLE
            else -> null
        }
        if (next != null) world.enterState(unit, next)
        return next != null
    }

    /** engine.md §5.2: the living enemy of lowest score; on a tie, the lowest id (units come by id). */
    private fun chooseTarget(world: World, unit: UnitState): UnitState? {
        val recordTop = world.debug != null
        topCount = 0
        val currentTargetId = unit.targetId ?: NO_TARGET // unboxed once, not once per candidate
        var best: UnitState? = null
        var bestScore = 0.0
        for (i in 0 until world.units.size) {
            val enemy = world.units[i]
            if (!enemy.alive || enemy.team == unit.team) continue
            val score = score(unit, enemy, currentTargetId)
            if (best == null || score < bestScore) {
                best = enemy
                bestScore = score
            }
            if (recordTop) recordCandidate(enemy.id, score)
        }
        return best
    }

    private fun score(unit: UnitState, enemy: UnitState, currentTargetId: Int): Double {
        val hysteresis = if (enemy.id == currentTargetId) Tuning.HYSTERESIS else 0.0
        val preferTags = unit.def.targeting.preferTags
        var preference = 0.0
        for (k in 0 until tagOrder.size) {
            val tag = tagOrder[k]
            if (tag in enemy.def.tags) preference += preferTags[tag] ?: 0.0
        }
        return edge(unit, enemy) - hysteresis - preference
    }

    /**
     * engine.md §5.3: the ready ability of highest utility, the first on a tie; if none is ready, the one whose
     * cooldown ends first, the first on a tie.
     */
    private fun chooseAbility(world: World, unit: UnitState, target: UnitState) {
        val abilities = unit.def.abilities
        val recordUtilities = world.debug != null
        utilities.clear()
        var best = NONE_READY
        var bestUtility = 0.0
        for (k in 0 until abilities.size) {
            if (unit.cooldowns[k] != 0) continue
            val ability = abilities[k]
            val extraTargets = abilityKinds.of(ability).extraTargets(world, unit, target, ability)
            val utility = ability.utility.base + ability.utility.perExtraTarget * extraTargets
            if (best == NONE_READY || utility > bestUtility) {
                best = k
                bestUtility = utility
            }
            if (recordUtilities) utilities += ScoredAbility(ability.id, utility)
        }
        if (best == NONE_READY) {
            best = 0
            for (k in 1 until abilities.size) if (unit.cooldowns[k] < unit.cooldowns[best]) best = k
        }
        if (unit.pendingAbility != best) unit.pendingAbility = best
    }

    /** Step 3: APPROACH → WINDUP when the target is in range and the pending ability ready (engine.md §5.5). */
    private fun engage(world: World, unit: UnitState) {
        if (unit.state != UnitStateKind.APPROACH) return
        val target = world.livingTargetOf(unit)
        val abilityIndex = unit.pendingAbility
        if (target == null || abilityIndex == null) return
        val ability = unit.def.abilities[abilityIndex]
        if (unit.cooldowns[abilityIndex] == 0 && edge(unit, target) <= ability.range) {
            startAttack(world, unit, target, abilityIndex, ability)
        }
    }

    private fun startAttack(world: World, unit: UnitState, target: UnitState, abilityIndex: Int, ability: AbilityDef) {
        unit.cooldowns[abilityIndex] = ability.cooldownTicks
        val dx = target.x - unit.x
        val dz = target.z - unit.z
        if (dx != 0.0 || dz != 0.0) unit.yaw = EngineMath.atan2(dz, dx) // coinciding centres: no direction, keep yaw
        world.enterState(unit, UnitStateKind.WINDUP)
        world.events += AttackStarted(unit.id, target.id, ability.id)
    }

    /**
     * Step 4: the intent of the final state (engine.md §5.5, "Intent selon l'état"), and in APPROACH the clip of a
     * unit waiting in range (engine.md §5.6).
     */
    private fun updateIntent(world: World, unit: UnitState) {
        when (unit.state) {
            UnitStateKind.APPROACH -> {
                val target = checkNotNull(world.livingTargetOf(unit)) { "unit ${unit.id} approaches no living target" }
                val abilityIndex = checkNotNull(unit.pendingAbility) { "unit ${unit.id} approaches without ability" }
                val ability = unit.def.abilities[abilityIndex]
                val stop = unit.def.preferredRange ?: (ability.range * Tuning.STOP_FACTOR)
                val inRange = edge(unit, target) <= ability.range
                unit.intent.approach(target.x, target.z, target.def.radius, stop, facesTarget = inRange)
                // A different clip restarts at this tick; the same clip keeps playing from its start (§5.6).
                val animations = unit.def.animations
                val clip = if (inRange) animations.idle else animations.move
                if (unit.animation != clip) {
                    unit.animation = clip
                    unit.animationStartTick = world.tick
                }
            }

            UnitStateKind.IDLE -> unit.intent.separateOnly()

            else -> unit.intent.hold()
        }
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

    private fun trace(unit: UnitState): DecisionTrace {
        val abilityIndex = unit.pendingAbility
        return DecisionTrace(
            unitId = unit.id,
            chosenTargetId = unit.targetId,
            topCandidates = List(topCount) { ScoredId(topIds[it], topScores[it]) },
            chosenAbilityId = abilityIndex?.let { unit.def.abilities[it].id },
            abilityUtilities = utilities.toList(),
        )
    }

    private companion object {
        /** DecisionTrace.topCandidates holds at most 3 entries (contracts.md C1). */
        const val TOP_CANDIDATES = 3

        /** No ability index: none is ready. */
        const val NONE_READY = -1

        /** No unit has this id: ids start at 1 (engine.md §4). */
        const val NO_TARGET = -1
    }
}
