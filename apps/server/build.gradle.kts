plugins {
    id("fortlisa.kotlin-jvm")
    application
}

application { mainClass.set("fortlisa.apps.server.MainKt") }

// Server integration and performance tests (docs/test-strategy.md, Integration/Server): Minestom's in-process
// environment (ADR 0007). Not part of `check`: `./gradlew :apps:server:integrationTest`, and the 100v100
// measurements tagged `perf` (ADR 0013 gate) apart: `./gradlew :apps:server:perfTest`, run by CI on every PR.
val integrationTest: SourceSet = sourceSets.create("integrationTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}
// The tests see the server's internal declarations, as the `test` source set would.
kotlin.target.compilations.named("integrationTest") {
    associateWith(kotlin.target.compilations.getByName("main"))
}

// Two 100v100 battles each: kept out of the local loop (integrationTest is in every server change's DoD).
val perfTag = "perf"

// Minutes of ever larger battles, on demand only: `make stress`.
val stressTag = "stress"

/**
 * Minestom ticks every entity, and each bone of a model is one: about 40 000 for 2000 units, which cost its single
 * default thread 3 ms per tick. Several threads share the chunks.
 */
fun JavaForkOptions.entityThreads() {
    systemProperty("minestom.dispatcher-threads", "4")
}

fun Test.serverTests() {
    group = "verification"
    testClassesDirs = integrationTest.output.classesDirs
    classpath = integrationTest.runtimeClasspath
    // Minestom asserts that players are created on virtual threads, except inside tests (TestConnection.connect).
    systemProperty("minestom.inside-test", "true")
    entityThreads()
    // Scenario content and goldens are read from data/ at the repository root: editing them must rerun the tests.
    inputs.files(layout.settingsDirectory.dir("data").asFileTree)
        .withPropertyName("content")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // So are the models of the units and of the held weapons (WSEE tests, HeldWeaponTest, ServerPerfTest).
    inputs.files(layout.settingsDirectory.dir("assets").asFileTree)
        .withPropertyName("models")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

val integrationTestTask = tasks.register<Test>("integrationTest") {
    description = "Server integration tests (net.minestom:testing), without the performance measurements."
    serverTests()
    useJUnitPlatform { excludeTags(perfTag, stressTag) }
    // A test player's first connection loads and lights every chunk of its view: about 1.2 s at Minestom's default
    // of 8 (289 chunks), 0.2 s at 2 (25), for each of the ~30 ServerHarness tests. No test reads the chunks sent to
    // its players; the entity view distance, which decides who views a unit, stays at its default. perfTest keeps
    // the defaults of `make server`.
    systemProperty("minestom.chunk-view-distance", "2")
    // One fork: each fork would convert the WSEE models again (ConvertedModels, ~10 s); two measured slower, 34 s
    // against 24 s for the whole task.
    shouldRunAfter(tasks.test)
}

val perfTestTask = tasks.register<Test>("perfTest") {
    description = "Server performance measurements, stress-100v100 against the ADR 0013 gate."
    serverTests()
    useJUnitPlatform { includeTags(perfTag) }
    shouldRunAfter(integrationTestTask)
}

val stressTestTask = tasks.register<Test>("stressTest") {
    description = "How many units the server holds at 20 TPS (docs/tooling.md §Stress test)."
    serverTests()
    useJUnitPlatform { includeTags(stressTag) }
    // About what `make server` gets, a quarter of Docker's memory: at the 512 MB of a test, the GC would be measured.
    maxHeapSize = "3g"
    val units = providers.gradleProperty("fortlisa.stress.units").orElse("400,600,800,1000,1200")
    val renderer = providers.gradleProperty("fortlisa.stress.renderer").orElse("wsee")
    systemProperty("fortlisa.stress.units", units.get())
    systemProperty("fortlisa.stress.renderer", renderer.get())
    providers.gradleProperty("fortlisa.stress.scenario").orNull?.let { systemProperty("fortlisa.stress.scenario", it) }
    systemProperty("fortlisa.stress.viewer", providers.gradleProperty("fortlisa.stress.viewer").orElse("far").get())
    testLogging.showStandardStreams = true
    doNotTrackState("a measure of this machine, now: never up to date nor cached")
}

// Kover depends on every Test task it instruments, which would pull these tasks into `check`.
kover {
    currentProject {
        instrumentation {
            disabledForTestTasks.addAll(integrationTestTask.name, perfTestTask.name, stressTestTask.name)
        }
    }
}

// The engine version recorded in traces and replays is gradle.properties' `version` (docs/data-formats.md §Empreintes).
val engineVersion = version.toString()
tasks.named<JavaExec>("run") {
    systemProperty("fortlisa.version", engineVersion)
    entityThreads()
    // `./gradlew :apps:server:run -Pfortlisa.scenario=stress-100v100` (the same for `fortlisa.data`).
    for (name in listOf("fortlisa.scenario", "fortlisa.data")) {
        providers.gradleProperty(name).orNull?.let { systemProperty(name, it) }
    }
}

dependencies {
    // An application module: nothing compiles against it, so every dependency is `implementation` (buildHealth).
    implementation(project(":battle:domain"))
    implementation(project(":battle:application"))
    implementation(project(":battle:infra-content"))
    implementation(project(":battle:infra-trace"))
    implementation(libs.minestom)
    implementation(libs.adventure.api)
    implementation(libs.slf4j.api)
    implementation(libs.koin.core)
    implementation(libs.kotlinx.serialization.json)
    runtimeOnly(libs.logback.classic)

    "integrationTestImplementation"(project(":battle:domain"))
    "integrationTestImplementation"(project(":battle:application"))
    "integrationTestImplementation"(project(":battle:infra-content"))
    "integrationTestImplementation"(project(":battle:infra-trace"))
    "integrationTestImplementation"(testFixtures(project(":battle:application")))
    "integrationTestImplementation"(libs.minestom)
    "integrationTestImplementation"(libs.minestom.testing)
    "integrationTestImplementation"(libs.koin.core)
    "integrationTestImplementation"(libs.kotlinx.serialization.json)
    "integrationTestImplementation"(platform(libs.junit.bom))
    "integrationTestImplementation"(kotlin("test-junit5"))
    "integrationTestRuntimeOnly"(libs.junit.jupiter)
    "integrationTestRuntimeOnly"(libs.junit.platform.launcher)
}

// Stream G's WSEE wiring lives in its own file, applied only once it exists (ADR 0006).
if (file("wsee.gradle.kts").exists()) apply(from = "wsee.gradle.kts")
