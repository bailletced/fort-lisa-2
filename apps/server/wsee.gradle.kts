// Stream G's WSEE wiring (ADR 0006, ADR 0015), applied by build.gradle.kts, which owns the integrationTest source set
// and task. WSEE's Maven repository is declared in settings.gradle.kts (FAIL_ON_PROJECT_REPOS), filtered to the
// net.worldseed.multipart group.

// 13.0.4 is built against Minestom 2026.07.22-26.2 (compileOnly); ADR 0015 records how it runs on the pinned one.
val wsee = "net.worldseed.multipart:WorldSeedEntityEngine:13.0.4"

dependencies {
    "implementation"(wsee)
    "integrationTestImplementation"(wsee)
}
