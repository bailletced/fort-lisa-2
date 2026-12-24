package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import kotlin.test.Test
import kotlin.test.assertEquals

/** Package and import boundaries of docs/architecture.md §Garde-fous (the Gradle graph enforces module direction). */
class LayersTest {
    /** Main sources of each module and the packages docs/tooling.md §Arborescence allows there. */
    private val allowedPackages = mapOf(
        "battle/domain/src/main" to
            listOf(
                "api", "def", "core", "rule", "math", "random",
                "hash", "tuning", "combat", "movement", "spatial", "nav",
            ).map { "fortlisa.battle.domain.$it" },
        "battle/application/src/main" to
            listOf("reader", "port", "replay", "session", "usecase").map { "fortlisa.battle.application.$it" },
        "battle/infra-content/src/main" to listOf("fortlisa.battle.infra.content"),
        "battle/infra-trace/src/main" to listOf("fortlisa.battle.infra.trace"),
        "apps/cli/src/main" to listOf("fortlisa.apps.cli"),
        "apps/server/src/main" to listOf("fortlisa.apps.server"),
    )

    @Test
    fun `main sources live in the packages of docs tooling md`() {
        for ((directory, packages) in allowedPackages) {
            val files = Konsist.scopeFromProject().files.filter { it.path.contains("/$directory/") }
            val misplaced = files.filterNot { file ->
                val pkg = file.packagee?.name.orEmpty()
                packages.any { pkg == it || pkg.startsWith("$it.") }
            }
            assertEquals(emptyList(), misplaced.map { it.path }, "misplaced files under $directory")
        }
    }

    @Test
    fun `the domain imports nothing of fortlisa outside itself`() {
        Konsist.scopeFromDirectory("battle/domain/src/main").files.assertFalse { file ->
            file.imports.any { it.name.startsWith("fortlisa.") && !it.name.startsWith(DOMAIN) }
        }
    }

    /** Both rules of architecture.md §Garde-fous: apps never reach Match or core, renderers never reach core. */
    @Test
    fun `apps never reach the aggregate nor the engine core, imported or written in full`() {
        Konsist.scopeFromDirectory("apps").files.assertFalse { file -> ENGINE_INTERNALS.containsMatchIn(file.text) }
    }

    /** ADR 0015: WSEE stays behind WseeRenderer (imported or written in full), so replacing it touches one package. */
    @Test
    fun `only the WSEE renderer package names WSEE`() {
        Konsist.scopeFromProject().files
            .filterNot { WSEE_PACKAGE_DIRECTORY.containsMatchIn(it.path) }
            .assertFalse { file -> WSEE.containsMatchIn(file.text) }
    }

    /** ADR 0022: Koin is a tool of the composition roots; battle and every other module stay framework-free. */
    @Test
    fun `only the apps name Koin`() {
        Konsist.scopeFromProject().files
            .filterNot { APPS_DIRECTORY.containsMatchIn(it.path) }
            .assertFalse { file -> KOIN.containsMatchIn(file.text) }
    }

    companion object {
        private const val DOMAIN = "fortlisa.battle.domain."
        private val WSEE = Regex("""\bnet\.worldseed\.""")
        private val WSEE_PACKAGE_DIRECTORY =
            Regex("""/apps/server/src/[^/]+/kotlin/fortlisa/apps/server/render/wsee/""")
        private val KOIN = Regex("""\borg\.koin\b""")
        private val APPS_DIRECTORY = Regex("""/apps/(cli|server)/src/""")
        val ENGINE_INTERNALS = Regex("""\bfortlisa\.battle\.domain\.(core\b|api\.Match\b)""")
    }
}
