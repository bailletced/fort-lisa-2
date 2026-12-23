package fortlisa.architecture

import com.lemonappdev.konsist.api.Konsist
import com.lemonappdev.konsist.api.verify.assertFalse
import kotlin.test.Test

/** The textual guard of docs/engine.md §3.2: catches what detekt cannot see without an import. */
class DomainDeterminismTest {
    @Test
    fun `domain sources use no forbidden API outside EngineMath`() {
        Konsist.scopeFromDirectory("battle/domain/src/main").files
            .filter { it.name != "EngineMath" }
            .assertFalse { FORBIDDEN_TEXT.containsMatchIn(it.text) }
    }

    companion object {
        /** \b keeps `EngineMath.` from matching. */
        val FORBIDDEN_TEXT = Regex(
            """\b(Math|StrictMath|System|Thread)\.|\bprint(ln)?\(|\b(HashMap|HashSet)(<[^>]*>)?\(""",
        )
    }
}
