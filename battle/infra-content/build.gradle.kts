plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    api(project(":battle:application"))
    api(project(":battle:domain"))
    implementation(libs.kaml)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
}

// AllDataLoadsTest reads data/ and assets/models/ from the repository root: editing content must rerun it.
tasks.test {
    inputs.files(layout.settingsDirectory.dir("data").asFileTree.matching { exclude("goldens/**") })
        .withPropertyName("content")
        .withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(layout.settingsDirectory.dir("assets/models").asFileTree)
        .withPropertyName("models")
        .withPathSensitivity(PathSensitivity.RELATIVE)
}
