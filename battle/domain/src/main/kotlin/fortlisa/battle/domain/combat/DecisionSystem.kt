package fortlisa.battle.domain.combat

import fortlisa.battle.domain.api.AttackStarted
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
 * Phase 3: timed transitions, decisions (target then ability), engagement and intents (engine.md §5.1–5.5).
 * At most one transition per unit and per tick.
 */
class DecisionSystem : TickSystem {
    private val targetChoice = TargetChoice()
    private val abilityChoice = AbilityChoice()

    override fun run(world: World) {
        for (i in 0 until world.units.size) {
            val unit = world.units[i]
            if (!unit.alive) continue
            unit.calmDown()
            // engine.md §5.4: step 1, else step 2, else step 3; step 4 always.
            if (!timedTransition(world, unit) && !decide(world, unit)) engage(world, unit)
            updateIntent(world, unit)
        }
    }

    /** Step 1: the end of RECOVER, of KNOCKED_BACK or of FLEEING. True if a transition happened. */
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

            UnitStateKind.FLEEING -> unit.fear == null

            else -> false
        }
        if (over) {
            unit.knockback = null
            val trigger = when {
                unit.fear != null -> UnitTrigger.FLEE
                world.livingTargetOf(unit) != null -> UnitTrigger.PURSUE
                else -> UnitTrigger.STAND_DOWN
            }
            world.fire(unit, trigger)
        }
        return over
    }

    /** Step 2 (engine.md §5.1–5.3). True if the decision caused IDLE↔APPROACH. */
    private fun decide(world: World, unit: UnitState): Boolean {
        val decides = (unit.state == UnitStateKind.IDLE || unit.state == UnitStateKind.APPROACH) &&
            ((world.tick + unit.id) % Tuning.DECISION_PERIOD == 0 || world.livingTargetOf(unit) == null)
        if (!decides) return false
        val target = targetChoice.choose(world, unit)
        if (target == null) {
            unit.targetId = null
            unit.pendingAbility = null
            abilityChoice.clear()
        } else {
            if (unit.targetId != target.id) unit.targetId = target.id // no boxing when the target is kept
            abilityChoice.choose(world, unit, target)
        }
        world.debug?.decision(trace(unit))
        val trigger = when (unit.state) {
            UnitStateKind.IDLE if target != null -> UnitTrigger.PURSUE
            UnitStateKind.APPROACH if target == null -> UnitTrigger.STAND_DOWN
            else -> null
        }
        if (trigger != null) world.fire(unit, trigger)
        return trigger != null
    }

    /** Step 3: APPROACH → WINDUP when the target is in range and the pending ability ready (engine.md §5.5). */
    private fun engage(world: World, unit: UnitState) {
        if (unit.state != UnitStateKind.APPROACH) return
        val target = world.livingTargetOf(unit)
        val abilityIndex = unit.pendingAbility
        if (target == null || abilityIndex == null) return
        val ability = unit.def.abilities[abilityIndex]
        val inRange = edge(unit, target) <= ability.range && abilityChoice.usable(unit, target, ability)
        if (unit.cooldowns[abilityIndex] == 0 && inRange) {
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

            UnitStateKind.FLEEING -> world.fleeFromFear(unit)

            else -> unit.intent.hold()
        }
    }

    private fun trace(unit: UnitState): DecisionTrace {
        val abilityIndex = unit.pendingAbility
        return DecisionTrace(
            unitId = unit.id,
            chosenTargetId = unit.targetId,
            topCandidates = targetChoice.topCandidates,
            chosenAbilityId = abilityIndex?.let { unit.def.abilities[it].id },
            abilityUtilities = abilityChoice.utilities.toList(),
        )
    }
}
