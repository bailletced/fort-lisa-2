package fortlisa.apps.server.render

import fortlisa.apps.server.RecordingTraceFiles
import fortlisa.apps.server.ServerHarness
import fortlisa.battle.domain.api.DamageType
import fortlisa.battle.domain.api.Damaged
import fortlisa.battle.domain.api.ProjectileExpired
import net.minestom.server.entity.Entity
import net.minestom.server.entity.EntityType
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import org.junit.jupiter.api.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * Integration/Server: the server shows the archers' arrows (contracts.md C4, ProjectileRenderer), here through the
 * placeholder renderer, ServerHarness having no converted model.
 */
@EnvTest
internal class ServerProjectilesTest {
    @Test
    fun `an archer's shot shows an arrow that flies, then disappears at its impact`(env: Env) {
        val traceFiles = RecordingTraceFiles()
        val harness = ServerHarness(env, traceFiles)
        harness.type("scenario load archers-vs-troll", "trace record on", "battle start")

        harness.tickUntil { arrows(harness).isNotEmpty() }
        val arrow = arrows(harness).first()
        val launchedAt = arrow.position
        harness.tick()
        val oneTickLater = arrow.position
        harness.tickUntil { arrow.isRemoved }
        val lastTick = traceFiles.sinks.single().outputs.last()

        assertNotEquals(launchedAt, oneTickLater, "the arrow does not fly")
        // The troll outlives the first volley: the arrow left at its impact, which hurt it, not by expiring.
        assertTrue(lastTick.events.any { it is Damaged && it.type == DamageType.PIERCE }, "no hit: ${lastTick.events}")
        assertTrue(lastTick.events.none { it is ProjectileExpired }, "expired: ${lastTick.events}")
    }

    private fun arrows(harness: ServerHarness): List<Entity> =
        harness.server.instance.entities.filter { it.entityType == EntityType.ITEM_DISPLAY }
}
