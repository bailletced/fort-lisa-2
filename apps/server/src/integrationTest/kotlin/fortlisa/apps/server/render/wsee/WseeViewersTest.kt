package fortlisa.apps.server.render.wsee

import fortlisa.apps.server.ServerHarness
import net.minestom.server.coordinate.Pos
import net.minestom.testing.Env
import net.minestom.testing.EnvTest
import net.worldseed.multipart.model_bones.BoneEntity
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.test.assertTrue

/**
 * ADR 0015 §Conséquences, through FortLisaServer: a joining player becomes a viewer of the WSEE models, a leaving
 * one stops being one. In the WSEE package, the only one that may name WSEE (LayersTest).
 */
@EnvTest
internal class WseeViewersTest {
    @Test
    fun `a joining player sees the models, and a player who left is not given the next ones`(
        env: Env,
        @TempDir packDir: Path,
    ) {
        WseeModelPack.load(Path.of("assets/models"), packDir)
        val harness = ServerHarness(env, hasModel = { true })
        val leaving = env.createConnection().connect(harness.server.instance, Pos(0.0, 100.0, 0.0))
        harness.type("scenario load pikemen-vs-troll")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }
        val seenByBoth = bones(harness).all { harness.player in it.viewers && leaving in it.viewers }

        leaving.remove()
        harness.type("battle reset")
        harness.tickUntil { harness.chatLines().count { it.startsWith("SCENARIO") } == 2 }

        assertTrue(seenByBoth, "both players see the first models")
        assertTrue(bones(harness).isNotEmpty())
        assertTrue(bones(harness).none { leaving in it.viewers }, "the player who left still views new models")
        assertTrue(bones(harness).all { harness.player in it.viewers })
    }

    @Test
    fun `a player who joins after the models are shown sees the existing bones`(env: Env, @TempDir packDir: Path) {
        WseeModelPack.load(Path.of("assets/models"), packDir)
        val harness = ServerHarness(env, hasModel = { true })
        harness.type("scenario load pikemen-vs-troll")
        harness.tickUntil { harness.chatLines().any { it.startsWith("SCENARIO") } }

        val late = env.createConnection().connect(harness.server.instance, Pos(0.0, 100.0, 0.0))
        harness.tick()

        assertTrue(bones(harness).isNotEmpty())
        assertTrue(bones(harness).all { late in it.viewers }, "the late player does not view the shown models")
    }

    private fun bones(harness: ServerHarness) = harness.server.instance.entities.filterIsInstance<BoneEntity>()
}
