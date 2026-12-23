plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    testImplementation(libs.konsist)
    testImplementation(gradleTestKit())
}

// Konsist and ForbiddenApiMetaTest are static analysis: qa runs them (docs/tooling.md §Tâches Gradle).
tasks.named("qa") { dependsOn("test") }
