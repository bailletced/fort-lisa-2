package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import kotlin.test.Test

/**
 * Textual guards of docs/engine.md §3.2. They ban every member of Math, System and Thread, not only those listed in
 * domain.yml, catch fully qualified calls that no import reveals, and work without type resolution.
 */
class DomainDeterminismTest {
    private val domainFiles = Konsist.scopeFromDirectory("battle/domain/src/main").files

    @Test
    fun `domain sources use no forbidden API outside EngineMath`() {
        domainFiles.filter { it.name != "EngineMath" }.assertFalse { FORBIDDEN_TEXT.containsMatchIn(it.text) }
    }

    @Test
    fun `EngineMath calls StrictMath and nothing else that is forbidden`() {
        // `\bMath\.` cannot match inside `StrictMath.`: there is no word boundary between `t` and `M`.
        domainFiles.filter { it.name == "EngineMath" }.assertFalse { ENGINE_MATH_FORBIDDEN.containsMatchIn(it.text) }
    }

    @Test
    fun `domain sources name no forbidden package in full`() {
        domainFiles.assertFalse { file ->
            file.text.lines().any {
                !it.startsWith("import ") &&
                    QUALIFIED.containsMatchIn(
                        it,
                    )
            }
        }
    }

    companion object {
        /** The canonical pattern of engine.md §3.2; `\b` keeps `EngineMath.` from matching. */
        val FORBIDDEN_TEXT = Regex(
            """\b(Math|StrictMath|System|Thread)\.|\bprint(ln)?\(|\b(HashMap|HashSet)(<[^>]*>)?\(""",
        )
        val ENGINE_MATH_FORBIDDEN = Regex("""\b(Math|System|Thread)\.|\bprint(ln)?\(|\b(HashMap|HashSet)(<[^>]*>)?\(""")

        /** §3.2 packages, plus clock APIs that §3.1 rules out, written in code (imports are detekt's job). */
        val QUALIFIED = Regex(
            """\b(kotlin\.(math|random|io|concurrent|system|time)|java\.(time|io|nio|util\.concurrent)|""" +
                """kotlinx\.(coroutines|serialization)|net\.minestom)\.|\bjava\.util\.(Random|HashMap|HashSet)\b""",
        )
    }
}
