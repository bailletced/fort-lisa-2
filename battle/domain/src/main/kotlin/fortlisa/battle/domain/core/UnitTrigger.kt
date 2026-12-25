package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitStateKind.CHARGING
import fortlisa.battle.domain.api.UnitStateKind.DEAD
import fortlisa.battle.domain.api.UnitStateKind.IDLE
import fortlisa.battle.domain.api.UnitStateKind.KNOCKED_BACK
import fortlisa.battle.domain.api.UnitStateKind.MOVING
import fortlisa.battle.domain.api.UnitStateKind.RECOVER
import fortlisa.battle.domain.api.UnitStateKind.WINDUP

/**
 * Every state change of a unit (engine.md §5.5). Systems fire a trigger and never name the next state; a trigger is
 * illegal outside its [from] states.
 */
enum class UnitTrigger(val to: UnitStateKind, val from: List<UnitStateKind>) {
    /** It has somewhere to go: a target, or away from what frightens it. */
    MOVE(to = MOVING, from = listOf(IDLE, RECOVER, KNOCKED_BACK)),

    /** It has nowhere to go. */
    STAND_DOWN(to = IDLE, from = listOf(MOVING, RECOVER, KNOCKED_BACK)),
    START_ATTACK(to = WINDUP, from = listOf(MOVING)),

    /** The windup is over, whether or not the blow lands. */
    STRIKE(to = RECOVER, from = listOf(WINDUP)),

    /** The windup of a `charge` is over, and the unit runs. */
    START_CHARGE(to = CHARGING, from = listOf(WINDUP)),
    END_CHARGE(to = RECOVER, from = listOf(CHARGING)),

    /**
     * Fear breaks what the unit was doing. In the air, it lands first (engine.md §6.5). A MOVING unit
     * only changes behavior (World.adopt).
     */
    INTERRUPT(to = MOVING, from = listOf(IDLE, WINDUP, CHARGING, RECOVER)),

    /** Also from KNOCKED_BACK: it restarts. */
    KNOCK_BACK(to = KNOCKED_BACK, from = UnitStateKind.entries - DEAD),
    DIE(to = DEAD, from = UnitStateKind.entries - DEAD),
}

/** The state [trigger] leads to, or null when it is illegal in this state. */
fun UnitStateKind.on(trigger: UnitTrigger): UnitStateKind? = if (this in trigger.from) trigger.to else null
