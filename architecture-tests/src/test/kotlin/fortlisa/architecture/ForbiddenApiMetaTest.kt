package fortlisa.architecture

import org.gradle.testkit.runner.GradleRunner
import org.junit.jupiter.api.io.TempDir
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * The guards of docs/engine.md §3.2 really fail. A copy of the build gets offending domain files, and detektMain
 * (with type resolution) must report each one under the expected rule. One nested build checks them all at once,
 * to keep the test affordable.
 */
class ForbiddenApiMetaTest {
    /** textGuard: the Konsist pattern of engine.md §3.2 must match the body too. */
    private class Offender(
        val name: String,
        val body: String,
        val rule: String,
        val imports: String = "",
        val textGuard: Boolean = true,
    )

    private val offenders = listOf(
        Offender(
            "ImportsKotlinMath",
            "object ImportsKotlinMath { fun f(): Double = sqrt(2.0) }",
            "ForbiddenImport",
            "import kotlin.math.sqrt",
            textGuard = false,
        ),
        Offender("CallsJavaMath", "object CallsJavaMath { fun f(): Double = Math.sqrt(2.0) }", "ForbiddenMethodCall"),
        Offender(
            "BuildsHashMap",
            "object BuildsHashMap { fun f(): Map<Int, Int> = HashMap<Int, Int>() }",
            "ForbiddenMethodCall",
        ),
        // A default-imported extension hiding kotlin.random.Random.Default: only detekt sees it.
        Offender(
            "ShufflesList",
            "object ShufflesList { fun f() = listOf(1, 2).shuffled() }",
            "ForbiddenMethodCall",
            textGuard = false,
        ),
        // No `Thread.` text here: only detekt (type resolution) catches a thread built with a lambda.
        Offender(
            "StartsThread",
            "object StartsThread { fun f() = Thread { }.start() }",
            "ForbiddenMethodCall",
            textGuard = false,
        ),
    )

    @Test
    fun `the Konsist pattern for fully qualified names matches what no import reveals`() {
        val qualified = listOf(
            "kotlin.math.sin(1.0)",
            "java.util.Random(1)",
            "kotlin.random.Random.nextInt()",
            "java.time.Instant.now()",
        )

        for (call in qualified) {
            assertTrue(
                DomainDeterminismTest.QUALIFIED.containsMatchIn(call),
                "$call escapes the pattern",
            )
        }
    }

    @Test
    fun `the apps guard catches the aggregate and the core, not the other api types`() {
        val reached = listOf("import fortlisa.battle.domain.api.Match", "val w: fortlisa.battle.domain.core.World")
        val allowed = listOf(
            "import fortlisa.battle.domain.api.MatchView",
            "import fortlisa.battle.domain.api.MatchResult",
        )

        for (line in reached) assertTrue(LayersTest.ENGINE_INTERNALS.containsMatchIn(line), "$line escapes the guard")
        for (line in allowed) assertTrue(!LayersTest.ENGINE_INTERNALS.containsMatchIn(line), "$line is wrongly refused")
    }

    @Test
    fun `the Konsist pattern matches each forbidden call written in the code`() {
        for (offender in offenders.filter { it.textGuard }) {
            assertTrue(
                DomainDeterminismTest.FORBIDDEN_TEXT.containsMatchIn(offender.body),
                "${offender.name} escapes the pattern",
            )
        }
    }

    @Test
    fun `detektMain reports each forbidden API under its rule`(@TempDir copy: File) {
        val root = File(".").canonicalFile
        root.walkTopDown().onEnter { it.name !in SKIPPED }.filter { it.isFile }.forEach {
            it.copyTo(File(copy, it.relativeTo(root).path))
        }
        // The nested build's daemon must not outlive the test: memory is shared with the outer build.
        File(copy, "gradle.properties").appendText(NESTED_BUILD_PROPERTIES)
        val target = File(copy, "battle/domain/src/main/kotlin/fortlisa/battle/domain/math")
        for (o in offenders) {
            val source = listOf(PACKAGE, o.imports, o.body).joinToString("\n\n", postfix = "\n")
            File(target, "${o.name}.kt").writeText(source)
        }

        val output = GradleRunner.create()
            .withProjectDir(copy)
            .withTestKitDir(File(System.getenv("GRADLE_USER_HOME") ?: copy.path, "testkit"))
            .withArguments(":battle:domain:detektMain")
            .buildAndFail()
            .output

        for (o in offenders) {
            val reported = output.lines().any { "${o.name}.kt" in it && "[${o.rule}]" in it }
            assertTrue(reported, "detektMain did not report ${o.name} as ${o.rule}:\n${output.takeLast(OUTPUT_TAIL)}")
        }
    }

    private companion object {
        val SKIPPED = setOf("build", ".gradle", ".kotlin", ".git", "node_modules")
        const val OUTPUT_TAIL = 4000
        const val PACKAGE = "package fortlisa.battle.domain.math"
        val NESTED_BUILD_PROPERTIES =
            """

            org.gradle.daemon.idletimeout=10000
            org.gradle.parallel=false
            org.gradle.workers.max=1
            org.gradle.jvmargs=-Xmx768m -Dfile.encoding=UTF-8
            kotlin.daemon.jvmargs=-Xmx512m
            """.trimIndent() + "\n"
    }
}
