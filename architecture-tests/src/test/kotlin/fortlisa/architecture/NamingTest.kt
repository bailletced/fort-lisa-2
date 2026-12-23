package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertTrue
import kotlin.test.Test
import kotlin.test.assertEquals

/** Naming conventions of docs/architecture.md §Garde-fous and the conventions skill. */
class NamingTest {
    private val production = Konsist.scopeFromProduction()

    @Test
    fun `invariants are Rule classes in a rule package`() {
        production.classes().filter { it.name.endsWith("Rule") }.assertTrue { it.resideInPackage("..rule..") }
        production.interfaces().filter { it.name.endsWith("Rule") }.assertTrue { it.resideInPackage("..rule..") }
    }

    @Test
    fun `read ports are Reader or Catalog interfaces in reader`() {
        production.interfaces().filter { it.name.endsWith("Reader") || it.name.endsWith("Catalog") }
            .assertTrue { it.resideInPackage("fortlisa.battle.application.reader") }
    }

    @Test
    fun `write ports live in port`() {
        production.interfaces().filter { it.name.endsWith("Writer") || it.name.endsWith("Sink") }
            .assertTrue { it.resideInPackage("fortlisa.battle.application.port") }
    }

    @Test
    fun `no class is named Impl, Manager, Helper or Util`() {
        val names = Konsist.scopeFromProject().let { scope ->
            scope.classes().map { it.name } + scope.interfaces().map { it.name } + scope.objects().map { it.name }
        }
        val offenders = names.filter { name -> BANNED_SUFFIXES.any { name.endsWith(it) } }
        assertEquals(emptyList(), offenders, "names that say nothing about the domain")
    }

    private companion object {
        val BANNED_SUFFIXES = listOf("Impl", "Manager", "Helper", "Util", "Utils")
    }
}
