// Conventions of every Kotlin module (docs/tooling.md, ADR 0019).
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("dev.detekt")
    id("org.jetbrains.kotlinx.kover")
    id("com.autonomousapps.dependency-analysis")
}

val libs = the<VersionCatalogsExtension>().named("libs")
fun lib(alias: String) = libs.findLibrary(alias).get()
val repoRoot = layout.settingsDirectory

group = "dev.fortlisa"

kotlin {
    jvmToolchain(25)
    compilerOptions {
        allWarningsAsErrors.set(true)
        progressiveMode.set(true)
    }
}

dependencies {
    "testImplementation"(platform(lib("junit-bom")))
    "testImplementation"(kotlin("test"))
    "testRuntimeOnly"(lib("junit-jupiter"))
    "testRuntimeOnly"(lib("junit-platform-launcher"))
    "detektPlugins"(lib("detekt-ktlint-wrapper"))
}

val requireModels = providers.gradleProperty("requireModels").getOrElse("false")

// Paths such as data/ are relative to the repository root (docs/data-formats.md §Règles communes).
tasks.withType<Test>().configureEach {
    useJUnitPlatform()
    workingDir = repoRoot.asFile
    systemProperty("requireModels", requireModels)
}
tasks.withType<JavaExec>().configureEach {
    workingDir = repoRoot.asFile
    systemProperty("requireModels", requireModels)
}

detekt {
    buildUponDefaultConfig.set(true)
    parallel.set(true)
    config.setFrom(repoRoot.file("config/detekt/detekt.yml"))
    // `./gradlew detektMain detektTest -PdetektAutoCorrect` applies the ktlint fixes in place.
    autoCorrect.set(providers.gradleProperty("detektAutoCorrect").isPresent)
}

// detektMain/detektTest/detektTestFixtures (with type resolution) supersede the plain `detekt` task.
val detektTasks = tasks.withType<dev.detekt.gradle.Detekt>().matching { it.name != "detekt" }
tasks.named("detekt") { enabled = false }
tasks.named("check") { dependsOn(detektTasks) }

tasks.register("qa") {
    group = "verification"
    description = "Static analysis of this module (detekt with type resolution)."
    dependsOn(detektTasks)
}
