// ADR 0018: Gradle runs only in the dev container (or during an IDE sync).
val inContainer = providers.environmentVariable("FORTLISA_CONTAINER").orNull == "1"
val ideSync = providers.systemProperty("idea.sync.active").orNull == "true"
check(inContainer || ideSync) { "Run Gradle in the dev container: scripts/dc ./gradlew … (ADR 0018)" }

pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
        // WorldSeedEntityEngine (stream G, ADR 0006/0015) is published only there; the filter keeps every other
        // dependency on Maven Central.
        exclusiveContent {
            forRepository { maven("https://reposilite.atlasengine.ca/public") { name = "AtlasEngine" } }
            filter { includeGroup("net.worldseed.multipart") }
        }
    }
}

rootProject.name = "fort-lisa"

include(
    ":battle:domain",
    ":battle:application",
    ":battle:infra-content",
    ":battle:infra-trace",
    ":apps:cli",
    ":apps:server",
    ":architecture-tests",
)
