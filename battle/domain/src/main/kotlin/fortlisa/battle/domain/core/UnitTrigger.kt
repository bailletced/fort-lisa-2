package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitStateKind.APPROACH
import fortlisa.battle.domain.api.UnitStateKind.CHARGING
import fortlisa.battle.domain.api.UnitStateKind.DEAD
import fortlisa.battle.domain.api.UnitStateKind.FLEEING
import fortlisa.battle.domain.api.UnitStateKind.IDLE
import fortlisa.battle.domain.api.UnitStateKind.KNOCKED_BACK
import fortlisa.battle.domain.api.UnitStateKind.RECOVER
import fortlisa.battle.domain.api.UnitStateKind.WINDUP

/**
 * Every state change of a unit (engine.md §5.5). Systems fire a trigger and never name the next state; a trigger is
 * illegal outside its [from] states.
 */
enum class UnitTrigger(val to: UnitStateKind, val from: List<UnitStateKind>) {
    /** It has a target to go to. */
    PURSUE(to = APPROACH, from = listOf(IDLE, RECOVER, KNOCKED_BACK, FLEEING)),

    /** It has no target left. */
    STAND_DOWN(to = IDLE, from = listOf(APPROACH, RECOVER, KNOCKED_BACK, FLEEING)),
    START_ATTACK(to = WINDUP, from = listOf(APPROACH)),

    /** The windup is over, whether or not the blow lands. */
    STRIKE(to = RECOVER, from = listOf(WINDUP)),

    /** The windup of a `charge` is over, and the unit runs. */
    START_CHARGE(to = CHARGING, from = listOf(WINDUP)),
    END_CHARGE(to = RECOVER, from = listOf(CHARGING)),

    /** Also from KNOCKED_BACK: it restarts. */
    KNOCK_BACK(to = KNOCKED_BACK, from = UnitStateKind.entries - DEAD),

    /**
     * From KNOCKED_BACK, only on landing. Not from FLEEING: a renewed fear does not restart the flight (engine.md
     * §6.5).
     */
    FLEE(to = FLEEING, from = UnitStateKind.entries - setOf(DEAD, FLEEING)),
    DIE(to = DEAD, from = UnitStateKind.entries - DEAD),
}

/** The state [trigger] leads to, or null when it is illegal in this state. */
fun UnitStateKind.on(trigger: UnitTrigger): UnitStateKind? = if (this in trigger.from) trigger.to else null
