package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.ServerHarness
import net.minestom.server.entity.EntityType
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import net.worldseed.multipart.model_bones.BoneEntity
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertEquals

/**
 * ADR 0015 §Conséquences, through FortLisaServer: with models for some units only, each kind shows the right way, and
 * a reset clears both renderers. The routing rules themselves are FallbackRendererTest's subject.
 */
@EnvTest
internal class WseeFallbackTest {
    @Test
    fun `with a model for the troll only, the troll shows bones, the pikemen wool, and a reset clears both`(
        env: Env,
        @TempDir packDir: Path,
    ) {
        WseeModelPack.load(Path.of("assets/models"), packDir)
        val harness = ServerHarness(env, hasModel = { it.id == "troll" })
        harness.type("scenario load pikemen-vs-troll")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }
        val shownBefore = bones(harness) to blockDisplays(harness)

        harness.type("battle reset")
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } == 2 }

        // pikemen-vs-troll: 5 pikemen in wool; the troll: one entity per displayed bone plus the root, 8 (ADR 0015).
        assertEquals(TROLL_ENTITIES to PIKEMEN, shownBefore)
        assertEquals(shownBefore, bones(harness) to blockDisplays(harness)) // cleared, then shown once again
    }

    private fun bones(harness: ServerHarness) = harness.server.instance.entities.count { it is BoneEntity }

    private fun blockDisplays(harness: ServerHarness) =
        harness.server.instance.entities.count { it.entityType == EntityType.BLOCK_DISPLAY }

    private companion object {
        const val TROLL_ENTITIES = 8
        const val PIKEMEN = 5
    }
}
