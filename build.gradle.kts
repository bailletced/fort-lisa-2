plugins { id("fortlisa.root") }

dependencies {
    kover(project(":battle:domain"))
    kover(project(":battle:application"))
    kover(project(":battle:infra-content"))
    kover(project(":battle:infra-trace"))
    kover(project(":apps:cli"))
    kover(project(":apps:server"))
}
