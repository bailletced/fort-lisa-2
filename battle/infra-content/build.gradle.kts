plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    api(project(":battle:application"))
    api(project(":battle:domain"))
    implementation(libs.kaml)
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
}
