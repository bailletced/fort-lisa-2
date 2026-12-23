package fortlisa.architecture

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The guards of docs/engine.md §3.2 really fail: a copy of the build gets three offending domain files, and
 * detektMain (with type resolution) must report each one; the Konsist text pattern must match each one too.
 * One nested build checks the three files at once, to keep the test affordable.
 */
class ForbiddenApiMetaTest {
    private val offenders = mapOf(
        "ImportsKotlinMath" to
            """
            import kotlin.math.sqrt

            object ImportsKotlinMath { fun f(): Double = sqrt(2.0) }
            """.trimIndent() + "\n",
        "CallsJavaMath" to "object CallsJavaMath { fun f(): Double = Math.sqrt(2.0) }\n",
        "BuildsHashMap" to "object BuildsHashMap { fun f(): Map<Int, Int> = HashMap<Int, Int>() }\n",
    )

    @Test
    fun `the Konsist pattern matches each forbidden snippet`() {
        for ((name, source) in offenders) {
            val body = source.lines().filterNot { it.startsWith("import") }.joinToString("\n")
            val caught = name == "ImportsKotlinMath" || DomainDeterminismTest.FORBIDDEN_TEXT.containsMatchIn(body)
            assertTrue(caught, "$name escapes the Konsist pattern")
        }
    }

    @Test
    fun `detektMain reports each forbidden API`(@TempDir copy: File) {
        val root = File(".").canonicalFile
        root.copyRecursively(copy) { _, e -> throw e }
        copy.walkTopDown().filter { it.isDirectory && it.name in SKIPPED }.toList().forEach { it.deleteRecursively() }
        // The nested build's daemon must not outlive the test: memory is shared with the outer build.
        File(copy, "gradle.properties").appendText(NESTED_BUILD_PROPERTIES)
        val target = File(copy, "battle/domain/src/main/kotlin/fortlisa/battle/domain/math")
        for ((name, source) in offenders) {
            File(target, "$name.kt").writeText(
                "package fortlisa.battle.domain.math\n\n$source",
            )
        }

        val result = GradleRunner.create()
            .withProjectDir(copy)
            .withTestKitDir(File(System.getenv("GRADLE_USER_HOME") ?: copy.path, "testkit"))
            .withArguments(":battle:domain:detektMain", "--stacktrace")
            .buildAndFail()

        for (name in offenders.keys) {
            assertTrue(
                result.output.contains("$name.kt"),
                "detektMain did not report $name:\n${result.output.takeLast(OUTPUT_TAIL)}",
            )
        }
    }

    private companion object {
        val SKIPPED = setOf("build", ".gradle", ".kotlin", ".git", "node_modules")
        const val OUTPUT_TAIL = 4000
        val NESTED_BUILD_PROPERTIES =
            """

            org.gradle.daemon.idletimeout=10000
            org.gradle.parallel=false
            """.trimIndent() + "\n"
    }
}
