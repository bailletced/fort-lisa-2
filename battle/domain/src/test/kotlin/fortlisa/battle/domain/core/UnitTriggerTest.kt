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
import fortlisa.battle.domain.core.UnitTrigger.DIE
import fortlisa.battle.domain.core.UnitTrigger.END_CHARGE
import fortlisa.battle.domain.core.UnitTrigger.FLEE
import fortlisa.battle.domain.core.UnitTrigger.KNOCK_BACK
import fortlisa.battle.domain.core.UnitTrigger.PURSUE
import fortlisa.battle.domain.core.UnitTrigger.STAND_DOWN
import fortlisa.battle.domain.core.UnitTrigger.START_ATTACK
import fortlisa.battle.domain.core.UnitTrigger.START_CHARGE
import fortlisa.battle.domain.core.UnitTrigger.STRIKE
import kotlin.test.Test
import kotlin.test.assertEquals

class UnitTriggerTest {
    @Test
    fun `the legal transitions are those of engine md 5_5, and no other`() {
        val interruptions = mapOf(KNOCK_BACK to KNOCKED_BACK, FLEE to FLEEING, DIE to DEAD)
        val expected = mapOf(
            IDLE to interruptions + mapOf(PURSUE to APPROACH),
            APPROACH to interruptions + mapOf(STAND_DOWN to IDLE, START_ATTACK to WINDUP),
            WINDUP to interruptions + mapOf(STRIKE to RECOVER, START_CHARGE to CHARGING),
            CHARGING to interruptions + mapOf(END_CHARGE to RECOVER),
            RECOVER to interruptions + mapOf(PURSUE to APPROACH, STAND_DOWN to IDLE),
            KNOCKED_BACK to interruptions + mapOf(PURSUE to APPROACH, STAND_DOWN to IDLE),
            // a renewed fear does not restart the flight
            FLEEING to interruptions - FLEE + mapOf(PURSUE to APPROACH, STAND_DOWN to IDLE),
            DEAD to emptyMap(),
        )

        for (state in UnitStateKind.entries) {
            for (trigger in UnitTrigger.entries) {
                assertEquals(expected.getValue(state)[trigger], state.on(trigger), "$state on $trigger")
            }
        }
    }
}
