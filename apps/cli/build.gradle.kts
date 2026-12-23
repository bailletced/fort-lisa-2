plugins {
    id("fortlisa.kotlin-jvm")
    application
}

dependencies {
    implementation(project(":battle:application"))
    implementation(project(":battle:domain"))
    implementation(project(":battle:infra-content"))
    implementation(project(":battle:infra-trace"))
    implementation(libs.clikt)
    implementation(libs.clikt.core)
    testImplementation(testFixtures(project(":battle:application")))
}

val cliMainClass = "fortlisa.apps.cli.MainKt"

application {
    mainClass.set(cliMainClass)
    applicationName = "cli"
    // clikt's terminal library loads JNA for --help: allow it instead of warning.
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

// engineVersion is the `version` of gradle.properties (docs/data-formats.md §Empreintes).
tasks.processResources {
    val engineVersion = project.version.toString()
    inputs.property("engineVersion", engineVersion)
    filesMatching("**/engine.properties") { expand("version" to engineVersion) }
}

// The acceptance tests play the scenarios of data/ from the repository root: editing content must rerun them.
tasks.test {
    inputs.files(layout.settingsDirectory.dir("data").asFileTree.matching { exclude("goldens/**") })
        .withPropertyName("content")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

val repoRoot = layout.settingsDirectory.asFile
val scenarioFiles = layout.settingsDirectory.dir("data/scenarios").asFileTree.matching { include("*.yaml") }
val goldenFiles = layout.settingsDirectory.dir("data/goldens").asFileTree.matching { include("*.replay.json") }

// docs/tooling.md §Tâches Gradle: `verify data/goldens/*.replay.json`, and every scenario must have its golden.
val verifyGoldens = tasks.register<JavaExec>("verifyGoldens") {
    group = "verification"
    description = "Verifies the golden replay of every scenario of data/scenarios/."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(cliMainClass)
    val scenarios = scenarioFiles
    val goldens = goldenFiles
    val root = repoRoot
    argumentProviders.add(
        CommandLineArgumentProvider { listOf("verify") + goldens.files.map { it.relativeTo(root).path }.sorted() },
    )
    doFirst {
        val goldenNames = goldens.files.map { it.name }.toSet()
        val missing = scenarios.files.map { it.name.removeSuffix(".yaml") }.filter { "$it.replay.json" !in goldenNames }
        check(missing.isEmpty()) { "scenarios without a golden: ${missing.sorted()} (run :apps:cli:regenerateGoldens)" }
    }
}
tasks.named("check") { dependsOn(verifyGoldens) }

// docs/tooling.md §Tâches Gradle: `golden` for each scenario (docs/test-strategy.md §Goldens says when).
val regenerateGoldens = tasks.register("regenerateGoldens") {
    group = "verification"
    description = "Regenerates data/goldens/ from every scenario (docs/test-strategy.md §Goldens)."
}
scenarioFiles.files.map { it.name.removeSuffix(".yaml") }.sorted().forEach { scenarioId ->
    val golden = tasks.register<JavaExec>("golden-$scenarioId") {
        group = "verification"
        description = "Regenerates data/goldens/$scenarioId.replay.json."
        classpath = sourceSets.main.get().runtimeClasspath
        mainClass.set(cliMainClass)
        args("golden", scenarioId)
    }
    regenerateGoldens { dependsOn(golden) }
}

// ADR 0013: stress-100v100, median ms per tick under 0.55 locally, 1.1 when CI=true.
tasks.register<JavaExec>("benchCheck") {
    group = "verification"
    description = "Benchmarks stress-100v100 against the threshold of ADR 0013."
    classpath = sourceSets.main.get().runtimeClasspath
    mainClass.set(cliMainClass)
    args("bench", "--scenario", "stress-100v100")
    val threshold = if (providers.environmentVariable("CI").orNull == "true") 1.1 else 0.55
    val report = layout.buildDirectory.file("bench/stress-100v100.txt")
    outputs.file(report)
    outputs.upToDateWhen { false }
    doFirst { standardOutput = report.get().asFile.apply { parentFile.mkdirs() }.outputStream() }
    doLast {
        val line = report.get().asFile.readLines().last { it.startsWith("BENCH ") }
        val msPerTick = line.substringAfter("ms_per_tick_median=").toDouble()
        logger.lifecycle(line)
        check(msPerTick < threshold) { "$line is not under the ADR 0013 threshold of $threshold ms per tick" }
    }
}
