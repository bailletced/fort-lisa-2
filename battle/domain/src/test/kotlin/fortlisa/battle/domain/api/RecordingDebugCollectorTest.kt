package fortlisa.battle.domain.api

import kotlin.test.Test
import kotlin.test.assertEquals

class RecordingDebugCollectorTest {
    @Test
    fun `drain returns the traces of the tick in order, then starts empty`() {
        val collector = RecordingDebugCollector()
        val decision = DecisionTrace(
            1,
            2,
            listOf(ScoredId(2, 3.5)),
            "sword_slash",
            listOf(ScoredAbility("sword_slash", 1.0)),
        )
        val steering = SteeringTrace(1, 0.2, 0.0, 0.0, 0.1)
        collector.decision(decision)
        collector.steering(steering)

        assertEquals(DebugInfo(listOf(decision), listOf(steering)), collector.drain())
        assertEquals(DebugInfo(emptyList(), emptyList()), collector.drain())
    }
}
