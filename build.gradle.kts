plugins {
    base
    // Declared once here so every module loads the same plugin versions.
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.protobuf) apply false
}
