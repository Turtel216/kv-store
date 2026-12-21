plugins {
    id("raftkv.java")
    alias(libs.plugins.protobuf)
}

dependencies {
    api(platform(libs.grpc.bom))
    api(libs.protobuf.java)
    api(libs.grpc.protobuf)
    api(libs.grpc.stub)
}

protobuf {
    protoc {
        artifact = libs.protobuf.protoc.get().toString()
    }
    plugins {
        create("grpc") {
            artifact = libs.grpc.protoc.gen.get().toString()
        }
    }
    generateProtoTasks {
        all().configureEach {
            plugins {
                create("grpc")
            }
        }
    }
}

moduleRules {
    protobufAllowed = true
}
