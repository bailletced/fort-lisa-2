package fortlisa.battle.infra.content

import java.security.MessageDigest

/** Fingerprints of data-formats.md §Empreintes, as lowercase hexadecimal. */
internal object Sha256 {
    private const val SEPARATOR = 0

    /** Arena and scenario: the raw bytes of the file. */
    fun ofFile(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHexString()

    /** Content: for each unit file sorted by path, `path + 0x00 + bytes + 0x00` ([files] are (path, bytes) pairs). */
    fun ofContent(files: List<Pair<String, ByteArray>>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        for ((path, bytes) in files.sortedBy { it.first }) {
            digest.update(path.toByteArray(Charsets.UTF_8))
            digest.update(SEPARATOR.toByte())
            digest.update(bytes)
            digest.update(SEPARATOR.toByte())
        }
        return digest.digest().toHexString()
    }
}
