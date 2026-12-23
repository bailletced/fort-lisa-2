plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    api(project(":battle:application"))
    api(project(":battle:domain"))
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(testFixtures(project(":battle:domain")))
    testImplementation(libs.json.schema.validator)
}
