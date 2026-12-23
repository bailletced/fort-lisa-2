package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Package and import boundaries of docs/architecture.md §Garde-fous (the Gradle graph enforces module direction). */
class LayersTest {
    /** Main sources of each module and the packages docs/tooling.md §Arborescence allows there. */
    private val allowedPackages = mapOf(
        "battle/domain/src/main" to
            listOf("api", "def", "core", "rule", "math", "random", "hash", "tuning")
                .plus(listOf("combat", "movement", "spatial", "nav"))
                .map { "fortlisa.battle.domain.$it" },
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
            kotlin.test.assertEquals(emptyList(), misplaced.map { it.path }, "misplaced files under $directory")
        }
    }

    @Test
    fun `the domain imports nothing of fortlisa outside itself`() {
        Konsist.scopeFromDirectory("battle/domain/src/main").files.assertFalse { file ->
            file.imports.any { it.name.startsWith("fortlisa.") && !it.name.startsWith(DOMAIN) }
        }
    }

    @Test
    fun `apps never reach the aggregate nor the engine core, imported or written in full`() {
        Konsist.scopeFromDirectory("apps").files.assertFalse { file -> ENGINE_INTERNALS.containsMatchIn(file.text) }
    }

    @Test
    fun `renderers never import the engine core`() {
        Konsist.scopeFromDirectory("apps/server").files
            .filter { it.packagee?.name.orEmpty().startsWith("fortlisa.apps.server.render") }
            .assertTrue { file -> file.imports.none { it.name.startsWith(CORE) } }
    }

    private companion object {
        const val DOMAIN = "fortlisa.battle.domain."
        const val CORE = "fortlisa.battle.domain.core"
        val ENGINE_INTERNALS = Regex("""\bfortlisa\.battle\.domain\.(core\b|api\.Match\b)""")
    }
}
