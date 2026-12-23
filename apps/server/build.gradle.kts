plugins {
    id("fortlisa.kotlin-jvm")
    application
}

application { mainClass.set("fortlisa.apps.server.MainKt") }

// Server integration and performance tests (docs/test-strategy.md, Integration/Server): Minestom's in-process
// environment (ADR 0007). Not part of `check`: `./gradlew :apps:server:integrationTest`.
val integrationTest: SourceSet = sourceSets.create("integrationTest") {
    compileClasspath += sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().output
}

val integrationTestTask = tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Server integration and performance tests (net.minestom:testing)."
    testClassesDirs = integrationTest.output.classesDirs
    classpath = integrationTest.runtimeClasspath
    shouldRunAfter(tasks.test)
    // Minestom asserts that players are created on virtual threads, except inside tests (TestConnection.connect).
    systemProperty("minestom.inside-test", "true")
    // ServerPerfTest reads CI to pick its thresholds (ADR 0013).
    environment("CI", providers.environmentVariable("CI").getOrElse("false"))
    // Scenario content is read from data/ at the repository root: editing it must rerun the tests.
    inputs.files(layout.settingsDirectory.dir("data").asFileTree.matching { exclude("goldens/**") })
        .withPropertyName("content")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

dependencies {
    // An application module: nothing compiles against it, so every dependency is `implementation` (buildHealth).
    implementation(project(":battle:domain"))
    implementation(libs.minestom)

    "integrationTestImplementation"(project(":battle:domain"))
    "integrationTestImplementation"(project(":battle:application"))
    "integrationTestImplementation"(project(":battle:infra-content"))
    "integrationTestImplementation"(libs.minestom)
    "integrationTestImplementation"(libs.minestom.testing)
    "integrationTestImplementation"(platform(libs.junit.bom))
    "integrationTestImplementation"(kotlin("test-junit5"))
    "integrationTestRuntimeOnly"(libs.junit.jupiter)
    "integrationTestRuntimeOnly"(libs.junit.platform.launcher)
}

// Stream G's WSEE wiring lives in its own file, applied only once it exists (ADR 0006).
if (file("wsee.gradle.kts").exists()) apply(from = "wsee.gradle.kts")
