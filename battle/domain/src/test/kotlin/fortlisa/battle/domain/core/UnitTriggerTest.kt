package fortlisa.battle.domain.core

import fortlisa.battle.domain.api.UnitStateKind
import fortlisa.battle.domain.api.UnitStateKind.CHARGING
import fortlisa.battle.domain.api.UnitStateKind.DEAD
import fortlisa.battle.domain.api.UnitStateKind.IDLE
import fortlisa.battle.domain.api.UnitStateKind.KNOCKED_BACK
import fortlisa.battle.domain.api.UnitStateKind.MOVING
import fortlisa.battle.domain.api.UnitStateKind.RECOVER
import fortlisa.battle.domain.api.UnitStateKind.WINDUP
import fortlisa.battle.domain.core.UnitTrigger.DIE
import fortlisa.battle.domain.core.UnitTrigger.END_CHARGE
import fortlisa.battle.domain.core.UnitTrigger.INTERRUPT
import fortlisa.battle.domain.core.UnitTrigger.KNOCK_BACK
import fortlisa.battle.domain.core.UnitTrigger.MOVE
import fortlisa.battle.domain.core.UnitTrigger.STAND_DOWN
import fortlisa.battle.domain.core.UnitTrigger.START_ATTACK
import fortlisa.battle.domain.core.UnitTrigger.START_CHARGE
import fortlisa.battle.domain.core.UnitTrigger.STRIKE
import kotlin.test.Test
import kotlin.test.assertEquals

class UnitTriggerTest {
    @Test
    fun `the legal transitions are those of engine md 5_5, and no other`() {
        val always = mapOf(KNOCK_BACK to KNOCKED_BACK, DIE to DEAD)
        val expected = mapOf(
            IDLE to always + mapOf(MOVE to MOVING, INTERRUPT to MOVING),
            MOVING to always + mapOf(STAND_DOWN to IDLE, START_ATTACK to WINDUP),
            WINDUP to always + mapOf(STRIKE to RECOVER, START_CHARGE to CHARGING, INTERRUPT to MOVING),
            CHARGING to always + mapOf(END_CHARGE to RECOVER, INTERRUPT to MOVING),
            RECOVER to always + mapOf(MOVE to MOVING, STAND_DOWN to IDLE, INTERRUPT to MOVING),
            KNOCKED_BACK to always + mapOf(MOVE to MOVING, STAND_DOWN to IDLE),
            DEAD to emptyMap(),
        )

        for (state in UnitStateKind.entries) {
            for (trigger in UnitTrigger.entries) {
                assertEquals(expected.getValue(state)[trigger], state.on(trigger), "$state on $trigger")
            }
        }
    }
}
