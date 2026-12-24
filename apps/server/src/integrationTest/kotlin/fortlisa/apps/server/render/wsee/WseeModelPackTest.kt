package fortlisa.apps.server.render.wsee

import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.assertTrue

class WseeModelPackTest {
    @Test
    fun `the converted resource pack carries the pack mcmeta the 26_4_1 client needs`(@TempDir outputDir: Path) {
        WseeModelPack.load(Path.of("assets/models"), outputDir)

        val packMcmeta = Files.readString(outputDir.resolve("resourcepack/pack.mcmeta"))
        assertTrue(""""min_format": [104, 0]""" in packMcmeta && """"max_format": [104, 0]""" in packMcmeta, packMcmeta)
    }
}
