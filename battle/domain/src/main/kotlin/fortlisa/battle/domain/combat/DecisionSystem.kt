package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
import fortlisa.battle.domain.api.BehaviorKind
import fortlisa.battle.domain.api.DecisionTrace
import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.core.TickSystem
import fortlisa.battle.domain.core.UnitState
import fortlisa.battle.domain.core.UnitTrigger
import fortlisa.battle.domain.core.World
import fortlisa.battle.domain.def.AbilityDef
import fortlisa.battle.domain.math.EngineMath
import fortlisa.battle.domain.tuning.Tuning

/**
 * Phase 3: timed transitions, decisions (behavior, target, then ability), engagement and intents (engine.md §5.1–5.5).
 * At most one transition per unit and per tick.
 */
class DecisionSystem : TickSystem {
    private val behaviorChoice = BehaviorChoice()
    private val abilityChoice = AbilityChoice()

    override fun run(world: World) {
        for (i in 0 until world.units.size) {
            val unit = world.units[i]
            if (!unit.alive) continue
            unit.calmDown()
            unit.recoverFromAfflictions()
            // engine.md §5.4: step 1, else step 2, else step 3; step 4 always.
            val resumed = timedTransition(world, unit)
            val hero = unit.hero
            if (hero != null) {
                world.control(unit, hero, resumed)
            } else {
                if (!resumed && !decide(world, unit)) engage(world, unit)
                world.updateIntent(unit)
            }
        }
    }

    /** Step 1: the end of RECOVER, of KNOCKED_BACK or of a flight. True if one ended, even if the unit stays MOVING. */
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

            UnitStateKind.MOVING -> unit.behavior == BehaviorKind.FLEE && unit.fear == null

            else -> false
        }
        if (over) resume(world, unit)
        return over
    }

    /** Fear forces the unit to flee; otherwise it goes back to what it had chosen (engine.md §5.5). */
    private fun resume(world: World, unit: UnitState) {
        val frightened = unit.fear != null
        unit.knockback = null
        world.adopt(unit, if (frightened) BehaviorKind.FLEE else unit.chosenBehavior)
        when {
            !canMove(world, unit) -> world.fire(unit, UnitTrigger.STAND_DOWN)

            // After a flight it is already MOVING: only its behavior changes.
            unit.state != UnitStateKind.MOVING -> world.fire(unit, UnitTrigger.MOVE)
        }
    }

    private fun canMove(world: World, unit: UnitState): Boolean = when (unit.behavior) {
        BehaviorKind.FLEE, BehaviorKind.ADVANCE -> true
        BehaviorKind.ENGAGE, BehaviorKind.AVOID -> world.livingTargetOf(unit) != null
        BehaviorKind.HOLD -> false
    }

    /** Step 2 (engine.md §5.1–5.3): behavior, then target, then ability. True if it caused IDLE↔MOVING. */
    private fun decide(world: World, unit: UnitState): Boolean {
        if (!decidesNow(world, unit)) return false
        behaviorChoice.choose(world, unit)
        unit.chosenBehavior = behaviorChoice.kind
        world.adopt(unit, behaviorChoice.kind)
        val enemy = behaviorChoice.enemy
        if (unit.targetId != enemy?.id) unit.targetId = enemy?.id
        chooseAbility(world, unit, enemy)
        world.planRoute(unit)
        world.debug?.decision(trace(unit))
        return startOrStop(world, unit)
    }

    /** Only ENGAGE attacks: any other behavior leaves the unit without ability. */
    private fun chooseAbility(world: World, unit: UnitState, enemy: UnitState?) {
        if (enemy != null && unit.behavior == BehaviorKind.ENGAGE) {
            abilityChoice.choose(world, unit, enemy)
        } else {
            unit.pendingAbility = null
            abilityChoice.clear()
        }
    }

    /** True if the state changed. */
    private fun startOrStop(world: World, unit: UnitState): Boolean {
        val holds = unit.behavior == BehaviorKind.HOLD
        val trigger = when (unit.state) {
            UnitStateKind.IDLE if !holds -> UnitTrigger.MOVE
            UnitStateKind.MOVING if holds -> UnitTrigger.STAND_DOWN
            else -> null
        }
        if (trigger != null) world.fire(unit, trigger)
        return trigger != null
    }

    /** engine.md §5.1: on its cadence, or sooner, depending on what the unit is doing. */
    private fun decidesNow(world: World, unit: UnitState): Boolean {
        val free = unit.state == UnitStateKind.IDLE || unit.state == UnitStateKind.MOVING
        val onCadence = (world.tick + unit.id) % Tuning.DECISION_PERIOD == 0
        return free && when (unit.behavior) {
            BehaviorKind.FLEE -> false
            BehaviorKind.ENGAGE, BehaviorKind.AVOID -> onCadence || world.livingTargetOf(unit) == null
            BehaviorKind.ADVANCE -> onCadence
            BehaviorKind.HOLD -> onCadence || world.tick == world.battleStartTick || world.seesEveryWay(unit)
        }
    }

    /** Step 3: MOVING → WINDUP when the target is in range and the pending ability ready (engine.md §5.5). */
    private fun engage(world: World, unit: UnitState) {
        if (unit.state != UnitStateKind.MOVING || unit.behavior != BehaviorKind.ENGAGE) return
        val target = world.livingTargetOf(unit)
        val abilityIndex = unit.pendingAbility
        if (target == null || abilityIndex == null) return
        val ability = unit.def.abilities[abilityIndex]
        // The costly question last.
        val ready = unit.cooldowns[abilityIndex] == 0 && reaches(unit, target, ability)
        if (ready && abilityChoice.usable(world, unit, target, ability)) {
            startAttack(world, unit, target, abilityIndex, ability)
        }
    }

    private fun startAttack(world: World, unit: UnitState, target: UnitState, abilityIndex: Int, ability: AbilityDef) {
        unit.cooldowns[abilityIndex] = ability.cooldownTicks
        val dx = target.x - unit.x
        val dz = target.z - unit.z
        if (dx != 0.0 || dz != 0.0) unit.yaw = EngineMath.atan2(dz, dx) // coinciding centres: no direction, keep yaw
        world.fire(unit, UnitTrigger.START_ATTACK)
        world.events += AttackStarted(unit.id, target.id, ability.id)
        world.raiseAlarm(unit)
    }

    private fun trace(unit: UnitState): DecisionTrace {
        val abilityIndex = unit.pendingAbility
        return DecisionTrace(
            unitId = unit.id,
            chosenTargetId = unit.targetId,
            topCandidates = behaviorChoice.topCandidates,
            chosenAbilityId = abilityIndex?.let { unit.def.abilities[it].id },
            abilityUtilities = abilityChoice.utilities.toList(),
        )
    }
}
