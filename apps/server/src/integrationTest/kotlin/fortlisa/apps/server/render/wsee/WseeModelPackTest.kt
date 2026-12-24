package fortlisa.apps.server.render.wsee

import org.junit.jupiter.api.Test
import java.nio.file.Files
import kotlin.test.assertTrue

class WseeModelPackTest {
    /** ConvertedModels' output is WseeModelPack.load's: converting assets/models once more would only cost ~10 s. */
    @Test
    fun `the converted resource pack carries the pack mcmeta the 26_4_1 client needs`() {
        val packMcmeta = Files.readString(ConvertedModels.dir.resolve("resourcepack/pack.mcmeta"))

        assertTrue(""""min_format": [104, 0]""" in packMcmeta && """"max_format": [104, 0]""" in packMcmeta, packMcmeta)
    }
}
