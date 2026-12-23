// Mutation testing (ADR 0017, docs/test-strategy.md §Mutation testing).
import info.solidsoft.gradle.pitest.PitestPluginExtension
import org.gradle.api.artifacts.VersionCatalogsExtension

plugins { id("info.solidsoft.pitest") }

val libs = the<VersionCatalogsExtension>().named("libs")
val modulePackage = "fortlisa." + path.trim(':').replace(':', '.').replace("-", "")
// One excluded class pattern per line, '#' starts a comment: each exclusion states its reason.
val exclusionsFile = layout.settingsDirectory.file("config/pitest/${path.trim(':').replace(':', '-')}.txt").asFile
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
    mutationThreshold.set(90)
    timestampedReports.set(false)
    failWhenNoMutations.set(false)
    outputFormats.set(listOf("HTML", "XML"))
    threads.set(4)
}
