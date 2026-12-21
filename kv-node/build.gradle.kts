plugins {
    id("raftkv.java")
}

dependencies {
    implementation(project(":raft-driver"))
    implementation(project(":kv-core"))
    implementation(project(":storage"))
    implementation(project(":proto"))
    implementation(platform(libs.micrometer.bom))
    implementation(libs.micrometer.prometheus)
    runtimeOnly(libs.grpc.netty.shaded)
}

moduleRules {
    protobufAllowed = true
}
