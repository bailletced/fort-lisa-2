plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    // C4 exposes domain types (UnitView, UnitDef, BattleEvent). Stream F adds application, Minestom and logging.
    api(project(":battle:domain"))
}

// Stream G's WSEE wiring lives in its own file, applied only once it exists (ADR 0006).
if (file("wsee.gradle.kts").exists()) apply(from = "wsee.gradle.kts")
