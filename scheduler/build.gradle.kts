plugins {
    id("raftkv.java")
    alias(libs.plugins.spring.boot)
}

dependencies {
    implementation(platform(libs.spring.boot.bom))
    implementation(project(":kv-client"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.jdbc)
    runtimeOnly(libs.postgresql)

    // The scheduler runs on JUnit 6, unlike the other modules.
    testImplementation(platform(libs.junit.bom.scheduler))
    testImplementation(libs.spring.boot.starter.test)
    testImplementation(platform(libs.testcontainers.bom))
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.junit)
}

moduleRules {
    springAllowed = true
}
