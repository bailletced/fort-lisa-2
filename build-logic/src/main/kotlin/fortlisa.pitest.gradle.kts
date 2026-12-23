// Mutation testing (ADR 0017, docs/test-strategy.md §Mutation testing).
import info.solidsoft.gradle.pitest.PitestPluginExtension
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins { id("info.solidsoft.pitest") }

val libs = the<VersionCatalogsExtension>().named("libs")
val moduleId = path.trim(':') // e.g. battle:domain
val modulePackage = "fortlisa." + moduleId.replace(':', '.')
// One excluded class pattern per line, '#' starts a comment: each exclusion states its reason.
val exclusionsFile = layout.settingsDirectory.file("config/pitest/${moduleId.replace(':', '-')}.txt").asFile
val exclusions = if (exclusionsFile.exists()) {
    exclusionsFile.readLines().map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
} else {
    emptyList()
}

configure<PitestPluginExtension> {
    pitestVersion.set(libs.findVersion("pitest").get().requiredVersion)
    junit5PluginVersion.set(libs.findVersion("pitest-junit5").get().requiredVersion)
    targetClasses.set(listOf("$modulePackage.*"))
    excludedClasses.set(exclusions)
    // Bytecode noise, not behaviour (config/pitest/README.md): Kotlin null-check intrinsics, property accessors and
    // the members a data class generates.
    avoidCallsTo.set(listOf("kotlin.jvm.internal"))
    excludedMethods.set(listOf("get*", "component*", "copy", $$"copy$default", "equals", "hashCode", "toString"))
    mutationThreshold.set(90)
    timestampedReports.set(false)
    failWhenNoMutations.set(false)
    outputFormats.set(listOf("HTML", "XML"))
    threads.set(4)
}
