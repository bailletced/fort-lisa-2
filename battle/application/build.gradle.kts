plugins {
    id("fortlisa.kotlin-jvm")
    id("fortlisa.pitest")
    `java-test-fixtures`
}

dependencies {
    api(project(":battle:domain"))
    testFixturesApi(project(":battle:domain"))
    testImplementation(testFixtures(project(":battle:domain")))
}
