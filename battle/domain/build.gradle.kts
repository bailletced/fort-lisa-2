import dev.detekt.gradle.Detekt

plugins {
    id("fortlisa.kotlin-jvm")
    id("fortlisa.pitest")
    `java-test-fixtures`
}

// engine.md §3.2: the forbidden-API rules apply to the engine's main sources only.
tasks.named<Detekt>("detektMain") {
    config.setFrom(
        layout.settingsDirectory.file("config/detekt/detekt.yml"),
        layout.settingsDirectory.file("config/detekt/domain.yml"),
    )
}
