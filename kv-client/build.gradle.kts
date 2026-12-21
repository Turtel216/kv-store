plugins {
    id("raftkv.java")
}

dependencies {
    // Not api: generated Protobuf types must not leak to users of the client (RULE-5).
    implementation(project(":proto"))
    runtimeOnly(libs.grpc.netty.shaded)
}

moduleRules {
    protobufAllowed = true
}
