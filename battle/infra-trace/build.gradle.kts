plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    // Stream D adds the application and domain modules and kotlinx-serialization-json with the JSONL adapters.
    testImplementation(libs.json.schema.validator)
}
