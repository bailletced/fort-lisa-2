plugins { id("fortlisa.kotlin-jvm") }

dependencies {
    testImplementation(libs.konsist)
    testImplementation(gradleTestKit())
}

tasks.named("qa") { dependsOn("test") }
