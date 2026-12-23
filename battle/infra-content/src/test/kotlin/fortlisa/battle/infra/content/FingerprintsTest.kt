package fortlisa.battle.infra.content

import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

/** data-formats.md §Empreintes. */
class FingerprintsTest {
    @TempDir
    lateinit var root: Path

    private fun catalog() = YamlContentCatalog(
        root,
        ModelValidator(root.resolve("models"), requireModels = false, warn = {}),
    )

    @Test
    fun `a file fingerprint is the SHA-256 of its raw bytes, in lowercase hex`() {
        // FIPS 180-2 test vector for "abc".
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            Sha256.ofFile("abc".toByteArray()),
        )
    }

    @Test
    fun `the content fingerprint hashes path, NUL, bytes, NUL for each unit file sorted by path`() {
        // printf 'units/a.yaml\0A\0units/b.yaml\0B\0' | shasum -a 256
        val expected = "67a0a4d03b2e2fd9c3439fa25e52962d1797c7d29e049a0c71b05e03586e898a"

        val fingerprint = Sha256.ofContent(
            listOf("units/b.yaml" to "B".toByteArray(), "units/a.yaml" to "A".toByteArray()),
        )

        assertEquals(expected, fingerprint)
    }

    @Test
    fun `a resolved scenario carries the fingerprints of its arena, its scenario and every unit file`() {
        ContentFiles.write(root)

        val fingerprints = catalog().resolve("duel").fingerprints

        assertEquals(Sha256.ofFile(root.resolve("arenas/flat-small.yaml").readBytes()), fingerprints.arenaSha256)
        assertEquals(Sha256.ofFile(root.resolve("scenarios/duel.yaml").readBytes()), fingerprints.scenarioSha256)
        val units = listOf("units/footman.yaml", "units/troll.yaml").map { it to root.resolve(it).readBytes() }
        assertEquals(Sha256.ofContent(units), fingerprints.contentSha256)
    }

    @Test
    fun `a comment changed in a unit file changes the content fingerprint only`() {
        ContentFiles.write(root)
        val before = catalog().resolve("duel").fingerprints

        ContentFiles.write(root, "units/troll.yaml" to ContentFiles.TROLL + "\n# rebalanced")
        val after = catalog().resolve("duel").fingerprints

        assertNotEquals(before.contentSha256, after.contentSha256)
        assertEquals(before.arenaSha256, after.arenaSha256)
        assertEquals(before.scenarioSha256, after.scenarioSha256)
    }

    @Test
    fun `a unit file no scenario uses still enters the content fingerprint`() {
        ContentFiles.write(root)
        val before = catalog().resolve("duel").fingerprints

        ContentFiles.write(root, "units/pikeman.yaml" to ContentFiles.FOOTMAN.replace("id: footman", "id: pikeman"))
        val after = catalog().resolve("duel").fingerprints

        assertNotEquals(before.contentSha256, after.contentSha256)
    }
}
