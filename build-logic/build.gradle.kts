plugins {
    `java-gradle-plugin`
}

gradlePlugin {
    plugins {
        register("javaConventions") {
            id = "raftkv.java"
            implementationClass = "raftkv.gradle.JavaConventionsPlugin"
        }
        register("pureJava") {
            id = "raftkv.pure-java"
            implementationClass = "raftkv.gradle.PureJavaPlugin"
        }
        register("moduleRules") {
            id = "raftkv.module-rules"
            implementationClass = "raftkv.gradle.rules.ModuleRulesPlugin"
        }
    }
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    // The TestKit builds read the real version catalog.
    val catalog = layout.projectDirectory.file("../gradle/libs.versions.toml")
    inputs.file(catalog).withPathSensitivity(PathSensitivity.NONE)
    systemProperty("raftkv.catalog", catalog.asFile.absolutePath)
}
