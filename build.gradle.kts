plugins {
    base
    // Declared once here so every module loads the same plugin versions.
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.protobuf) apply false
}

tasks.check {
    // Includes the tests showing that a broken module rule fails the build.
    dependsOn(gradle.includedBuild("build-logic").task(":check"))
}
