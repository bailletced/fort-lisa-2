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
// The tests see the server's internal declarations, as the `test` source set would.
kotlin.target.compilations.named("integrationTest") {
    associateWith(kotlin.target.compilations.getByName("main"))
}

val integrationTestTask = tasks.register<Test>("integrationTest") {
    group = "verification"
    description = "Server integration and performance tests (net.minestom:testing)."
    testClassesDirs = integrationTest.output.classesDirs
    classpath = integrationTest.runtimeClasspath
    shouldRunAfter(tasks.test)
    // Minestom asserts that players are created on virtual threads, except inside tests (TestConnection.connect).
    systemProperty("minestom.inside-test", "true")
    // Scenario content and goldens are read from data/ at the repository root: editing them must rerun the tests.
    inputs.files(layout.settingsDirectory.dir("data").asFileTree)
        .withPropertyName("content")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    // So are the models of stream H (WSEE tests, ServerPerfTest).
    inputs.files(layout.settingsDirectory.dir("assets/models").asFileTree)
        .withPropertyName("models")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}

// Kover depends on every Test task it instruments, which would pull integrationTest into `check`.
kover { currentProject { instrumentation { disabledForTestTasks.add(integrationTestTask.name) } } }

// The engine version recorded in traces and replays is gradle.properties' `version` (docs/data-formats.md §Empreintes).
val engineVersion = version.toString()
tasks.named<JavaExec>("run") {
    systemProperty("fortlisa.version", engineVersion)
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
    implementation(libs.slf4j.api)
    implementation(libs.koin.core)
    runtimeOnly(libs.logback.classic)

    "integrationTestImplementation"(project(":battle:domain"))
    "integrationTestImplementation"(project(":battle:application"))
    "integrationTestImplementation"(project(":battle:infra-content"))
    "integrationTestImplementation"(project(":battle:infra-trace"))
    "integrationTestImplementation"(testFixtures(project(":battle:application")))
    "integrationTestImplementation"(libs.minestom)
    "integrationTestImplementation"(libs.minestom.testing)
    "integrationTestImplementation"(libs.koin.core)
    "integrationTestImplementation"(platform(libs.junit.bom))
    "integrationTestImplementation"(kotlin("test-junit5"))
    "integrationTestRuntimeOnly"(libs.junit.jupiter)
    "integrationTestRuntimeOnly"(libs.junit.platform.launcher)
}

// Stream G's WSEE wiring lives in its own file, applied only once it exists (ADR 0006).
if (file("wsee.gradle.kts").exists()) apply(from = "wsee.gradle.kts")
