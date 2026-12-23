// Root project: aggregated coverage, dependency health, and the qa/docCheck/infraLint tasks.
plugins {
    base
    id("org.jetbrains.kotlinx.kover")
    id("com.autonomousapps.dependency-analysis")
}

dependencyAnalysis {
    issues { all { onAny { severity("fail") } } }
}

val docCheck = tasks.register<Exec>("docCheck") {
    group = "verification"
    description = "Feature pages cite only classes that exist (scripts/doc-check.sh)."
    commandLine("bash", "scripts/doc-check.sh")
}

val infraLint = tasks.register<Exec>("infraLint") {
    group = "verification"
    description = "shellcheck, hadolint, actionlint, gitleaks (scripts/lint-infra.sh)."
    commandLine("bash", "scripts/lint-infra.sh")
}

tasks.register("qa") {
    group = "verification"
    description = "Static analysis only (docs/tooling.md §Tâches Gradle)."
    // `./gradlew qa` also runs the `qa` task of every Kotlin module (detekt; Konsist for :architecture-tests), declared by fortlisa.kotlin-jvm.
    dependsOn(docCheck, infraLint, "buildHealth")
}

tasks.named("check") { dependsOn(docCheck, infraLint, "buildHealth") }
