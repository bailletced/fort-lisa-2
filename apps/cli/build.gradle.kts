plugins { id("fortlisa.kotlin-jvm") }

// Stream D replaces this with `verify data/goldens/*.replay.json` through the CLI (docs/tooling.md §Tâches Gradle).
// Until then there is no golden, and a golden without the CLI that verifies it is an error.
val verifyGoldens = tasks.register("verifyGoldens") {
    group = "verification"
    description = "Verifies every golden replay of data/goldens/ (none before stream D)."
    val goldens = layout.settingsDirectory.dir("data/goldens").asFileTree.matching { include("*.replay.json") }
    inputs.files(goldens)
    doLast {
        check(goldens.isEmpty) { "goldens exist but the CLI that verifies them does not (stream D)" }
    }
}
tasks.named("check") { dependsOn(verifyGoldens) }
