package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test

/** Package and import boundaries of docs/architecture.md §Garde-fous (the Gradle graph enforces module direction). */
class LayersTest {
    private val domainPackages =
        listOf("api", "def", "core", "rule", "math", "random", "hash", "tuning", "combat", "movement", "spatial", "nav")
            .map { "fortlisa.battle.domain.$it" }
    private val applicationPackages = listOf("reader", "port", "replay", "session", "usecase").map {
        "fortlisa.battle.application.$it"
    }

    @Test
    fun `domain main sources live in the packages of docs tooling md`() {
        Konsist.scopeFromDirectory("battle/domain/src/main").files.assertTrue { file ->
            val pkg = file.packagee?.name.orEmpty()
            domainPackages.any { pkg == it || pkg.startsWith("$it.") }
        }
    }

    @Test
    fun `application main sources live in the packages of docs tooling md`() {
        Konsist.scopeFromDirectory("battle/application/src/main").files.assertTrue { file ->
            file.packagee?.name.orEmpty() in applicationPackages
        }
    }

    @Test
    fun `the domain imports nothing of fortlisa outside itself`() {
        Konsist.scopeFromDirectory("battle/domain/src/main").files.assertFalse { file ->
            file.imports.any { it.name.startsWith("fortlisa.") && !it.name.startsWith("fortlisa.battle.domain.") }
        }
    }

    @Test
    fun `apps never import the aggregate nor the engine core`() {
        Konsist.scopeFromDirectory("apps").files.assertFalse { file ->
            file.imports.any {
                it.name == "fortlisa.battle.domain.api.Match" || it.name.startsWith(
                    "fortlisa.battle.domain.core",
                )
            }
        }
    }

    @Test
    fun `renderers never import the engine core`() {
        Konsist.scopeFromDirectory("apps/server").files
            .filter { it.packagee?.name.orEmpty().startsWith("fortlisa.apps.server.render") }
            .assertFalse { file -> file.imports.any { it.name.startsWith("fortlisa.battle.domain.core") } }
    }
}
