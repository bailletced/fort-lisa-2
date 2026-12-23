// Stream G's WSEE wiring (ADR 0006, ADR 0015), applied by build.gradle.kts. WSEE's Maven repository is declared in
// settings.gradle.kts (FAIL_ON_PROJECT_REPOS), filtered to the net.worldseed.multipart group.
import org.gradle.api.artifacts.VersionCatalogsExtension

val libs = the<VersionCatalogsExtension>().named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()

// Stream F owns the integrationTest source set and task (docs/tooling.md §Tâches Gradle); until it lands, the spike
// declares the same ones, and steps aside as soon as build.gradle.kts defines them.
val sourceSets = the<SourceSetContainer>()
val integrationTest = sourceSets.findByName("integrationTest") ?: sourceSets.create("integrationTest") {
    compileClasspath += sourceSets["main"].output
    runtimeClasspath += sourceSets["main"].output
}
if (tasks.findByName("integrationTest") == null) {
    tasks.register<Test>("integrationTest") {
        group = "verification"
        description = "Server integration and performance tests (net.minestom:testing)."
        testClassesDirs = integrationTest.output.classesDirs
        classpath = integrationTest.runtimeClasspath
        shouldRunAfter("test")
    }
}
// Minestom asserts that players are created on virtual threads, except inside tests (TestConnection.connect).
tasks.named<Test>("integrationTest") { systemProperty("minestom.inside-test", "true") }
// Kover depends on every Test task it instruments, which would pull integrationTest into `check`. A script plugin
// does not see Kover's classes, hence the untyped access to `kover.currentProject.instrumentation`.
extensions.getByName("kover").withGroovyBuilder {
    "currentProject" {
        "instrumentation" { getProperty("disabledForTestTasks").withGroovyBuilder { "add"("integrationTest") } }
    }
}

// 13.0.4 is built against Minestom 2026.07.22-26.2 (compileOnly); ADR 0015 records how it runs on the pinned one.
val wsee = "net.worldseed.multipart:WorldSeedEntityEngine:13.0.4"

// The integration tests see what main sees, as the test source set does.
configurations[integrationTest.implementationConfigurationName].extendsFrom(configurations["implementation"])
configurations[integrationTest.runtimeOnlyConfigurationName].extendsFrom(configurations["runtimeOnly"])

dependencies {
    "implementation"(wsee)
    // WseeRenderer's public API takes Minestom's Instance and Player.
    "api"(lib("minestom"))
    "integrationTestImplementation"(lib("minestom-testing"))
    "integrationTestImplementation"(platform(lib("junit-bom")))
    // kotlin("test") picks its JUnit 5 variant only for the `test` compilation: here it must be named.
    "integrationTestImplementation"(kotlin("test-junit5"))
    "integrationTestRuntimeOnly"(lib("junit-jupiter"))
    "integrationTestRuntimeOnly"(lib("junit-platform-launcher"))
}
