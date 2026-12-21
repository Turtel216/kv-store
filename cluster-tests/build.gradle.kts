plugins {
    id("raftkv.java")
}

dependencies {
    testImplementation(project(":kv-client"))
    testImplementation(platform(libs.testcontainers.bom))
    testImplementation(libs.testcontainers.core)
    testImplementation(libs.testcontainers.junit)
}
